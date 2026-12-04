$ErrorActionPreference = 'Stop'
$envFile = Join-Path $PSScriptRoot '.env'
$compose = Join-Path $PSScriptRoot 'docker-compose.yml'
if (-not (Test-Path $envFile)) {
    $bytes = New-Object byte[] 32
    $rng = [Security.Cryptography.RandomNumberGenerator]::Create()
    try { $rng.GetBytes($bytes) } finally { $rng.Dispose() }
    $password = [BitConverter]::ToString($bytes).Replace('-', '').ToLowerInvariant()
    [IO.File]::WriteAllText($envFile, "SONAR_DB_PASSWORD=$password`n", (New-Object Text.UTF8Encoding($false)))
}
docker compose --env-file "$envFile" -f "$compose" config --quiet
if ($LASTEXITCODE -ne 0) { throw 'Compose configuration failed.' }
docker compose --env-file "$envFile" -f "$compose" up -d
if ($LASTEXITCODE -ne 0) { throw 'SonarQube startup failed.' }
docker compose --env-file "$envFile" -f "$compose" ps
Write-Host 'Check http://localhost:9000/api/system/status until status is UP.'
