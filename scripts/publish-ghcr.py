"""Publish a validated image without replacing a commit tag."""

import base64
import hashlib
import json
import os
import re
import subprocess
import sys
import tempfile
from pathlib import Path
from urllib.error import HTTPError
from urllib.parse import urlencode
from urllib.request import HTTPRedirectHandler, Request, build_opener


class RegistryError(RuntimeError):
    """An error safe to report in pipeline logs."""


class NoRedirect(HTTPRedirectHandler):
    def redirect_request(self, *args, **kwargs):
        return None


def registry_manifest(repository, tag, username, password):
    opener = build_opener(NoRedirect())
    credentials = base64.b64encode(f"{username}:{password}".encode()).decode()
    query = urlencode({"service": "ghcr.io", "scope": f"repository:{repository}:pull"})
    token_request = Request(
        f"https://ghcr.io/token?{query}", headers={"Authorization": f"Basic {credentials}"}
    )
    try:
        with opener.open(token_request, timeout=20) as response:
            grant = json.load(response)
            token = grant.get("token") or grant.get("access_token")
    except HTTPError as error:
        raise RegistryError(f"GHCR token endpoint returned HTTP {error.code}.") from None
    if not token:
        raise RegistryError("GHCR did not provide a read token.")

    request = Request(
        f"https://ghcr.io/v2/{repository}/manifests/{tag}",
        headers={
            "Authorization": f"Bearer {token}",
            "Accept": ", ".join((
                "application/vnd.oci.image.index.v1+json",
                "application/vnd.oci.image.manifest.v1+json",
                "application/vnd.docker.distribution.manifest.list.v2+json",
                "application/vnd.docker.distribution.manifest.v2+json",
            )),
        },
    )
    try:
        with opener.open(request, timeout=20) as response:
            digest = response.headers.get("Docker-Content-Digest")
            content = response.read()
            actual = "sha256:" + hashlib.sha256(content).hexdigest()
    except HTTPError as error:
        if error.code == 404:
            try:
                codes = {item.get("code") for item in json.load(error).get("errors", [])}
            except (ValueError, AttributeError):
                codes = set()
            if codes and codes <= {"MANIFEST_UNKNOWN", "NAME_UNKNOWN"}:
                return None
        raise RegistryError(f"GHCR manifest endpoint returned HTTP {error.code}.") from None
    if digest != actual:
        raise RegistryError("GHCR did not return a matching manifest digest.")
    return digest, json.loads(content)


def docker(*args, env, stdin=None, capture=False):
    return subprocess.run(
        ["docker", *args], env=env, input=stdin, text=True, check=True,
        stdout=subprocess.PIPE if capture else None,
    ).stdout


def verify_labels(reference, commit, source, env):
    labels = json.loads(docker(
        "image", "inspect", "--format", "{{json .Config.Labels}}", reference,
        env=env, capture=True,
    ))
    if not labels or labels.get("org.opencontainers.image.revision") != commit or (
        labels.get("org.opencontainers.image.source") != source
    ):
        raise RegistryError("Image source labels do not match this Azure run.")


def main():
    if os.environ["BUILD_SOURCEBRANCH"] != "refs/heads/main" or (
        os.environ["BUILD_REASON"] == "PullRequest"
    ):
        raise RegistryError("Publishing requires an authorized run on main.")
    image = os.environ["GHCR_IMAGE"]
    commit = os.environ["BUILD_SOURCEVERSION"]
    run_id = os.environ["BUILD_BUILDID"]
    source = os.environ["BUILD_REPOSITORY_URI"]
    if not re.fullmatch(r"ghcr\.io/[a-z0-9]+(?:[-_.][a-z0-9]+)*/[a-z0-9]+(?:[-_.][a-z0-9]+)*", image):
        raise RegistryError("Set GHCR_IMAGE to a lowercase ghcr.io/owner/image.")
    if not re.fullmatch(r"[0-9a-f]{40}", commit) or not re.fullmatch(r"[0-9]+", run_id):
        raise RegistryError("An Azure run ID and full commit SHA are required.")

    username = os.environ["GHCR_USERNAME"]
    password = os.environ["GHCR_TOKEN"]
    if not username or not password:
        raise RegistryError("GHCR credentials are missing.")
    tag = f"sha-{commit}"
    repository = image.removeprefix("ghcr.io/")
    with tempfile.TemporaryDirectory(prefix="habitflow-registry-") as config:
        docker_env = {**os.environ, "DOCKER_CONFIG": config}
        docker_env.pop("GHCR_TOKEN", None)
        local = f"habitflow-backend:{tag}"
        verify_labels(local, commit, source, docker_env)
        manifest = registry_manifest(repository, tag, username, password)
        docker("login", "ghcr.io", "--username", username, "--password-stdin",
               env=docker_env, stdin=password + "\n")
        if manifest is None:
            candidate = f"{image}:{tag}"
            docker("tag", local, candidate, env=docker_env)
            docker("push", candidate, env=docker_env)
            manifest = registry_manifest(repository, tag, username, password)
            if manifest is None:
                raise RegistryError("The pushed tag is not visible in GHCR.")
        else:
            print("Commit tag already exists. Verifying its origin without pushing.")
        digest, descriptor = manifest
        platform_digest = digest
        if "manifests" in descriptor:
            variants = [
                entry["digest"] for entry in descriptor["manifests"]
                if entry.get("platform", {}).get("os") == "linux"
                and entry.get("platform", {}).get("architecture") == "amd64"
            ]
            if len(variants) != 1 or not re.fullmatch(r"sha256:[0-9a-f]{64}", variants[0]):
                raise RegistryError("Expected exactly one linux/amd64 manifest.")
            platform_digest = variants[0]
            variant = registry_manifest(repository, platform_digest, username, password)
            if variant is None or variant[0] != platform_digest:
                raise RegistryError("The platform manifest does not match the registry index.")
            _, descriptor = variant
        config_digest = descriptor["config"]["digest"]
        if not re.fullmatch(r"sha256:[0-9a-f]{64}", config_digest):
            raise RegistryError("Invalid image config digest.")
        remote = f"{image}@{digest}"
        docker("pull", "--platform", "linux/amd64", remote, env=docker_env)
        verify_labels(remote, commit, source, docker_env)

    release = Path(os.environ["PIPELINE_WORKSPACE"]) / "release"
    release.mkdir(parents=True, exist_ok=True)
    (release / "release.json").write_text(
        json.dumps({"commit": commit, "image": image, "tag": tag,
                    "digest": digest, "platformDigest": platform_digest,
                    "configDigest": config_digest, "runId": run_id}, indent=2) + "\n",
        encoding="utf-8",
    )
    print(f"GHCR release verified: {remote}")


if __name__ == "__main__":
    try:
        main()
    except RegistryError as error:
        sys.exit(str(error))
    except (OSError, KeyError, ValueError, subprocess.CalledProcessError):
        sys.exit("Publication stopped. Check the Azure inputs, registry connectivity and Docker job.")
