#requires -Version 7.2
[CmdletBinding()]
param(
    [string]$ReleaseFile = $env:HABITFLOW_RELEASE_FILE,
    [string]$ExpectedImage = $env:HABITFLOW_GHCR_IMAGE,
    [switch]$Rollback
)

$ErrorActionPreference = 'Stop'
$PSNativeCommandUseErrorActionPreference = $false
$manifests = Join-Path $PSScriptRoot '../infra/k8s'
$context = 'docker-desktop'
$namespace = 'habitflow'

function Invoke-Kube([string[]]$Arguments) {
    $result = & kubectl --context $context --namespace $namespace --request-timeout=30s @Arguments
    if ($LASTEXITCODE -ne 0) { throw "kubectl $($Arguments[0]) failed." }
    $result
}

function Send-KubeManifest([string]$Operation, [string]$Manifest) {
    $Manifest | & kubectl --context $context --namespace $namespace --request-timeout=30s $Operation -f -
    if ($LASTEXITCODE -ne 0) { throw "kubectl $Operation failed." }
}

function Save-ReleaseState($Data, [string]$ResourceVersion) {
    $replacement = @{
        apiVersion = 'v1'; kind = 'ConfigMap'
        metadata = @{ name = 'hf-release'; namespace = $namespace; resourceVersion = $ResourceVersion }
        data = $Data
    }
    Send-KubeManifest 'replace' (ConvertTo-Json -InputObject $replacement -Depth 10 -Compress) | Write-Host
}

function Assert-Release($Release) {
    if ($Release.image -cne $ExpectedImage -or $Release.commit -cnotmatch '^[0-9a-f]{40}$' -or
        $Release.tag -cne ('sha-' + $Release.commit) -or [string]$Release.runId -notmatch '^\d+$') {
        throw 'The release does not match the approved GHCR repository and commit tag format.'
    }
    foreach ($key in 'digest', 'platformDigest', 'configDigest') {
        if ($Release.$key -cnotmatch '^sha256:[0-9a-f]{64}$') { throw "Invalid release $key." }
    }
}

function Get-DeploymentImage {
    $json = Invoke-Kube @('get', 'deployment', 'hf-backend', '--ignore-not-found', '-o', 'json')
    if (!$json) { return }
    $containers = (($json | ConvertFrom-Json).spec.template.spec.containers | Where-Object name -EQ 'backend')
    $containers.image
}

function Assert-RunningImage($Release) {
    $ref = "$($Release.image)@$($Release.digest)"
    $pods = Invoke-Kube @('get', 'pods', '-l', 'app=hf-backend', '-o', 'json') | ConvertFrom-Json
    $replicas = Invoke-Kube @('get', 'deployment', 'hf-backend', '-o', 'jsonpath={.spec.replicas}')
    $active = @($pods.items | Where-Object { !$_.metadata.deletionTimestamp })
    if ($active.Count -ne [int]$replicas -or !$active.Count) { throw 'Backend replica count does not match the deployment.' }
    foreach ($pod in $active) {
        $spec = $pod.spec.containers | Where-Object name -EQ 'backend'
        $container = $pod.status.containerStatuses | Where-Object name -EQ 'backend'
        $actual = [regex]::Match([string]$container.imageID, 'sha256:[0-9a-f]{64}$').Value
        if (!$container.ready -or $spec.image -cne $ref -or
            $actual -cnotin @($Release.digest, $Release.platformDigest, $Release.configDigest)) {
            throw 'A backend pod is not ready on the verified release image.'
        }
    }
}

function Get-SchemaFingerprint {
    $command = @'
set -eu
pg_dump -U "$POSTGRES_USER" -d "$POSTGRES_DB" --schema-only --no-owner --no-privileges
psql -XAt -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d "$POSTGRES_DB" -c \
  'SELECT installed_rank,version,script,checksum,success FROM public.flyway_schema_history ORDER BY installed_rank'
'@
    $lines = Invoke-Kube @('exec', 'deployment/hf-postgres', '--', 'sh', '-ec', ($command -replace '\r', ''))
    $stable = ($lines | Where-Object { $_ -notmatch '^\\(un)?restrict ' }) -join [char]10
    if (!$stable) { throw 'PostgreSQL schema verification returned an empty result.' }
    [Convert]::ToHexString([Security.Cryptography.SHA256]::HashData([Text.Encoding]::UTF8.GetBytes($stable))).ToLowerInvariant()
}

function Assert-Secret([string]$Name, [string[]]$Keys) {
    $available = Invoke-Kube @('get', 'secret', $Name, '-o', 'go-template={{range $k, $v := .data}}{{if $v}}{{$k}}{{"\n"}}{{end}}{{end}}')
    foreach ($key in $Keys) {
        if ($available -cnotcontains $key) { throw "Required key $key is missing in staging secret $Name." }
    }
}

if ($ExpectedImage -cnotmatch '^ghcr\.io/[a-z0-9]+(?:[-_.][a-z0-9]+)*/[a-z0-9]+(?:[-_.][a-z0-9]+)*$') {
    throw 'Configure HABITFLOW_GHCR_IMAGE before deployment.'
}
if (!$env:HABITFLOW_SMOKE_EMAIL -or !$env:HABITFLOW_SMOKE_PASSWORD) { throw 'A staging smoke account is required.' }
if ((kubectl config current-context) -cne $context -or $LASTEXITCODE -ne 0) {
    throw 'Deployment requires the docker-desktop context to be selected.'
}
$server = [uri](kubectl config view --minify -o 'jsonpath={.clusters[0].cluster.server}')
if ($LASTEXITCODE -ne 0 -or $server.Scheme -ne 'https' -or $server.Port -ne 6443 -or
    $server.Host -notin @('kubernetes.docker.internal', '127.0.0.1', 'localhost', '[::1]')) {
    throw 'The selected context does not use the approved local Docker Desktop API.'
}

$incoming = $null
if (!$Rollback) {
    $incoming = Get-Content -Raw -LiteralPath $ReleaseFile | ConvertFrom-Json
    Assert-Release $incoming
    if ($env:TF_BUILD -and ($incoming.commit -cne $env:HABITFLOW_EXPECTED_COMMIT -or
        [string]$incoming.runId -cne $env:HABITFLOW_EXPECTED_RUN)) {
        throw 'The release artifact belongs to a different Azure execution.'
    }
}

$lock = [Threading.Mutex]::new($false, 'Global\HabitFlow-DockerDesktop-Staging')
$owned = $false
try {
    try { $owned = $lock.WaitOne(0) }
    catch [Threading.AbandonedMutexException] { $owned = $true }
    if (!$owned) { throw 'Another staging operation is running on this host.' }

    # Bootstrap creates this object in habitflow. Never adopt a different namespace.
    $state = Invoke-Kube @('get', 'configmap', 'hf-release', '-o', 'json') | ConvertFrom-Json
    if ($state.metadata.namespace -cne $namespace) { throw 'Release state is outside the staging namespace.' }
    $current = if ($state.data.current) { $state.data.current | ConvertFrom-Json }
    $previous = if ($state.data.previous) { $state.data.previous | ConvertFrom-Json }
    if ($current) { Assert-Release $current }
    if ($previous) { Assert-Release $previous }
    $live = Get-DeploymentImage
    $currentRef = if ($current) { "$($current.image)@$($current.digest)" }

    Assert-Secret 'hf-backend' @('JWT_SECRET_KEY', 'ADMIN_EMAIL', 'ADMIN_PASSWORD', 'GOOGLE_CLIENT_ID', 'APP_ENCRYPTION_SECRET_KEY')
    Assert-Secret 'hf-db' @('POSTGRES_DB', 'POSTGRES_USER', 'POSTGRES_PASSWORD')
    Assert-Secret 'hf-ghcr' @('.dockerconfigjson')

    if ($Rollback) {
        $target = if ($live -ceq $currentRef) { $previous } else { $current }
        if (!$target -or $target.schema -cne (Get-SchemaFingerprint)) {
            throw 'Rollback refused. Confirm the PostgreSQL schema before choosing forward recovery or manual restoration.'
        }
        Assert-Release $target
    } else {
        $target = $incoming
        $targetRef = "$($target.image)@$($target.digest)"
        $initialRetry = !$current -and $state.data.pending -ceq $targetRef -and (!$live -or $live -ceq $targetRef)
        if ((!$initialRetry -and $live -cne $currentRef) -or (!$current -and $state.data.pending -and !$initialRetry)) {
            throw 'The deployed image differs from the last healthy release. Recover that release before publishing again.'
        }
        if ($current) {
            Assert-RunningImage $current
            $null = & "$PSScriptRoot/Smoke-Staging.ps1" -ExpectedMarker $current.marker
        } elseif (!$initialRetry) {
            # Allow an initial smoke failure to be retried with exactly the same digest.
            Save-ReleaseState @{ pending = $targetRef } $state.metadata.resourceVersion
            $state = Invoke-Kube @('get', 'configmap', 'hf-release', '-o', 'json') | ConvertFrom-Json
        }
        $pgJson = Invoke-Kube @('get', 'deployment', 'hf-postgres', '--ignore-not-found', '-o', 'json')
        if (!$pgJson) {
            if ($current) { throw 'The PostgreSQL deployment of the healthy release is missing.' }
            Invoke-Kube @('apply', '-f', (Join-Path $manifests 'postgres.yml')) | Write-Host
        } else {
            $pgSpec = ($pgJson | ConvertFrom-Json).spec.template.spec
            $volume = $pgSpec.volumes | Where-Object name -EQ 'data'
            if ($pgSpec.containers[0].image -cne 'postgres:15' -or $volume.persistentVolumeClaim.claimName -cne 'hf-postgres-pvc') {
                throw 'The existing database does not use the approved PostgreSQL image and PVC.'
            }
        }
        Invoke-Kube @('rollout', 'status', 'deployment/hf-postgres', '--timeout=240s', '--request-timeout=255s') | Write-Host
        Invoke-Kube @('apply', '-f', (Join-Path $manifests 'backend-services.yml')) | Write-Host
    }

    Write-Host "Deploying verified digest $($target.digest)."
    $image = "$($target.image)@$($target.digest)"
    if ($Rollback) {
        Invoke-Kube @('set', 'image', 'deployment/hf-backend', "backend=$image") | Write-Host
    } else {
        $rendered = Invoke-Kube @('set', 'image', '--local', '-f', (Join-Path $manifests 'backend.yml'),
            "backend=$image", '-o', 'json') | ConvertFrom-Json
        if ($rendered.metadata.namespace -cne $namespace -or $rendered.metadata.name -cne 'hf-backend' -or
            $rendered.spec.template.spec.containers[0].image -cne $image) {
            throw 'Rendered backend manifest does not match the staging deployment.'
        }
        Send-KubeManifest 'apply' (ConvertTo-Json -InputObject $rendered -Depth 32 -Compress) | Write-Host
    }

    Invoke-Kube @('rollout', 'status', 'deployment/hf-backend', '--timeout=450s', '--request-timeout=465s') | Write-Host
    Assert-RunningImage $target
    $expectedMarker = if ($Rollback) { $target.marker } elseif ($current) { $current.marker }
    $marker = & "$PSScriptRoot/Smoke-Staging.ps1" -ExpectedMarker $expectedMarker
    $schema = Get-SchemaFingerprint
    if ($Rollback -and $schema -cne $target.schema) { throw 'The schema changed during rollback.' }

    $healthy = @{
        commit = $target.commit; image = $target.image; tag = $target.tag; digest = $target.digest
        platformDigest = $target.platformDigest; configDigest = $target.configDigest; runId = $target.runId
        schema = $schema; marker = $marker
    }
    $data = @{ current = (ConvertTo-Json -InputObject $healthy -Compress) }
    if ($current -and $current.digest -cne $target.digest) {
        $data.previous = ConvertTo-Json -InputObject $current -Compress
    } elseif ($previous) {
        $data.previous = ConvertTo-Json -InputObject $previous -Compress
    }
    Save-ReleaseState $data $state.metadata.resourceVersion
    Write-Host "Healthy staging release: $image"
} finally {
    if ($owned) { $lock.ReleaseMutex() }
    $lock.Dispose()
}
