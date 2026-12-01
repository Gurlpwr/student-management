# Course Management — Restart the DevOps environment

Windows PowerShell | Docker Desktop (Linux containers) | Branch: `feature/course-management`

Use this guide after restarting your computer. You do **not** need to reinstall the services, recreate Jenkins jobs, regenerate SonarQube tokens or rerun tests just to reopen the environment.

## 1. Start Docker Desktop

Open Docker Desktop and wait for its engine to start. Open PowerShell and run:

```powershell
cd C:\Users\yasmi\Desktop\student-management
docker info --format '{{.ServerVersion}}'
```

If Docker returns a connection error, check that Docker Desktop is running in Linux container mode before continuing.

## 2. Restart all services — one copy/paste block

Run the entire block from PowerShell. SonarQube must be ready before starting Jenkins; Nexus and Jenkins both use the existing SonarQube Docker network.

```powershell
& {
    $ErrorActionPreference = 'Stop'
    Set-Location 'C:\Users\yasmi\Desktop\student-management'

    docker info --format '{{.ServerVersion}}'
    if ($LASTEXITCODE -ne 0) { throw 'Start Docker Desktop first.' }

    Write-Host 'Starting SonarQube and PostgreSQL...' -ForegroundColor Cyan
    powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\devops\course\sonarqube\start-sonarqube.ps1
    if ($LASTEXITCODE -ne 0) { throw 'SonarQube startup failed.' }

    $ready = $false
    for ($i = 0; $i -lt 60; $i++) {
        try {
            $status = Invoke-RestMethod 'http://localhost:9000/api/system/status' -TimeoutSec 5
            if ($status.status -eq 'UP') { $ready = $true; break }
        } catch { }
        Write-Host 'SonarQube initializing...'
        Start-Sleep -Seconds 5
    }
    if (-not $ready) { throw 'SonarQube is not ready. Check its container logs.' }
    Write-Host 'SonarQube UP' -ForegroundColor Green

    Write-Host 'Starting Jenkins...' -ForegroundColor Cyan
    powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\devops\course\jenkins\start-jenkins.ps1
    if ($LASTEXITCODE -ne 0) { throw 'Jenkins startup failed.' }

    Write-Host 'Starting Nexus...' -ForegroundColor Cyan
    powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\devops\course\nexus\start-nexus.ps1
    if ($LASTEXITCODE -ne 0) { throw 'Nexus startup failed.' }

    $ready = $false
    for ($i = 0; $i -lt 60; $i++) {
        try {
            $response = Invoke-WebRequest -UseBasicParsing -Uri 'http://localhost:8082/login' -TimeoutSec 5
            if ($response.StatusCode -eq 200) { $ready = $true; break }
        } catch { }
        Write-Host 'Jenkins initializing...'
        Start-Sleep -Seconds 5
    }
    if (-not $ready) { throw 'Jenkins web interface is not ready. Check its logs.' }

    docker ps --format 'table {{.Names}}\t{{.Status}}\t{{.Ports}}'
    Write-Host 'Local service startup checks passed.' -ForegroundColor Green
}
```

The existing startup scripts reuse persistent volumes. The Jenkins script invokes Compose with `--build`; a cached image can be reused. No Jenkins pipeline or AWS provisioning is triggered by this block itself.

## 3. Verify connectivity

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\devops\course\jenkins\check-jenkins.ps1
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\devops\course\nexus\check-nexus.ps1
```

Expected: Java 21 (Jenkins), Java 17 (application build), Docker client/server information, SonarQube `UP`, Nexus HTTP 200 from Windows and reachable from Jenkins.

Expected containers:

| Container | Purpose | Local port |
|---|---|---|
| `course-sonar-db-1` | SonarQube PostgreSQL | Internal only |
| `course-sonar-sonarqube-1` | SonarQube | 9000 |
| `course-jenkins` | Jenkins | 8082 |
| `course-nexus` | Nexus | 8083 |

## 4. Open the dashboards

| Service | URL |
|---|---|
| Jenkins | http://localhost:8082/ |
| Application pipeline | http://localhost:8082/job/pipeline-course-management/ |
| AWS infrastructure pipeline (once created) | http://localhost:8082/job/pipeline-course-cloud/ |
| SonarQube Course project | http://localhost:9000/dashboard?id=student-management-course |
| Nexus | http://localhost:8083/ |
| Docker Hub | https://hub.docker.com/repositories/ |
| AWS | https://console.aws.amazon.com/ (prefer launching via Learner Lab) |

Optional: open local dashboards from PowerShell:

```powershell
Start-Process 'http://localhost:8082/'
Start-Process 'http://localhost:9000/dashboard?id=student-management-course'
Start-Process 'http://localhost:8083/'
```

Sign in with your existing accounts. Credentials and build history are retained in the existing volumes, provided those volumes have not been removed or reset.

## 5. AWS Academy Learner Lab — only when doing cloud work

Local CI does not require AWS credentials. For the cloud pipeline:

1. Open AWS Academy Learner Lab, select **Start Lab**, and open **AWS Details > AWS CLI > Show**.
2. Copy the fresh credentials block privately.
3. Replace the old `[default]` credentials in the following file, including the session token:

```powershell
notepad "$env:USERPROFILE\.aws\credentials"
```

4. Clear stale overrides and verify authentication:

```powershell
Remove-Item Env:AWS_ACCESS_KEY_ID -ErrorAction SilentlyContinue
Remove-Item Env:AWS_SECRET_ACCESS_KEY -ErrorAction SilentlyContinue
Remove-Item Env:AWS_SESSION_TOKEN -ErrorAction SilentlyContinue
aws sts get-caller-identity --profile default
aws eks list-clusters --region us-east-1 --profile default
```

5. If using the cloud Jenkins job, update all three existing **Secret text** credentials using values from the same active lab session: [Jenkins Credentials](http://localhost:8082/manage/credentials/).

| Jenkins credential ID | Lab credential field |
|---|---|
| `course-aws-access-key` | `aws_access_key_id` |
| `course-aws-secret-key` | `aws_secret_access_key` |
| `course-aws-session-token` | `aws_session_token` |

Do not paste credentials into Git, screenshots, logs or this README. Do not change the credential IDs. If the cloud job has not been created yet, continue with Phase 7–8 setup. Run **PLAN** first; APPLY and DESTROY require review and approval. Check the remaining lab budget before provisioning resources.

## 6. Troubleshooting

| Symptom | Action |
|---|---|
| Docker connection error | Start Docker Desktop and retry `docker info`. |
| Jenkins startup fails at SonarQube status check | Run section 2; wait until SonarQube returns `UP`. |
| Jenkins or Nexus page unavailable | Check container status and logs below. |
| Jenkins uses an old Jenkinsfile | Check branch `*/feature/course-management`, script path, remote commit and disable Lightweight checkout as in the working configuration. |
| AWS `ExpiredToken` | Renew all three AWS values in Windows and Jenkins. |
| Port conflict or memory pressure | Inspect `docker ps` and `docker stats --no-stream`; stop only unrelated containers you own and do not need. |

```powershell
docker ps -a
docker logs --tail 80 course-sonar-sonarqube-1
docker logs --tail 80 course-jenkins
docker logs --tail 80 course-nexus
docker stats --no-stream
```

Do not publish logs containing secrets. If a service still fails, inspect the error rather than reinstalling the stack or deleting its data.

## 7. Optional: stop local services before shutting down

Only after active Jenkins builds have finished:

```powershell
docker stop course-jenkins course-nexus course-sonar-sonarqube-1 course-sonar-db-1
```

This stops containers without removing them or their persistent volumes. The startup block can be used again after reboot.

**Never use `docker compose down -v` or `docker volume prune` as a routine restart procedure.** Preserve Jenkins home, SonarQube database/configuration, Nexus artifacts and the Terraform state volume `course-eks-terraform-state` if it has been created. Preserve the SonarQube `.env` file privately as well.

**Cloud resources are separate:** stopping Docker or shutting down your PC does not destroy AWS infrastructure or stop AWS charges for running resources. If EKS infrastructure has been created, use the reviewed Phase 7–8 DESTROY procedure with valid lab credentials when no longer needed, and check AWS for remaining resources. Do not delete Terraform state while its resources exist.

## 8. Scope and references

This restart guide is based on the existing Phase 4–6 startup and diagnostic scripts and the Phase 7–8 installer. The combined PowerShell block has been composed from those scripts, but has not been executed in your Windows environment. It does not start a separate application MySQL database (CI uses Testcontainers), Angular, Prometheus or Grafana; those are not needed for reopening the currently validated CI stack. Add further project services here as they are implemented.

- [Docker Desktop](https://docs.docker.com/desktop/)
- [Docker persistent volumes](https://docs.docker.com/engine/storage/volumes/)
- [Docker container stop](https://docs.docker.com/reference/cli/docker/container/stop/)
- [Jenkins Docker installation](https://www.jenkins.io/doc/book/installing/docker/)
- [AWS CLI credential files](https://docs.aws.amazon.com/cli/latest/userguide/cli-configure-files.html)
- [Jenkins credential management](https://www.jenkins.io/doc/book/using/using-credentials/)
- [Amazon EKS pricing](https://aws.amazon.com/eks/pricing/)
