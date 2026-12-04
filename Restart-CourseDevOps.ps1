# Windows PowerShell 5.1; run from the repository root (or by absolute path).
[CmdletBinding(DefaultParameterSetName='Full')]
param(
    [Parameter(ParameterSetName='Local')][switch]$LocalOnly,
    [Parameter(ParameterSetName='Ports')][switch]$PortsOnly,
    [Parameter(ParameterSetName='Full')][switch]$NoPortForwards,
    [Parameter(ParameterSetName='Full')][switch]$NoReboot,
    [switch]$OpenBrowser
)
$ErrorActionPreference = 'Stop'
$root = $PSScriptRoot
$context = 'arn:aws:eks:us-east-1:901709728619:cluster/course-eks'
$ns = 'course-management'
Set-Location -LiteralPath $root
function Run-Script([string]$relative, [string[]]$extra = @()) {
    $file = Join-Path $root $relative
    if (-not (Test-Path -LiteralPath $file -PathType Leaf)) { throw "Missing script: $file" }
    & powershell.exe -NoProfile -ExecutionPolicy Bypass -File $file @extra
    if ($LASTEXITCODE -ne 0) { throw "Failed: $relative" }
}
function Wait-Http([string]$url, [string]$name, [int]$seconds = 360) {
    $deadline = (Get-Date).AddSeconds($seconds)
    do {
        try {
            $r = Invoke-WebRequest -Uri $url -UseBasicParsing -TimeoutSec 5
            if ($r.StatusCode -eq 200) { Write-Host "$name reachable" -ForegroundColor Green; return }
        } catch { }
        Start-Sleep -Seconds 5
    } while ((Get-Date) -lt $deadline)
    throw "$name did not respond at $url"
}
function Clear-AwsOverrides {
    foreach ($name in @('AWS_ACCESS_KEY_ID','AWS_SECRET_ACCESS_KEY','AWS_SESSION_TOKEN','AWS_SECURITY_TOKEN','AWS_DEFAULT_PROFILE','AWS_SHARED_CREDENTIALS_FILE','AWS_CONFIG_FILE','AWS_ROLE_ARN','AWS_WEB_IDENTITY_TOKEN_FILE','AWS_ROLE_SESSION_NAME')) {
        Remove-Item "Env:$name" -ErrorAction SilentlyContinue
    }
    $env:AWS_PROFILE = 'default'; $env:AWS_REGION = 'us-east-1'; $env:AWS_DEFAULT_REGION = 'us-east-1'; $env:AWS_PAGER = ''
}
function Get-DockerOS {
    # In Windows PowerShell, native stderr can become a PowerShell error record.
    $ErrorActionPreference = 'Continue'
    $value = & docker info --format '{{.OSType}}' 2>$null
    if ($LASTEXITCODE -eq 0) { return $value }
    return $null
}
function Start-LocalStack {
    Get-Command docker -ErrorAction Stop | Out-Null
    $os = Get-DockerOS
    if (-not $os) {
        $desktop = Join-Path $env:ProgramFiles 'Docker\Docker\Docker Desktop.exe'
        if (-not (Test-Path -LiteralPath $desktop)) { throw 'Open Docker Desktop manually, then rerun.' }
        Start-Process -FilePath $desktop
        $deadline = (Get-Date).AddMinutes(5)
        do {
            Start-Sleep -Seconds 5
            $os = Get-DockerOS
            if ($os) { break }
        } while ((Get-Date) -lt $deadline)
    }
    if ($os -ne 'linux') { throw 'Docker Linux engine is not ready.' }
    Run-Script 'devops\course\sonarqube\start-sonarqube.ps1'
    $deadline = (Get-Date).AddMinutes(6)
    $ready = $false
    do {
        try { $ready = (Invoke-RestMethod 'http://localhost:9000/api/system/status' -TimeoutSec 5).status -eq 'UP' } catch { $ready = $false }
        if ($ready) { break }; Start-Sleep -Seconds 5
    } while ((Get-Date) -lt $deadline)
    if (-not $ready) { throw 'SonarQube is not UP.' }
    Run-Script 'devops\course\jenkins\start-jenkins.ps1'
    Run-Script 'devops\course\nexus\start-nexus.ps1'
    Wait-Http 'http://localhost:8082/login' 'Jenkins'
    Wait-Http 'http://localhost:8083/service/rest/v1/status' 'Nexus'
    Run-Script 'devops\course\jenkins\check-jenkins.ps1'
    Run-Script 'devops\course\nexus\check-nexus.ps1'
    & docker ps
    if ($LASTEXITCODE -ne 0) { throw 'Docker inspection failed.' }
}
function Assert-Deployments {
    $raw = & kubectl --context $context get nodes -l 'eks.amazonaws.com/nodegroup=course-node-group' -o json
    if ($LASTEXITCODE -ne 0) { throw 'Kubernetes API unavailable.' }
    $nodes = @( (($raw -join "`n") | ConvertFrom-Json).items | Where-Object { -not $_.spec.unschedulable -and @($_.status.conditions | Where-Object { $_.type -eq 'Ready' -and $_.status -eq 'True' }).Count -eq 1 })
    if ($nodes.Count -ne 1) { throw 'Expected exactly one schedulable Ready course worker.' }
    Write-Host "Ready worker: $($nodes[0].metadata.name)" -ForegroundColor Green
    foreach ($name in @('course-mysql','course-app','course-frontend','course-prometheus','course-grafana')) {
        & kubectl --context $context -n $ns rollout status "deployment/$name" --timeout=120s
        if ($LASTEXITCODE -ne 0) { throw "Deployment not ready: $name" }
    }
    $phase = & kubectl --context $context -n $ns get pvc course-mysql-pvc -o 'jsonpath={.status.phase}'
    if ($LASTEXITCODE -ne 0 -or $phase -ne 'Bound') { throw 'MySQL PVC is not Bound.' }
}
function Start-Forwards {
    # Select actual Ready pods, not historical Completed pods. All ports are loopback only.
    $items = @(
        @{Name='Angular'; Deployment='course-frontend'; Local=4200; Remote=8080; Check='http://127.0.0.1:4200/student/courses'; Url='http://localhost:4200/'},
        @{Name='Swagger'; Deployment='course-app'; Local=8090; Remote=8089; Check='http://127.0.0.1:8090/student/courses'; Url='http://localhost:8090/student/swagger-ui/index.html'},
        @{Name='Prometheus'; Deployment='course-prometheus'; Local=9090; Remote=9090; Check='http://127.0.0.1:9090/-/ready'; Url='http://localhost:9090/targets'},
        @{Name='Grafana'; Deployment='course-grafana'; Local=3002; Remote=3000; Check='http://127.0.0.1:3002/api/health'; Url='http://localhost:3002/d/course-observability'}
    )
    # Refuse to take over an occupied port, even if a service responds there.
    foreach ($item in $items) {
        if (Get-NetTCPConnection -State Listen -LocalPort $item.Local -ErrorAction SilentlyContinue) { throw "Port $($item.Local) already in use. Close your old forward window or use -NoPortForwards on full restart." }
    }
    $plans = foreach ($item in $items) {
        $raw = & kubectl --context $context -n $ns get deployment $item.Deployment -o json
        if ($LASTEXITCODE -ne 0) { throw "Cannot read deployment $($item.Deployment)." }
        $dep = ($raw -join "`n") | ConvertFrom-Json
        $labels = @($dep.spec.selector.matchLabels.PSObject.Properties | ForEach-Object { "$($_.Name)=$($_.Value)" })
        if ($labels.Count -eq 0 -or @($dep.spec.selector.matchExpressions | Where-Object { $_ }).Count -gt 0) { throw 'Unexpected deployment selector.' }
        $selector = $labels -join ','
        $raw = & kubectl --context $context -n $ns get pods -l $selector -o json
        if ($LASTEXITCODE -ne 0) { throw "Cannot list pods for $($item.Name)." }
        $pod = @( (($raw -join "`n") | ConvertFrom-Json).items | Where-Object { $_.status.phase -eq 'Running' -and -not $_.metadata.deletionTimestamp -and @($_.status.conditions | Where-Object { $_.type -eq 'Ready' -and $_.status -eq 'True' }).Count -eq 1 })
        if ($pod.Count -ne 1) { throw "Expected exactly one Ready pod for $($item.Name)." }
        @{Item=$item; Pod=$pod[0].metadata.name}
    }
    foreach ($plan in $plans) {
        $item = $plan.Item
        $command = "& kubectl --context '$context' -n '$ns' port-forward --address 127.0.0.1 'pod/$($plan.Pod)' '$($item.Local):$($item.Remote)'"
        $encoded = [Convert]::ToBase64String([Text.Encoding]::Unicode.GetBytes($command))
        Start-Process powershell.exe -ArgumentList @('-NoProfile','-NoExit','-EncodedCommand',$encoded) -WorkingDirectory $root
    }
    foreach ($item in $items) { Wait-Http $item.Check $item.Name 45; Write-Host $item.Url }
    if ($OpenBrowser) { foreach ($item in $items) { Start-Process $item.Url } }
}
try {
    if (-not $PortsOnly) {
        Write-Host 'Finish active/queued course jobs and stop any webhook receiver before proceeding.' -ForegroundColor Yellow
        Read-Host 'Press Enter after confirming no course job or recovery is active' | Out-Null
        Start-LocalStack
        if ($OpenBrowser) { foreach ($url in @('http://localhost:8082/','http://localhost:9000/dashboard?id=student-management-course','http://localhost:8083/')) { Start-Process $url } }
        if ($LocalOnly) { Write-Host 'LOCAL STACK READY' -ForegroundColor Green; exit 0 }
        Clear-AwsOverrides
        $flags = @('-ApplyGrafanaManifest')
        if ($NoReboot) { $flags += '-NoReboot' }
        Run-Script 'devops\course\cloud\start-course-session.ps1' $flags
    } else { Clear-AwsOverrides }
    Assert-Deployments
    if (-not $NoPortForwards) { Start-Forwards }
    Write-Host 'RESTART COMPLETE: selected services passed readiness checks.' -ForegroundColor Green
    Write-Host 'Check Course records, then take a database backup before any global build. No Jenkins job was started.'
    exit 0
} catch {
    Write-Host "RESTART STOPPED: $($_.Exception.Message)" -ForegroundColor Red
    Write-Warning 'Do not launch the global pipeline until the failed check is resolved. Close any partial port-forward windows before retrying.'
    exit 1
}
