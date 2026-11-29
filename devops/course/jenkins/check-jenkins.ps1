$ErrorActionPreference = 'Stop'
docker exec course-jenkins java -version
if ($LASTEXITCODE -ne 0) { throw 'Jenkins Java check failed.' }
docker exec course-jenkins /opt/jdk17/bin/java -version
if ($LASTEXITCODE -ne 0) { throw 'Build JDK check failed.' }
docker exec course-jenkins docker version
if ($LASTEXITCODE -ne 0) { throw 'Docker socket access failed.' }
docker exec course-jenkins curl -fsS http://sonarqube:9000/api/system/status
if ($LASTEXITCODE -ne 0) { throw 'SonarQube connection failed.' }
Write-Host ''
Write-Host 'Check that SonarQube reports UP. Jenkins URL: http://localhost:8082' -ForegroundColor Green
