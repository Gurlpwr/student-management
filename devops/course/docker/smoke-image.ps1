param([Parameter(Mandatory=$true)][string]$Image)
$ErrorActionPreference = 'Stop'
$compose = Join-Path $PSScriptRoot 'smoke-compose.yml'
$oldImage = $env:COURSE_SMOKE_IMAGE
$oldRoot = $env:SMOKE_ROOT_PASSWORD
$oldDb = $env:SMOKE_DB_PASSWORD
$env:COURSE_SMOKE_IMAGE = $Image
$env:SMOKE_ROOT_PASSWORD = [guid]::NewGuid().ToString('N')
$env:SMOKE_DB_PASSWORD = [guid]::NewGuid().ToString('N')
try {
    docker compose -f $compose pull app
    if ($LASTEXITCODE -ne 0) { throw 'Could not pull image. For a private image, authenticate Docker Desktop first.' }
    docker compose -f $compose up -d --force-recreate --renew-anon-volumes
    if ($LASTEXITCODE -ne 0) { throw 'Smoke stack failed to start.' }
    $ready = $false
    for ($i = 0; $i -lt 60; $i++) {
        try {
            $res = Invoke-WebRequest -UseBasicParsing -Uri 'http://localhost:8090/student/courses' -TimeoutSec 5
            if ($res.StatusCode -eq 200) { $ready = $true; Write-Host "HTTP 200: $($res.Content)" -ForegroundColor Green; break }
        } catch { }
        Start-Sleep -Seconds 3
    }
    if (-not $ready) { docker compose -f $compose logs --tail 80 app; throw 'Course endpoint not ready.' }
    Write-Host 'Smoke test passed. Test containers will be removed automatically.'
} finally {
    docker compose -f $compose down -v
    $env:COURSE_SMOKE_IMAGE = $oldImage
    $env:SMOKE_ROOT_PASSWORD = $oldRoot
    $env:SMOKE_DB_PASSWORD = $oldDb
}
