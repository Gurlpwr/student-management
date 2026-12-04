# Windows PowerShell 5.1+. Run after local services are ready and Learner Lab is active.
# Do not run while any Jenkins course job, Terraform action, or DB recovery is active.
[CmdletBinding()]
param(
    [ValidateRange(30,900)][int]$RegistrationWaitSeconds = 300,
    [ValidateRange(60,1800)][int]$AfterRebootWaitSeconds = 600,
    [switch]$NoReboot,
    [switch]$ApplyGrafanaManifest
)
$ErrorActionPreference = 'Stop'
$region = 'us-east-1'
$account = '901709728619'
$cluster = 'course-eks'
$group = 'course-node-group'
$ns = 'course-management'
$context = "arn:aws:eks:${region}:${account}:cluster/$cluster"
$root = (Resolve-Path (Join-Path $PSScriptRoot '..\..\..')).Path
$refresh = Join-Path $PSScriptRoot 'refresh-course-aws.ps1'
$recovery = Join-Path $PSScriptRoot 'course-db-recovery.ps1'
$selector = "eks.amazonaws.com/nodegroup=$group"
$rebooted = $false

function Invoke-Aws {
    $result = & aws @args --region $region --profile default --no-cli-pager --cli-connect-timeout 10 --cli-read-timeout 30
    if ($LASTEXITCODE -ne 0) { throw 'AWS CLI failed. Inspect the preceding error.' }
    return $result
}
function Invoke-AwsJson {
    $raw = Invoke-Aws @args --output json
    return (($raw -join "`n") | ConvertFrom-Json)
}
function Invoke-Kube {
    $result = & kubectl --context $context --request-timeout=30s @args
    if ($LASTEXITCODE -ne 0) { throw 'Kubernetes API command failed. Check credentials and cluster access.' }
    return $result
}
function Get-Nodes {
    $raw = Invoke-Kube get nodes -o json
    return (($raw -join "`n") | ConvertFrom-Json)
}
function Get-ReadyCourseNodes($doc) {
    $doc.items | Where-Object {
        $_.metadata.labels.'eks.amazonaws.com/nodegroup' -eq $group -and
        -not $_.spec.unschedulable -and
        @($_.status.conditions | Where-Object { $_.type -eq 'Ready' -and $_.status -eq 'True' }).Count -eq 1
    }
}
function Wait-CourseNode([int]$seconds) {
    $deadline = [DateTime]::UtcNow.AddSeconds($seconds)
    do {
        $doc = Get-Nodes
        $ready = @(Get-ReadyCourseNodes $doc)
        if ($ready.Count -gt 1) { throw 'Multiple Ready course workers. Refusing single-worker recovery.' }
        if ($ready.Count -eq 1) { return $ready[0] }
        Write-Host "Waiting for $group registration/readiness..."
        if ([DateTime]::UtcNow -ge $deadline) { break }
        Start-Sleep -Seconds 10
    } while ([DateTime]::UtcNow -lt $deadline)
    return $null
}
function Get-NodeGroup {
    $d = Invoke-AwsJson eks describe-nodegroup --cluster-name $cluster --nodegroup-name $group
    if ($d.nodegroup.status -ne 'ACTIVE' -or $d.nodegroup.scalingConfig.desiredSize -ne 1) {
        throw 'Expected ACTIVE course node group with desired size 1. Inspect EKS node group health.'
    }
    if (@($d.nodegroup.health.issues | Where-Object { $_ }).Count -gt 0) {
        throw 'EKS node group reports health issues. Inspect before performing recovery.'
    }
    return $d.nodegroup
}
function Get-CurrentWorker([switch]$RequireHealthyStatus) {
    $ng = Get-NodeGroup
    $groups = @($ng.resources.autoScalingGroups | Where-Object { $_ })
    if ($groups.Count -ne 1 -or -not $groups[0].name) { throw 'Expected exactly one managed Auto Scaling group.' }
    $d = Invoke-AwsJson autoscaling describe-auto-scaling-groups --auto-scaling-group-names $groups[0].name
    $asgs = @($d.AutoScalingGroups | Where-Object { $_ })
    if ($asgs.Count -ne 1 -or $asgs[0].DesiredCapacity -ne 1) { throw 'Unexpected Auto Scaling group or capacity.' }
    $members = @($asgs[0].Instances | Where-Object { $_ })
    if ($members.Count -ne 1 -or $members[0].LifecycleState -ne 'InService' -or $members[0].HealthStatus -ne 'Healthy') {
        throw 'Auto Scaling worker not uniquely InService/Healthy. Do not reboot; inspect scaling activities.'
    }
    $id = $members[0].InstanceId
    if ($id -notmatch '^i-[0-9a-f]+$') { throw 'Invalid EC2 worker ID.' }
    if ($RequireHealthyStatus) {
        $ec2 = Invoke-AwsJson ec2 describe-instance-status --instance-ids $id --include-all-instances
        $status = @($ec2.InstanceStatuses | Where-Object { $_.InstanceId -eq $id })
        if ($status.Count -ne 1 -or $status[0].InstanceState.Name -ne 'running' -or $status[0].InstanceStatus.Status -ne 'ok' -or $status[0].SystemStatus.Status -ne 'ok') {
            throw 'EC2 worker not running with both status checks OK. Inspect AWS; no automatic start/terminate performed.'
        }
    }
    return $id
}

try {
    Set-Location -LiteralPath $root
    foreach ($tool in @('aws','kubectl','powershell.exe')) { Get-Command $tool -ErrorAction Stop | Out-Null }
    foreach ($file in @($refresh,$recovery)) { if (-not (Test-Path -LiteralPath $file -PathType Leaf)) { throw "Missing required script: $file" } }
    $marker = Join-Path $env:LOCALAPPDATA "CourseManagement\$account\$cluster\backups\recovery-in-progress.txt"
    if (Test-Path -LiteralPath $marker) { throw 'Previous database recovery is incomplete. Inspect its marker and logs; do not rerun blindly.' }
    $login = Invoke-WebRequest -Uri 'http://localhost:8082/login' -UseBasicParsing -TimeoutSec 10
    if ($login.StatusCode -ne 200) { throw 'Start Jenkins before refreshing its AWS secrets.' }
    # Scope these changes to this process and its children; do not change Windows user/system settings.
    foreach ($name in @('AWS_ACCESS_KEY_ID','AWS_SECRET_ACCESS_KEY','AWS_SESSION_TOKEN','AWS_SECURITY_TOKEN','AWS_DEFAULT_PROFILE','AWS_SHARED_CREDENTIALS_FILE','AWS_CONFIG_FILE','AWS_ROLE_ARN','AWS_WEB_IDENTITY_TOKEN_FILE','AWS_ROLE_SESSION_NAME')) {
        Remove-Item "Env:$name" -ErrorAction SilentlyContinue
    }
    $env:AWS_PROFILE = 'default'
    $env:AWS_REGION = $region
    $env:AWS_DEFAULT_REGION = $region
    $env:AWS_PAGER = ''
    $env:AWS_CLI_AUTO_PROMPT = 'off'
    Write-Host 'Pause webhook traffic and finish all course Jenkins builds before continuing.' -ForegroundColor Yellow
    Read-Host 'Start Learner Lab, copy the full fresh AWS CLI credentials block, then press Enter' | Out-Null
    & powershell.exe -NoProfile -ExecutionPolicy Bypass -File $refresh
    if ($LASTEXITCODE -ne 0) { throw 'Credential refresh failed. Do not start a cloud build.' }
    $identity = Invoke-AwsJson sts get-caller-identity
    if ($identity.Account -ne $account) { throw 'Wrong AWS account.' }
    $eks = Invoke-AwsJson eks describe-cluster --name $cluster
    if ($eks.cluster.status -ne 'ACTIVE' -or $eks.cluster.arn -ne $context) { throw 'Expected existing ACTIVE course EKS cluster. No provisioning attempted.' }
    Invoke-Aws eks update-kubeconfig --name $cluster | Out-Host
    Get-NodeGroup | Out-Null
    Write-Host 'Checking worker readiness...' -ForegroundColor Cyan
    $node = Wait-CourseNode $RegistrationWaitSeconds
    if ($null -eq $node) {
        if ($NoReboot) { throw 'Worker readiness timeout; automatic reboot disabled.' }
        # Conservative: no reboot if any Kubernetes nodes exist, even NotReady nodes.
        $doc = Get-Nodes
        if (@($doc.items | Where-Object { $_ }).Count -ne 0) { throw 'Kubernetes has registered nodes but no Ready course worker. Inspect kubectl describe node; no automatic reboot.' }
        $id = Get-CurrentWorker -RequireHealthyStatus
        Write-Warning "No registered nodes after wait. One healthy running course ASG member: $id. Attempting one reboot."
        # Recheck both conditions immediately before changing EC2 state.
        $doc = Get-Nodes
        if (@($doc.items | Where-Object { $_ }).Count -ne 0) { throw 'A node registered during preflight. Rerun the startup check rather than rebooting.' }
        if ((Get-CurrentWorker -RequireHealthyStatus) -ne $id) { throw 'Auto Scaling membership changed. No reboot performed.' }
        Invoke-Aws ec2 reboot-instances --instance-ids $id | Out-Host
        $rebooted = $true
        $node = Wait-CourseNode $AfterRebootWaitSeconds
        if ($null -eq $node) { throw 'Worker did not become Ready after one reboot. Inspect node registration; no repeated reboot.' }
    }
    $currentId = Get-CurrentWorker
    if ($node.spec.providerID -notmatch ('/' + [regex]::Escape($currentId) + '$')) { throw 'Ready node does not match current Auto Scaling member. Inspect worker identity.' }
    Write-Host "Ready worker: $($node.metadata.name) ($currentId)" -ForegroundColor Green
    Write-Host 'Checking/restoring MySQL storage using the existing recovery script...' -ForegroundColor Cyan
    & powershell.exe -NoProfile -ExecutionPolicy Bypass -File $recovery -Mode Recover
    if ($LASTEXITCODE -ne 0) { throw 'Database recovery failed. Inspect recovery logs; never retry with InitializeEmpty.' }
    if ($ApplyGrafanaManifest) {
        $manifest = Join-Path $root 'devops\course\monitoring\grafana.yaml'
        if (-not (Test-Path -LiteralPath $manifest -PathType Leaf)) { throw 'Corrected Grafana manifest missing.' }
        # Apply only the checked-in Course Grafana resources, before waiting on Grafana.
        Write-Host 'Applying corrected Grafana manifest...' -ForegroundColor Cyan
        Invoke-Kube apply --dry-run=server -f $manifest | Out-Host
        Invoke-Kube apply -f $manifest | Out-Host
    }
    foreach ($name in @('course-mysql','course-app','course-frontend','course-prometheus','course-grafana')) {
        # Rollout waits can exceed a generic 30s request timeout; use the rollout-specific timeout.
        & kubectl --context $context -n $ns rollout status "deployment/$name" --timeout=420s
        if ($LASTEXITCODE -ne 0) { throw "Deployment $name did not become ready." }
    }
    $pvc = ((Invoke-Kube -n $ns get pvc course-mysql-pvc -o json) -join "`n") | ConvertFrom-Json
    if ($pvc.status.phase -ne 'Bound' -or $pvc.spec.volumeName -ne 'course-mysql-local-pv') { throw 'Unexpected MySQL PVC state.' }
    $pv = ((Invoke-Kube get pv course-mysql-local-pv -o json) -join "`n") | ConvertFrom-Json
    $workerHostname = $node.metadata.labels.'kubernetes.io/hostname'
    $affinity = @($pv.spec.nodeAffinity.required.nodeSelectorTerms | ForEach-Object { $_.matchExpressions } | Where-Object { $_.key -eq 'kubernetes.io/hostname' -and $_.operator -eq 'In' })
    if ($affinity.Count -ne 1 -or @($affinity[0].values).Count -ne 1 -or $affinity[0].values[0] -ne $workerHostname) { throw 'MySQL PV does not match Ready worker.' }
    Invoke-Kube get nodes -o wide | Out-Host
    Invoke-Kube -n $ns get pods -o wide | Out-Host
    Invoke-Kube -n $ns get pvc | Out-Host
    Write-Host 'SESSION READY: credentials refreshed, worker Ready, storage Bound, all five deployments Ready.' -ForegroundColor Green
    Write-Host 'Verify expected course records and create a fresh backup before running pipeline-course-global (APPLY_INFRA=false).'
    Write-Host 'No Jenkins job was launched. Restart webhook only if needed.'
    exit 0
} catch {
    Write-Host ("SESSION STOPPED: " + $_.Exception.Message) -ForegroundColor Red
    if ($rebooted) { Write-Warning 'One EC2 reboot was requested in this run. Do not retry repeatedly; inspect the underlying issue.' }
    Write-Warning 'Do not launch global Jenkins until the issue is resolved. No Terraform apply/destroy or empty database initialization was requested.'
    exit 1
}
