<#
.SYNOPSIS
    Rearm a real temporary GitHub webhook -> Jenkins for the "git push triggers pipeline" demo.

.DESCRIPTION
    1. Starts `cloudflared tunnel --url http://localhost:8080`.
    2. Reads a GitHub token from Git Credential Manager (never printed).
    3. Creates a temporary webhook on this repository, events=push, url=<tunnel>/github-webhook/.
    4. Saves state (tunnel url, hook id, pid) to %TEMP%\student-demo-webhook.json.

    Run `.\demo\stop-webhook.ps1` afterwards to remove the webhook and stop the tunnel.
#>
param(
    [string]$JenkinsUrl = "http://localhost:8080",
    [string]$CloudflaredPath = ""
)

$ErrorActionPreference = "Stop"

# --- repo root ---------------------------------------------------------------
$repoRoot = (git rev-parse --show-toplevel).Trim()
if (-not $repoRoot) { throw "Lancer depuis le repo git student-management." }

# --- cloudflared -------------------------------------------------------------
if ([string]::IsNullOrWhiteSpace($CloudflaredPath)) {
    $localBuild = "C:\Users\MSI\AppData\Local\Temp\opencode\cloudflared.exe"
    if (Test-Path $localBuild) {
        $CloudflaredPath = $localBuild
    } elseif (Get-Command cloudflared -ErrorAction SilentlyContinue) {
        $CloudflaredPath = (Get-Command cloudflared).Source
    } else {
        throw "cloudflared introuvable. Telecharge-le : https://github.com/cloudflare/cloudflared/releases/latest/download/cloudflared-windows-amd64.exe"
    }
}

# --- Jenkins reachable -------------------------------------------------------
try {
    Invoke-WebRequest "$JenkinsUrl/login" -UseBasicParsing -TimeoutSec 10 | Out-Null
} catch {
    throw "Jenkins injoignable sur $JenkinsUrl. Lancer : docker compose up -d"
}

# --- GitHub repo + token ------------------------------------------------------
$originUrl = (git remote get-url origin).Trim()
$m = [regex]::Match($originUrl, 'github\.com[:/]([^/]+)/([^/\.]+)(\.git)?$')
if (-not $m.Success) { throw "Remote origin GitHub introuvable: $originUrl" }
$owner    = $m.Groups[1].Value
$repoName = $m.Groups[2].Value

$credsOut = ("protocol=https`nhost=github.com`n`n" | git credential fill) 2>$null
$passwordLine = ($credsOut | Where-Object { $_ -match '^password=' } | Select-Object -First 1)
$token = if ($passwordLine) { ($passwordLine -replace '^password=','').Trim() } else { "" }
if (-not $token) { throw "Aucun token GitHub dans Git Credential Manager." }

# --- start tunnel ------------------------------------------------------------
$tmp      = $env:TEMP
$outLog   = Join-Path $tmp "student-cloudflared.out.log"
$errLog   = Join-Path $tmp "student-cloudflared.err.log"
$stateFile= Join-Path $tmp "student-demo-webhook.json"

if (Test-Path $outLog) { Remove-Item $outLog -Force -ErrorAction SilentlyContinue }
if (Test-Path $errLog) { Remove-Item $errLog -Force -ErrorAction SilentlyContinue }

$proc = Start-Process -FilePath $CloudflaredPath `
    -ArgumentList @("tunnel", "--url", "http://localhost:8080", "--no-autoupdate") `
    -PassThru -WindowStyle Hidden `
    -RedirectStandardOutput $outLog `
    -RedirectStandardError $errLog

# --- wait for public URL ------------------------------------------------------
$tunnelUrl = $null
$deadline = (Get-Date).AddSeconds(60)
while ((Get-Date) -lt $deadline) {
    foreach ($f in @($outLog, $errLog)) {
        if (Test-Path $f) {
            $content = Get-Content $f -Raw -ErrorAction SilentlyContinue
            if ($content) {
                $tm = [regex]::Match($content, 'https://[a-zA-Z0-9-]+\.trycloudflare\.com')
                if ($tm.Success) { $tunnelUrl = $tm.Value; break }
            }
        }
    }
    if ($tunnelUrl) { break }
    Start-Sleep -Seconds 2
}
if (-not $tunnelUrl) { throw "URL du tunnel Cloudflare non obtenue en 60 s (voir $errLog)." }

# --- create GitHub webhook ----------------------------------------------------
$payloadUrl = "$tunnelUrl/github-webhook/"
$headers = @{
    Authorization = "token $token"
    "User-Agent"  = "student-demo-webhook"
    Accept        = "application/vnd.github+json"
}
$body = @{
    name   = "web"
    active = $true
    events = @("push")
    config = @{ url = $payloadUrl; content_type = "json"; insecure_ssl = "0" }
} | ConvertTo-Json -Depth 6

$hook = Invoke-RestMethod -Uri "https://api.github.com/repos/$owner/$repoName/hooks" `
    -Headers $headers -Method Post -Body $body -ContentType "application/json"

$state = [ordered]@{
    tunnelUrl  = $tunnelUrl
    payloadUrl = $payloadUrl
    hookId     = $hook.id
    processId  = $proc.Id
    repo       = "$owner/$repoName"
    createdAt  = (Get-Date).ToString("s")
}
$state | ConvertTo-Json | Set-Content $stateFile -Encoding UTF8

Write-Host ""
Write-Host "=== Webhook armé ===" -ForegroundColor Green
Write-Host "Tunnel public   : $tunnelUrl"
Write-Host "Payload URL     : $payloadUrl"
Write-Host "Hook id         : $($hook.id)"
Write-Host "Repo            : $owner/$repoName"
Write-Host "State file      : $stateFile"
Write-Host ""
Write-Host "Teste maintenant : modifier README.md -> git add . -> git commit -m 'demo pipeline' -> git push"
Write-Host "Watcher Jenkins : $JenkinsUrl/job/student-management"
Write-Host "A la fin : .\demo\stop-webhook.ps1"
