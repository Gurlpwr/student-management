$ErrorActionPreference = 'Stop'
function Assert-Native([string]$message) { if ($LASTEXITCODE -ne 0) { throw $message } }
docker info --format '{{.ServerVersion}}'
Assert-Native 'Docker Desktop must be running in Linux container mode.'
docker network inspect course-sonar_default --format '{{.Name}}'
Assert-Native 'Start Phase 4 SonarQube first (course-sonar_default network missing).'
$status = Invoke-RestMethod 'http://localhost:9000/api/system/status'
if ($status.status -ne 'UP') { throw 'Wait until SonarQube status is UP, then retry.' }
$oldGid = $env:DOCKER_SOCKET_GID
try {
    # The numeric Linux socket group may differ between Docker Desktop installations.
    $gid = docker run --rm --mount 'type=bind,source=/var/run/docker.sock,target=/var/run/docker.sock' --entrypoint stat docker:29.2.0-cli -c '%g' /var/run/docker.sock
    Assert-Native 'Could not determine Docker socket group ID.'
    $gid = ($gid | Select-Object -Last 1).Trim()
    if ($gid -notmatch '^\d+$') { throw 'Unexpected Docker socket group ID.' }
    $env:DOCKER_SOCKET_GID = $gid
    docker compose -f (Join-Path $PSScriptRoot 'docker-compose.yml') up -d --build
    Assert-Native 'Jenkins Compose startup failed.'
    Write-Host 'Jenkins is starting: http://localhost:8082' -ForegroundColor Green
    Write-Host 'After it is ready, run docker exec course-jenkins cat /var/jenkins_home/secrets/initialAdminPassword privately.'
} finally {
    if ($null -eq $oldGid) { Remove-Item Env:DOCKER_SOCKET_GID -ErrorAction SilentlyContinue } else { $env:DOCKER_SOCKET_GID = $oldGid }
}
