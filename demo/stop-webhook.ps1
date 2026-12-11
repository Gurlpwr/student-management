<#
.SYNOPSIS
    Remove the temporary GitHub webhook created by start-webhook.ps1 and stop cloudflared.
#>
$ErrorActionPreference = "SilentlyContinue"

$stateFile = Join-Path $env:TEMP "student-demo-webhook.json"
if (-not (Test-Path $stateFile)) { Write-Host "Rien a nettoyer (pas d'etat webhook temporaire)."; return }
$state = Get-Content $stateFile -Raw | ConvertFrom-Json

$credsOut = ("protocol=https`nhost=github.com`n`n" | git credential fill) 2>$null
$passwordLine = ($credsOut | Where-Object { $_ -match '^password=' } | Select-Object -First 1)
$token = if ($passwordLine) { ($passwordLine -replace '^password=','').Trim() } else { "" }

if ($token -and $state.hookId -and $state.repo) {
    $headers = @{ Authorization = "token $token"; "User-Agent" = "student-demo-webhook"; Accept = "application/vnd.github+json" }
    Invoke-RestMethod -Uri "https://api.github.com/repos/$($state.repo)/hooks/$($state.hookId)" `
        -Headers $headers -Method Delete | Out-Null
    Write-Host "Webhook temporaire supprime (id $($state.hookId))."
} else {
    Write-Host "Pas de token ou pas d'id webhook - suppression distante ignoree."
}

if ($state.processId) {
    Stop-Process -Id ([int]$state.processId) -ErrorAction SilentlyContinue
    Write-Host "cloudflared arrete (PID $($state.processId))."
}

Remove-Item $stateFile -Force -ErrorAction SilentlyContinue
Write-Host "Cleanup OK."
