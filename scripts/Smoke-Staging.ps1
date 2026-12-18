#requires -Version 7.2
[CmdletBinding()]
param([string]$ExpectedMarker, [switch]$RequireOpenApi)

$ErrorActionPreference = 'Stop'
if ((kubectl config current-context) -cne 'docker-desktop' -or $LASTEXITCODE -ne 0) {
    throw 'Select the approved docker-desktop context.'
}
$server = [uri](kubectl config view --minify -o 'jsonpath={.clusters[0].cluster.server}')
if ($LASTEXITCODE -ne 0 -or $server.Scheme -ne 'https' -or $server.Port -ne 6443 -or
    $server.Host -notin @('kubernetes.docker.internal', '127.0.0.1', 'localhost', '[::1]')) {
    throw 'The smoke test requires the approved Docker Desktop API.'
}
if (!$env:HABITFLOW_SMOKE_EMAIL -or !$env:HABITFLOW_SMOKE_PASSWORD) {
    throw 'Staging smoke account credentials are required.'
}

function Request-Smoke([string]$Uri, [string]$Method = 'GET', $Data = $null, [hashtable]$Headers = @{}) {
    $options = @{
        Uri = $Uri; Method = $Method; Headers = $Headers; TimeoutSec = 12
        SkipHttpErrorCheck = $true; MaximumRedirection = 0; NoProxy = $true
    }
    if ($null -ne $Data) {
        $options.ContentType = 'application/json'
        $options.Body = ConvertTo-Json -InputObject $Data -Compress
    }
    try { Invoke-WebRequest @options }
    catch { throw "Smoke HTTP request failed ($Method)." }
}

function Assert-Status($Response, [int]$Expected, [string]$Step) {
    if ($Response.StatusCode -ne $Expected) {
        throw "$Step returned HTTP $($Response.StatusCode) instead of $Expected."
    }
}

$stdout = (New-TemporaryFile).FullName
$stderr = (New-TemporaryFile).FullName
$forward = $null
try {
    $kube = (Get-Command kubectl -CommandType Application).Source
    $arguments = @('--context', 'docker-desktop', '-n', 'habitflow', 'port-forward',
        '--address', '127.0.0.1', 'service/hf-backend', '0:80', '0:8081')
    $forward = Start-Process -FilePath $kube -ArgumentList $arguments -RedirectStandardOutput $stdout -RedirectStandardError $stderr -PassThru -WindowStyle Hidden
    $deadline = [datetime]::UtcNow.AddSeconds(30)
    do {
        if ($forward.HasExited) { throw 'Kubernetes port forwarding stopped before the smoke tests.' }
        $output = [string](Get-Content -Raw -LiteralPath $stdout)
        $apiPort = [regex]::Match($output, '127\.0\.0\.1:(\d+) -> 8080')
        $managementPort = [regex]::Match($output, '127\.0\.0\.1:(\d+) -> 8081')
        if ($apiPort.Success -and $managementPort.Success) { break }
        Start-Sleep -Milliseconds 200
    } while ([datetime]::UtcNow -lt $deadline)
    if (!$apiPort.Success -or !$managementPort.Success) { throw 'Timed out opening the smoke test ports.' }
    $api = 'http://127.0.0.1:' + $apiPort.Groups[1].Value
    $management = 'http://127.0.0.1:' + $managementPort.Groups[1].Value

    $health = Request-Smoke "$management/actuator/health/readiness"
    Assert-Status $health 200 'Readiness'
    $healthContent = if ($health.Content -is [byte[]]) {
        [System.Text.Encoding]::UTF8.GetString($health.Content)
    } else {
        [string]$health.Content
    }

    if (($healthContent | ConvertFrom-Json).status -ne 'UP') {
        throw 'Backend readiness is not UP.'
    }
    $openApi = Request-Smoke "$api/api-docs"
    if ($openApi.StatusCode -eq 200) {
        if (!($openApi.Content | ConvertFrom-Json).openapi) { throw 'The OpenAPI document is invalid.' }
    } elseif ($RequireOpenApi -or $openApi.StatusCode -notin @(401, 403, 404)) {
        throw "Unexpected OpenAPI response HTTP $($openApi.StatusCode)."
    }
    Assert-Status (Request-Smoke "$api/api/client/habits") 401 'Unauthorized request'

    $login = Request-Smoke "$api/auth/login" 'POST' @{
        email = $env:HABITFLOW_SMOKE_EMAIL; password = $env:HABITFLOW_SMOKE_PASSWORD
    }
    Assert-Status $login 200 'Smoke account authentication'
    $session = $login.Content | ConvertFrom-Json
    if (!$session.accessToken -or $session.roles -notcontains 'CLIENT' -or $session.roles -contains 'ADMIN') {
        throw 'The smoke account must have the CLIENT role and no ADMIN role.'
    }
    $authHeaders = @{ Authorization = 'Bearer ' + $session.accessToken }
    $title = 'HabitFlow staging smoke marker'
    $marker = $ExpectedMarker
    if (!$marker) {
        $query = [uri]::EscapeDataString($title)
        $list = Request-Smoke "$api/api/client/habits?q=$query" -Headers $authHeaders
        Assert-Status $list 200 'Smoke marker lookup'
        $matches = @(($list.Content | ConvertFrom-Json).items | Where-Object title -CEQ $title)
        if ($matches.Count -gt 1) { throw 'The dedicated account contains duplicate smoke markers.' }
        if ($matches.Count -eq 1) {
            $marker = $matches[0].id
        } else {
            $catalog = Request-Smoke "$api/api/client/categories" -Headers $authHeaders
            Assert-Status $catalog 200 'Category lookup'
            $category = $catalog.Content | ConvertFrom-Json | Where-Object scope -EQ 'COMMON' | Select-Object -First 1
            if (!$category.id) { throw 'A common category is required by the initial smoke test.' }
            $created = Request-Smoke "$api/api/client/habits" 'POST' @{
                title = $title; categoryId = $category.id; unit = 'fois'; frequency = 'DAILY'
                startDate = (Get-Date -Format 'yyyy-MM-dd'); initialTarget = 1
            } $authHeaders
            Assert-Status $created 201 'Smoke marker creation'
            $marker = ($created.Content | ConvertFrom-Json).id
        }
    }
    $marker = ([guid]::Parse($marker)).ToString()
    $details = Request-Smoke "$api/api/client/habits/$marker" -Headers $authHeaders
    Assert-Status $details 200 'Smoke marker persistence'
    $habit = $details.Content | ConvertFrom-Json
    if ($habit.id -ne $marker -or $habit.title -cne $title -or $habit.unit -cne 'fois') {
        throw 'The persisted smoke marker does not match the dedicated test data.'
    }
    Write-Host 'Readiness, authorization, authenticated API and persistent smoke marker verified.'
    $marker
} finally {
    if ($forward -and !$forward.HasExited) {
        Stop-Process -InputObject $forward -ErrorAction SilentlyContinue
        $null = $forward.WaitForExit(3000)
    }
    Remove-Item -LiteralPath $stdout, $stderr -ErrorAction SilentlyContinue
}
