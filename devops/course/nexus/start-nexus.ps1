$ErrorActionPreference = 'Stop'
docker info --format '{{.ServerVersion}}'
if ($LASTEXITCODE -ne 0) { throw 'Start Docker Desktop first.' }
docker network inspect course-sonar_default --format '{{.Name}}'
if ($LASTEXITCODE -ne 0) { throw 'Start the existing SonarQube stack first.' }
docker compose -f (Join-Path $PSScriptRoot 'docker-compose.yml') up -d
if ($LASTEXITCODE -ne 0) { throw 'Nexus startup failed.' }
$ready = $false
for ($i = 0; $i -lt 90; $i++) {
    try {
        $res = Invoke-WebRequest -Uri 'http://localhost:8083/service/rest/v1/status' -UseBasicParsing -TimeoutSec 4
        if ($res.StatusCode -eq 200) { $ready = $true; break }
    } catch { }
    Write-Host 'Nexus initializing...'
    Start-Sleep -Seconds 5
}
if (-not $ready) { docker logs --tail 80 course-nexus; throw 'Nexus not ready. Inspect logs and available memory.' }
Write-Host 'Nexus is ready: http://localhost:8083' -ForegroundColor Green
Write-Host 'First login only: retrieve admin.password privately.'
