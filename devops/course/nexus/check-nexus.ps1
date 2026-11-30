$ErrorActionPreference = 'Stop'
$res = Invoke-WebRequest -Uri 'http://localhost:8083/service/rest/v1/status' -UseBasicParsing -TimeoutSec 10
Write-Host "Nexus from Windows: HTTP $($res.StatusCode)"
docker exec course-jenkins curl -fsS -o /dev/null -w '%{http_code}' 'http://course-nexus:8081/service/rest/v1/status'
if ($LASTEXITCODE -ne 0) { throw 'Nexus is not reachable from Jenkins.' }
Write-Host "`nNexus from Jenkins: reachable" -ForegroundColor Green
