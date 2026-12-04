# Course Management — Restart the DevOps environment

Windows PowerShell | Docker Desktop (Linux containers) | Branch: `feature/course-management`

Use this guide after restarting your computer **or starting a new AWS Academy Learner Lab session**. You do not need to reinstall services, recreate Jenkins jobs or provision EKS again for a normal restart.

## Quick start — one command after a PC restart

Open AWS Academy and start Learner Lab before the cloud step. Make sure no course build or recovery is active, and stop the webhook receiver if it is running. Run in Windows PowerShell:

```powershell
cd C:\Users\yasmi\Desktop\student-management
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\Restart-CourseDevOps.ps1
```

The script attempts to start Docker Desktop (standard installation path), waits for the Linux engine, starts SonarQube, Jenkins and Nexus in order, verifies local connectivity, prompts for fresh AWS CLI credentials, invokes the existing session recovery, applies the corrected Grafana manifest before checking all five deployments, and opens four separate port-forward terminals. It checks the HTTP endpoints and prints their URLs. Keep the terminals open. Wait for `RESTART COMPLETE`. Copy AWS credentials **only when prompted**. No Jenkins build starts automatically.

Optional modes (choose one):

```powershell
# Start only the local CI services, without AWS.
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\Restart-CourseDevOps.ps1 -LocalOnly
# After a deployment replaces pods, close old forward windows and reopen all four.
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\Restart-CourseDevOps.ps1 -PortsOnly
# Start everything except the four forwards.
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\Restart-CourseDevOps.ps1 -NoPortForwards
# Full startup plus browser tabs (optional).
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\Restart-CourseDevOps.ps1 -OpenBrowser
# Full startup without automatic EC2 reboot.
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\Restart-CourseDevOps.ps1 -NoReboot
```

`-PortsOnly` assumes the AWS session and workloads are already ready. It does not refresh credentials. All forwards bind to 127.0.0.1, target a Ready pod selected from the actual deployment labels, and refuse to take over occupied local ports. If a pod changes, close the old four forwarding terminals and run `-PortsOnly` again. If a check fails, inspect the error and follow the manual fallback below.

After startup, verify your Course records and take a new backup before running Jenkins. Do not rerun a pipeline just to restart the environment. The GitHub webhook is optional and has a separate startup procedure (section 7), because it needs private credentials and may launch builds. Before ending Learner Lab, back up MySQL and finish builds.

## Manual fallback and troubleshooting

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
| Global demonstration pipeline | http://localhost:8082/job/pipeline-course-global/ |
| Backend CI pipeline | http://localhost:8082/job/pipeline-course-management/ |
| AWS infrastructure pipeline | http://localhost:8082/job/pipeline-course-cloud/ |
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

## 5. AWS Academy Learner Lab — one session startup command

**Temporary AWS credentials still expire.** The solution is an automated refresh/recovery workflow, not permanent AWS access keys. It uses the existing `refresh-course-aws.ps1` and `course-db-recovery.ps1`; neither script needs to be replaced by this update.

Before running: ensure Jenkins is ready, start Learner Lab, finish all course builds (including scheduled/queued builds), and pause the webhook receiver/tunnel. Do not run the global pipeline or other course jobs concurrently with recovery. There is no cross-job lock.

```powershell
cd C:\Users\yasmi\Desktop\student-management
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\devops\course\cloud\start-course-session.ps1 -ApplyGrafanaManifest
```

After the prompt appears, open **AWS Details > AWS CLI > Show**, copy the entire fresh block (all three credential values from the same session), and press Enter in PowerShell. Do not copy another command in between. The existing refresh script checks the account, updates `%USERPROFILE%\.aws\credentials` and the three existing Jenkins Secret text IDs, and uses its Windows DPAPI-protected Jenkins API token cache. If it asks for a token, supply the existing Jenkins API token privately, not the AWS session token. The wrapper clears conflicting AWS environment overrides **inside its own process** and uses the default profile. If your calling PowerShell has stale environment variables, clear them in that shell before running manual AWS/kubectl commands (see troubleshooting).

### What the script does

| Step | Automated behavior |
|---|---|
| Credentials | Refresh local and Jenkins AWS values together; stop if any update fails. |
| Cluster | Verify account, `course-eks` ACTIVE, `us-east-1`, and ACTIVE `course-node-group` with desired size 1. Update kubeconfig. |
| Worker | Wait up to 300 seconds (plus individual API-call time) for one schedulable Ready course worker. |
| Conditional reboot | Only if no Kubernetes nodes are registered after the wait: find the current EKS-managed ASG member dynamically, require exactly one InService/Healthy instance and EC2 running with both status checks OK, recheck membership and registration, and request **one** reboot. |
| After reboot | Wait up to 600 seconds (plus API-call time). If still not Ready, stop for diagnosis. If any nodes were already registered but NotReady, stop rather than reboot automatically. |
| Storage | Verify the Ready worker providerID against the managed ASG instance, then invoke existing Recover mode. It verifies the old PV affinity and restores the latest checksum-verified backup if the old worker no longer exists and the hostname changed. |
| Grafana | With `-ApplyGrafanaManifest`, server-side dry run and apply the repository Grafana manifest after database recovery, before waiting for all deployments. The bundled corrected manifest includes 1Gi emptyDir, disabled optional plugin preinstallation and a startup probe. |
| Application | Wait for all five deployments, check MySQL PVC Bound and PV affinity, and display final status. |

Expected final message:

```text
SESSION READY: credentials refreshed, worker Ready, storage Bound, all five deployments Ready.
```

No Jenkins build, Terraform apply/destroy, node-group recreation or `-InitializeEmpty` is triggered. A healthy, unchanged worker follows the no-reboot/no-storage-change path. An interrupted storage recovery marker causes an early stop. Automatic reboot can be disabled:

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\devops\course\cloud\start-course-session.ps1 -NoReboot -ApplyGrafanaManifest
```

The two wait durations are configurable via `-RegistrationWaitSeconds` and `-AfterRebootWaitSeconds`. If any check fails, do not start the global pipeline.

## 6. Check records, back up, and run the global pipeline

Check Grafana before a final rehearsal:

```powershell
kubectl -n course-management get deployment course-grafana
kubectl -n course-management exec deployment/course-grafana -- du -sh /var/lib/grafana
kubectl -n course-management get events --sort-by=.lastTimestamp | Select-Object -Last 20
```

Observe Grafana for at least 5–10 minutes and inspect whether new evictions occur. Old events and terminal pods are historical evidence, not proof of a new eviction. Commit the corrected manifest and restart scripts before running a new global build, otherwise Jenkins may deploy an older revision. Global Build #3 failed on an EKS DNS lookup during Angular verification; network retry hardening is not part of this restart package. Validate the correction before Build #4.


Use a separate PowerShell window for the port-forward (leave it running):

```powershell
kubectl --context arn:aws:eks:us-east-1:901709728619:cluster/course-eks -n course-management port-forward svc/course-frontend 4200:8080
```

Open http://localhost:4200/ and verify expected Course records. Also check http://localhost:4200/student/courses. A successful SQL import or Ready pod does not independently prove that all expected records survived. If records are missing, stop and inspect older backups before making a new baseline.

Once records are verified, run from the repository root:

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\devops\course\cloud\course-db-recovery.ps1 -Mode Backup
```

Require `BACKUP PASSED`. Backups and SHA-256 sidecars are stored outside the repository under `%LOCALAPPDATA%\CourseManagement\901709728619\course-eks\backups`. Keep older copies securely; do not commit SQL dumps. The newest verified backup is the recovery point; changes after the last backup can be lost.

When a new delivery is required, open http://localhost:8082/job/pipeline-course-global/, select **Build with Parameters**, leave `APPLY_INFRA` unchecked and click **Build**. No individual pipeline rebuild is needed. The default global pipeline reuses the existing infrastructure after a no-change Terraform plan. Do not apply a changed plan without review; the infrastructure job is reserved for deliberate infrastructure operations.

The unified pipeline was successfully executed in Build #2 (15 minutes, SUCCESS; email received). The existing individual jobs remain available for targeted troubleshooting. Do not run them concurrently with global. The global pipeline itself currently fails immediately if preflight finds no Ready worker; the startup wrapper runs first to address this condition without modifying the validated Jenkinsfile.

### Access the deployed services (separate terminals)

| Service | Command | URL |
|---|---|---|
| Angular | `kubectl -n course-management port-forward svc/course-frontend 4200:8080` | http://localhost:4200/ |
| Backend Swagger | `kubectl -n course-management port-forward svc/course-app 8090:8089` | http://localhost:8090/student/swagger-ui/index.html |
| Prometheus | `kubectl -n course-management port-forward svc/course-prometheus 9090:9090` | http://localhost:9090/targets |
| Grafana | `kubectl -n course-management port-forward svc/course-grafana 3002:3000` | http://localhost:3002/d/course-observability |

Use the course kubeconfig context (verify with `kubectl config current-context`); avoid operating on another teammate's cluster. Port-forwards stop when their terminal closes; relaunch them after restarting the PC or if the backing pod changes. Use the existing Grafana admin credential privately.

## 7. Optional: restart GitHub webhook

The validated webhook triggers **backend CI only** (`pipeline-course-management`). Global delivery remains manual. Do not expose Jenkins port 8082 directly through ngrok. Restart only if you need automatic CI and no global/recovery operation is active.

In a separate terminal:

```powershell
ngrok http 8787
```

In another terminal at the repository root, with the **existing** GitHub webhook secret and Jenkins webhook API token available privately:

```powershell
py -3 .\devops\course\webhook\receiver.py --tunnel https://struggle-freezing-unison.ngrok-free.dev
```

Enter the existing values when prompted. Do not use `--setup` routinely; it generates a new secret that must be saved in GitHub. Confirm the live ngrok HTTPS hostname matches the configured webhook URL ending in `/github/course`. Confirm only one receiver is listening on port 8787 and the signed ping tests pass. If the secret was lost, use the validated setup flow to rotate it on your own hook only. Do not touch teammates' hooks. This update does not add persistent webhook credential storage.

## 8. Troubleshooting

| Symptom | Action |
|---|---|
| Docker connection error | Start Docker Desktop and retry `docker info`. |
| Jenkins startup fails at SonarQube status check | Run section 2; wait until SonarQube returns `UP`. |
| Jenkins/Nexus unavailable | Inspect containers and logs. |
| Jenkins uses an old Jenkinsfile | Check branch `*/feature/course-management`, script path, remote commit and disable Lightweight checkout. |
| AWS `voc-cancel-cred` explicit deny | Check lab status and budget, renew the lab session and copy fresh credentials. If denied with fresh credentials, contact the instructor. |
| Grafana `Evicted`: emptyDir data exceeds 256Mi | Use the bundled corrected manifest, commit it to the course branch so Jenkins cannot revert it, and observe stability. |
| Global pipeline DNS error resolving EKS endpoint | Check host and Docker DNS; do not hardcode endpoint IPs. Bounded retries in deployment tooling remain pending. |
| AWS `ExpiredToken`, `InvalidClientTokenId` | Start/renew Learner Lab and rerun the complete startup script; all three secrets must come from the same session. |
| Jenkins API token rejected | Use the existing refresh script with `-ResetJenkinsToken` after copying fresh AWS credentials; then rerun startup. |
| Zero Kubernetes nodes | Startup waits, then tries one conditional reboot only if ASG membership and EC2 checks match. If it stops, inspect node group/ASG and EC2 status. |
| Registered node NotReady | Inspect `kubectl describe node`; wrapper does not reboot this case automatically. |
| PV affinity mismatch / MySQL Pending | Run existing recovery through startup. Do not manually delete PV/PVC or secrets. |
| Recovery marker exists | Inspect interrupted recovery before taking further action; do not delete marker blindly. |
| Global preflight fails | Confirm `SESSION READY`, inspect logs, rerun startup if needed, then start a new global build. |
| Port conflict or memory pressure | Inspect `docker ps` and `docker stats --no-stream`; stop only unrelated containers you own. |

If stale AWS environment overrides remain in your interactive terminal, clear only the session-specific overrides before manual commands (not Windows persistent settings):

```powershell
'AWS_ACCESS_KEY_ID','AWS_SECRET_ACCESS_KEY','AWS_SESSION_TOKEN','AWS_SECURITY_TOKEN','AWS_DEFAULT_PROFILE','AWS_SHARED_CREDENTIALS_FILE','AWS_CONFIG_FILE','AWS_ROLE_ARN','AWS_WEB_IDENTITY_TOKEN_FILE','AWS_ROLE_SESSION_NAME' | ForEach-Object { Remove-Item "Env:$_" -ErrorAction SilentlyContinue }
$env:AWS_PROFILE = 'default'
aws sts get-caller-identity --region us-east-1 --profile default
aws eks update-kubeconfig --region us-east-1 --name course-eks --profile default
```

Worker diagnostics (read-only):

```powershell
aws eks describe-nodegroup --cluster-name course-eks --nodegroup-name course-node-group --region us-east-1 --query 'nodegroup.{Status:status,Scaling:scalingConfig,Health:health}' --output json
$asg = aws eks describe-nodegroup --cluster-name course-eks --nodegroup-name course-node-group --region us-east-1 --query 'nodegroup.resources.autoScalingGroups[0].name' --output text
aws autoscaling describe-auto-scaling-groups --auto-scaling-group-names $asg --region us-east-1 --output json
aws autoscaling describe-scaling-activities --auto-scaling-group-name $asg --region us-east-1 --max-items 10 --query 'Activities[].{Time:StartTime,Action:Description,Cause:Cause,Status:StatusCode}' --output json
kubectl get nodes -o wide
kubectl -n course-management get pods -o wide
kubectl -n course-management get pvc
kubectl -n course-management get events --sort-by=.lastTimestamp
```

Local diagnostics:

```powershell
docker ps -a
docker logs --tail 80 course-sonar-sonarqube-1
docker logs --tail 80 course-jenkins
docker logs --tail 80 course-nexus
docker stats --no-stream
```

Do not publish secrets or reinstall the stack simply because a check fails.

## 9. End the session safely

1. Finish all course builds; stop receiver/ngrok (Ctrl+C) and application writes, then run the Backup command in section 6 **before** ending Learner Lab. Require `BACKUP PASSED` and retain the SQL/checksum. If backup fails, investigate before ending the lab where possible.
2. Stop port-forwards with Ctrl+C. End Learner Lab when finished. Its temporary credentials must be refreshed for the next session.
3. Optionally stop local services, only after active builds finish:

```powershell
docker stop course-jenkins course-nexus course-sonar-sonarqube-1 course-sonar-db-1
```

Never use `docker compose down -v` or `docker volume prune` for routine restart. Preserve Jenkins home, SonarQube database/configuration, Nexus artifacts, the Terraform state volume `course-eks-terraform-state`, and the local SQL backups. Keep the SonarQube `.env` private. Stopping Docker or your PC does not destroy AWS resources; check lab budget and AWS resources. When the project is finished, use the reviewed dedicated DESTROY procedure with valid credentials, not the global pipeline. Never delete Terraform state while its resources still exist.

## 10. Scope, known limitations and references

The prior startup block is preserved from the original README. Credential refresh, conditional reboot (manually), SQL restore and global Build #2 were observed in the project's logs. The previous session wrapper was reported completed, and Grafana subsequently became accessible. The updated session wrapper and new full restart launcher have not been executed on Windows or against the live lab. The corrected Grafana storage limit and startup probe still require sustained runtime validation. The launcher does not fix intermittent Docker DNS or enable automatic full-pipeline webhook triggering. This is an operational workaround, not a fix for the underlying kubelet registration issue. AWS scaling history confirmed worker replacements after stopped/terminated instance health checks; the original stop initiator and precise kubelet registration failure are not established. The existing local PV depends on node hostname; same-hostname replacement is not reliably detected and requires manual investigation. Restored records and backups should be checked, and the backup only covers the state at its creation. No new IAM permissions, services or persistent cloud storage are provisioned. If EKS or the entire lab account is removed, this script stops; infrastructure reconstruction is a separate task.

- [AWS CLI environment variables and precedence](https://docs.aws.amazon.com/cli/latest/userguide/cli-configure-envvars.html)
- [AWS temporary security credentials](https://docs.aws.amazon.com/IAM/latest/UserGuide/id_credentials_temp_use-resources.html)
- [EKS troubleshooting](https://docs.aws.amazon.com/eks/latest/userguide/troubleshooting.html)
- [EC2 Auto Scaling group CLI](https://docs.aws.amazon.com/cli/latest/reference/autoscaling/describe-auto-scaling-groups.html)
- [EC2 instance reboot](https://docs.aws.amazon.com/AWSEC2/latest/UserGuide/ec2-instance-reboot.html)
- [Kubernetes persistent volumes](https://kubernetes.io/docs/concepts/storage/persistent-volumes/)
- [Kubernetes rollout status](https://kubernetes.io/docs/reference/kubectl/generated/kubectl_rollout/kubectl_rollout_status/)
- [Docker persistent volumes](https://docs.docker.com/engine/storage/volumes/)
- [Jenkins credential management](https://www.jenkins.io/doc/book/using/using-credentials/)
- [Grafana configuration](https://grafana.com/docs/grafana/latest/setup-grafana/configure-grafana/)
- [Kubernetes port forwarding](https://kubernetes.io/docs/reference/kubectl/generated/kubectl_port-forward/)
- [Kubernetes probes](https://kubernetes.io/docs/concepts/workloads/pods/probes/)
- [Amazon EKS pricing](https://aws.amazon.com/eks/pricing/)
