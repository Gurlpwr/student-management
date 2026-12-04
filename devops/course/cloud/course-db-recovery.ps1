# Windows PowerShell 5.1+; no new IAM roles or AWS services.
[CmdletBinding()]
param(
    [Parameter(Mandatory=$true)] [ValidateSet('Backup','Recover')] [string]$Mode,
    [switch]$InitializeEmpty
)
$ErrorActionPreference = 'Stop'
$account = '901709728619'
$region = 'us-east-1'
$cluster = 'course-eks'
$context = "arn:aws:eks:${region}:${account}:cluster/$cluster"
$ns = 'course-management'
$pvName = 'course-mysql-local-pv'
$pvcName = 'course-mysql-pvc'
$backupDir = Join-Path $env:LOCALAPPDATA "CourseManagement\$account\$cluster\backups"
$marker = Join-Path $backupDir 'recovery-in-progress.txt'
$repo = (Get-Location).Path
$manifestDir = Join-Path $repo 'devops\course\k8s'
function Invoke-Kube {
    & kubectl --context $context @args
    if ($LASTEXITCODE -ne 0) { throw 'kubectl command failed. Inspect the error above.' }
}
function Invoke-Aws {
    & aws @args
    if ($LASTEXITCODE -ne 0) { throw 'AWS command failed. Inspect the error above.' }
}
function Get-ReadyNode {
    $all = Invoke-Kube get nodes -o json | ConvertFrom-Json
    $ready = @($all.items | Where-Object {
        $_.metadata.labels.'eks.amazonaws.com/nodegroup' -eq 'course-node-group' -and
        -not $_.spec.unschedulable -and
        @($_.status.conditions | Where-Object { $_.type -eq 'Ready' -and $_.status -eq 'True' }).Count -eq 1
    })
    if ($ready.Count -ne 1) { throw 'Expected exactly one schedulable Ready course-node-group worker.' }
    return $ready[0].metadata.labels.'kubernetes.io/hostname'
}
function Get-MySqlPod {
    $pods = Invoke-Kube -n $ns get pods -l app=course-mysql -o json | ConvertFrom-Json
    $ready = @($pods.items | Where-Object {
        -not $_.metadata.deletionTimestamp -and
        $_.status.phase -eq 'Running' -and
        @($_.status.conditions | Where-Object { $_.type -eq 'Ready' -and $_.status -eq 'True' }).Count -eq 1
    })
    if ($ready.Count -ne 1) { throw 'Expected exactly one Ready MySQL pod.' }
    return $ready[0].metadata.name
}
# Native binary stream transfer avoids Windows PowerShell 5.1 text redirection corruption.
# Arguments here are fixed kubectl tokens or validated Kubernetes names; no embedded double quotes.
function Invoke-SqlStream([string]$pod, [string]$path, [bool]$restore) {
    if ($pod -notmatch '^[a-z0-9.-]+$') { throw 'Invalid pod name.' }
    $command = 'export MYSQL_PWD=$MYSQL_ROOT_PASSWORD; exec mysqldump -u root --single-transaction --quick --no-tablespaces --set-gtid-purged=OFF --routines --events --triggers --databases studentdb_course'
    if ($restore) { $command = 'export MYSQL_PWD=$MYSQL_ROOT_PASSWORD; exec mysql -u root --binary-mode=1 studentdb_course' }
    $tokens = @('--context', $context, '-n', $ns, 'exec')
    if ($restore) { $tokens += '-i' }
    $tokens += @($pod, '-c', 'mysql', '--', 'sh', '-ec', $command)
    $psi = New-Object System.Diagnostics.ProcessStartInfo
    $psi.FileName = (Get-Command kubectl -CommandType Application | Select-Object -First 1).Source
    $psi.Arguments = ($tokens | ForEach-Object { '"' + $_ + '"' }) -join ' '
    $psi.UseShellExecute = $false
    $psi.CreateNoWindow = $true
    $psi.RedirectStandardOutput = $true
    $psi.RedirectStandardError = $true
    $psi.RedirectStandardInput = $restore
    $p = New-Object System.Diagnostics.Process
    $p.StartInfo = $psi
    $stream = $null
    try {
        if (-not $p.Start()) { throw 'Could not start kubectl.' }
        $stderr = $p.StandardError.ReadToEndAsync()
        if ($restore) {
            $stdout = $p.StandardOutput.ReadToEndAsync()
            $stream = [IO.File]::OpenRead($path)
            $stream.CopyTo($p.StandardInput.BaseStream)
            $p.StandardInput.Close()
            $p.WaitForExit()
            $null = $stdout.GetAwaiter().GetResult()
        } else {
            $stream = [IO.File]::Open($path, [IO.FileMode]::CreateNew, [IO.FileAccess]::Write)
            $p.StandardOutput.BaseStream.CopyTo($stream)
            $p.WaitForExit()
        }
        $errText = $stderr.GetAwaiter().GetResult()
        if ($p.ExitCode -ne 0) { throw "MySQL transfer failed (exit $($p.ExitCode)): $errText" }
    } finally {
        if ($null -ne $stream) { $stream.Dispose() }
        $p.Dispose()
    }
}
function Verify-Backup([string]$path) {
    if (-not (Test-Path -LiteralPath $path -PathType Leaf) -or -not (Test-Path -LiteralPath "$path.sha256" -PathType Leaf)) { throw 'Backup or checksum missing.' }
    if ((Get-Item -LiteralPath $path).Length -lt 100) { throw 'Backup file is unexpectedly small.' }
    $expected = (Get-Content -LiteralPath "$path.sha256" -Raw).Trim()
    if ((Get-FileHash -LiteralPath $path -Algorithm SHA256).Hash -ne $expected) { throw 'Backup SHA256 mismatch.' }
    if (-not ((Get-Content -LiteralPath $path -Tail 8) -match '^-- Dump completed on ')) { throw 'Backup completion marker missing.' }
}
function Save-Backup {
    $pod = Get-MySqlPod
    $tableCount = Invoke-Kube -n $ns exec $pod -c mysql '--' sh -ec 'export MYSQL_PWD=$MYSQL_ROOT_PASSWORD; mysql -u root -N -B studentdb_course -e SHOW\ TABLES' 
    if (@($tableCount | Where-Object { $_ }).Count -eq 0) { throw 'Database has no tables. Refusing to create an empty baseline backup.' }
    $file = Join-Path $backupDir ('studentdb_course-' + (Get-Date -Format 'yyyyMMdd-HHmmss-fff') + '.sql')
    $tmp = "$file.partial"
    try {
        Invoke-SqlStream $pod $tmp $false
        if ((Get-Item -LiteralPath $tmp).Length -lt 100 -or -not ((Get-Content -LiteralPath $tmp -Tail 8) -match '^-- Dump completed on ')) { throw 'Incomplete dump.' }
        Move-Item -LiteralPath $tmp -Destination $file
        (Get-FileHash -LiteralPath $file -Algorithm SHA256).Hash | Set-Content -LiteralPath "$file.sha256" -Encoding ASCII
        Verify-Backup $file
        Write-Host "BACKUP PASSED: $file" -ForegroundColor Green
    } finally {
        if (Test-Path -LiteralPath $tmp) { Remove-Item -LiteralPath $tmp -Force }
    }
}
function Wait-NoPods([string]$label) {
    for ($i=0; $i -lt 90; $i++) {
        $items = (Invoke-Kube -n $ns get pods -l $label -o json | ConvertFrom-Json).items
        if (@($items).Count -eq 0) { return }
        Start-Sleep -Seconds 2
    }
    throw "Pods still exist for $label. No storage deletion performed by this step."
}
try {
    $actualAccount = (Invoke-Aws sts get-caller-identity --query Account --output text).Trim()
    if ($actualAccount -ne $account) { throw 'AWS account does not match course environment.' }
    if ((Invoke-Aws eks describe-cluster --name $cluster --region $region --query cluster.status --output text).Trim() -ne 'ACTIVE') { throw 'EKS cluster not ACTIVE.' }
    Invoke-Aws eks update-kubeconfig --region $region --name $cluster | Out-Null
    New-Item -ItemType Directory -Path $backupDir -Force | Out-Null
    if (Test-Path -LiteralPath $marker) { throw "An interrupted recovery is recorded at $marker. Inspect the cluster and resolve it before running this script again." }
    if ($Mode -eq 'Backup') {
        if ($InitializeEmpty) { throw 'InitializeEmpty is only valid with Recover.' }
        Save-Backup
        return
    }
    Invoke-Kube wait --for=condition=Ready node -l eks.amazonaws.com/nodegroup=course-node-group --timeout=180s | Out-Host
    $node = Get-ReadyNode
    if ($node -notmatch '^ip-[0-9-]+\.ec2\.internal$') { throw 'Unexpected node hostname.' }
    $pv = Invoke-Kube get pv $pvName -o json | ConvertFrom-Json
    $pvc = Invoke-Kube -n $ns get pvc $pvcName -o json | ConvertFrom-Json
    if ($pv.spec.hostPath.path -ne '/var/lib/course-management/mysql' -or $pv.spec.persistentVolumeReclaimPolicy -ne 'Retain' -or $pvc.spec.volumeName -ne $pvName -or $pv.spec.claimRef.name -ne $pvcName -or $pv.spec.claimRef.namespace -ne $ns -or $pv.spec.claimRef.uid -ne $pvc.metadata.uid) { throw 'Unexpected PV/PVC configuration. Refusing recovery.' }
    $terms = @($pv.spec.nodeAffinity.required.nodeSelectorTerms)
    $expr = @($terms[0].matchExpressions)
    if ($terms.Count -ne 1 -or $expr.Count -ne 1 -or $expr[0].key -ne 'kubernetes.io/hostname' -or $expr[0].operator -ne 'In' -or @($expr[0].values).Count -ne 1) { throw 'Unexpected node affinity.' }
    $oldNode = $expr[0].values[0]
    Write-Host "PV worker: $oldNode | Ready worker: $node"
    if ($oldNode -eq $node) {
        Invoke-Kube -n $ns rollout status deployment/course-mysql --timeout=420s | Out-Host
        Invoke-Kube -n $ns rollout status deployment/course-app --timeout=420s | Out-Host
        Write-Host 'RECOVERY CHECK PASSED: Existing storage and workloads ready. No storage changed.' -ForegroundColor Green
        return
    }
    if ($oldNode -notmatch '^ip-(\d{1,3}-\d{1,3}-\d{1,3}-\d{1,3})\.ec2\.internal$') { throw 'Cannot verify old EC2 worker identity.' }
    $oldIP = $Matches[1] -replace '-', '.'
    $allNodes = (Invoke-Kube get nodes -o json | ConvertFrom-Json).items
    if (@($allNodes | Where-Object { $_.metadata.labels.'kubernetes.io/hostname' -eq $oldNode }).Count -gt 0) { throw 'Old node still registered. Refusing to reset storage.' }
    $oldInstances = Invoke-Aws ec2 describe-instances --region $region --filters "Name=private-ip-address,Values=$oldIP" 'Name=instance-state-name,Values=pending,running,stopping,stopped,shutting-down' --query 'Reservations[].Instances[].InstanceId' --output json | ConvertFrom-Json
    if (@($oldInstances | Where-Object { $_ }).Count -gt 0) { throw 'An EC2 instance with the old address still exists. Refusing to reset storage.' }
    $backup = Get-ChildItem -LiteralPath $backupDir -Filter 'studentdb_course-*.sql' -File | Sort-Object Name -Descending | Select-Object -First 1
    if ($null -ne $backup) {
        if ($InitializeEmpty) { throw 'Backup exists. Omit InitializeEmpty to restore it.' }
        Verify-Backup $backup.FullName
        Write-Host "Will restore: $($backup.FullName)"
    } elseif (-not $InitializeEmpty) { throw 'No backup exists. Use -InitializeEmpty ONLY if you accept an empty database.' }
    # Verify existing credentials without reading secret contents.
    Invoke-Kube -n $ns get secret course-db -o name | Out-Null
    Invoke-Kube -n $ns get secret course-registry -o name | Out-Null
    Invoke-Kube -n $ns get deployment course-app -o name | Out-Null
    Invoke-Kube -n $ns get deployment course-mysql -o name | Out-Null
    foreach ($f in @('mysql-pv.yaml','mysql-pvc.yaml','mysql-deployment.yaml','mysql-service.yaml')) {
        if (-not (Test-Path -LiteralPath (Join-Path $manifestDir $f) -PathType Leaf)) { throw "Missing $f. Run from repository root." }
    }
    $template = Get-Content -LiteralPath (Join-Path $manifestDir 'mysql-pv.yaml') -Raw
    if (-not $template.Contains('REPLACE_NODE_HOSTNAME')) { throw 'Unexpected PV template.' }
    $stamp = Get-Date -Format 'yyyyMMdd-HHmmss-fff'
    $audit = Join-Path $backupDir "recovery-$stamp"
    New-Item -ItemType Directory -Path $audit | Out-Null
    $pv | ConvertTo-Json -Depth 60 | Set-Content -LiteralPath (Join-Path $audit 'old-pv.json') -Encoding UTF8
    $pvc | ConvertTo-Json -Depth 60 | Set-Content -LiteralPath (Join-Path $audit 'old-pvc.json') -Encoding UTF8
    $newPV = Join-Path $audit 'new-pv.yaml'
    [IO.File]::WriteAllText($newPV, $template.Replace('REPLACE_NODE_HOSTNAME',$node), (New-Object Text.UTF8Encoding($false)))
    "Recovery started $stamp; old=$oldNode; new=$node; audit=$audit; backup=$($backup.FullName)" | Set-Content -LiteralPath $marker -Encoding UTF8
    Write-Host 'Replacing stale PV/PVC metadata only; existing Secrets preserved.' -ForegroundColor Yellow
    Invoke-Kube -n $ns scale deployment/course-app deployment/course-mysql --replicas=0 | Out-Host
    Wait-NoPods 'app=course-app'
    Wait-NoPods 'app=course-mysql'
    # Recheck target before changing storage.
    if ((Get-ReadyNode) -ne $node) { throw 'Worker changed during recovery.' }
    Invoke-Kube -n $ns delete pvc $pvcName --wait=true --timeout=120s | Out-Host
    Invoke-Kube delete pv $pvName --wait=true --timeout=120s | Out-Host
    Invoke-Kube create -f $newPV | Out-Host
    Invoke-Kube apply -f (Join-Path $manifestDir 'mysql-pvc.yaml') -f (Join-Path $manifestDir 'mysql-service.yaml') -f (Join-Path $manifestDir 'mysql-deployment.yaml') | Out-Host
    Invoke-Kube -n $ns scale deployment/course-mysql --replicas=1 | Out-Host
    Invoke-Kube -n $ns rollout status deployment/course-mysql --timeout=420s | Out-Host
    $pod = Get-MySqlPod
    if ($null -ne $backup) {
        Verify-Backup $backup.FullName
        # Only restore into a database with no existing tables (application remains stopped).
        $existingTables = @(Invoke-Kube -n $ns exec $pod -c mysql '--' sh -ec 'export MYSQL_PWD=$MYSQL_ROOT_PASSWORD; mysql -u root -N -B studentdb_course -e SHOW\ TABLES')
        if ($existingTables.Count -ne 0) { throw 'Target DB contains tables. Refusing automatic overwrite.' }
        Invoke-SqlStream $pod $backup.FullName $true
        Write-Host 'SQL restore completed.' -ForegroundColor Green
    } else { Write-Host 'No backup existed; empty database initialization explicitly requested.' -ForegroundColor Yellow }
    Invoke-Kube -n $ns scale deployment/course-app --replicas=1 | Out-Host
    Invoke-Kube -n $ns rollout status deployment/course-app --timeout=420s | Out-Host
    Invoke-Kube -n $ns get pods -o wide | Out-Host
    Invoke-Kube -n $ns get pvc -o wide | Out-Host
    Remove-Item -LiteralPath $marker
    Write-Host 'RECOVERY PASSED: MySQL and backend are Ready.' -ForegroundColor Green
    Write-Host 'Run Backup mode to save a verified baseline, and then run the Jenkins backend deployment with the Phase 11 image.'
} catch {
    Write-Error -ErrorAction Continue ("Stopped: " + $_.Exception.Message)
    if (Test-Path -LiteralPath $marker) { Write-Warning "Recovery interrupted. Marker retained: $marker. Do not delete or rerun blindly." }
    exit 1
}
