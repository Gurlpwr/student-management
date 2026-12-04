# Windows PowerShell 5.1+ / PowerShell 7 on Windows.
# Copy the entire AWS Academy AWS CLI credentials block before running.
[CmdletBinding()]
param(
    [string]$JenkinsUser = 'admin',
    [switch]$ResetJenkinsToken,
    [switch]$JenkinsOnly
)
$ErrorActionPreference = 'Stop'
$base = 'http://localhost:8082'
$region = 'us-east-1'
$cluster = 'course-eks'
$expectedAccount = '901709728619'
$cacheDir = Join-Path $env:LOCALAPPDATA 'CourseDevOps'
$cacheFile = Join-Path $cacheDir ('jenkins-api-' + ($JenkinsUser -replace '[^a-zA-Z0-9_.-]', '_') + '.dpapi')
$utf8 = New-Object System.Text.UTF8Encoding($false)
$mapping = [ordered]@{
    'aws_access_key_id' = 'course-aws-access-key'
    'aws_secret_access_key' = 'course-aws-secret-key'
    'aws_session_token' = 'course-aws-session-token'
}
$values = @{}
$updated = @()
$headers = $null
try {
    # Read once, before prompting for a Jenkins token (which may replace clipboard contents).
    $block = Get-Clipboard -Raw
    if ([string]::IsNullOrWhiteSpace($block)) { throw 'Clipboard is empty. Copy the AWS CLI block from Learner Lab first.' }
    foreach ($key in $mapping.Keys) {
        $matchesFound = [regex]::Matches($block, ('(?im)^[ \t]*' + [regex]::Escape($key) + '[ \t]*=[ \t]*([^\r\n]+)\r?$'))
        if ($matchesFound.Count -ne 1) { throw "Clipboard must contain exactly one $key entry." }
        $value = $matchesFound[0].Groups[1].Value.Trim()
        if ($value -match '\s' -or [string]::IsNullOrWhiteSpace($value) -or $value -match '[<>]') { throw "Invalid $key format. Copy the complete unmodified block." }
        $values[$key] = $value
    }
    # Remove the AWS block from the current clipboard (clipboard history, if enabled, is separate).
    Set-Clipboard -Value ' '
    $block = $null
    Write-Host 'AWS credential block parsed. Checking AWS access...' -ForegroundColor Cyan
    $envNames = @('AWS_ACCESS_KEY_ID','AWS_SECRET_ACCESS_KEY','AWS_SESSION_TOKEN')
    $oldEnv = @{}
    foreach ($n in $envNames) { $oldEnv[$n] = [Environment]::GetEnvironmentVariable($n,'Process') }
    try {
        $env:AWS_ACCESS_KEY_ID = $values['aws_access_key_id']
        $env:AWS_SECRET_ACCESS_KEY = $values['aws_secret_access_key']
        $env:AWS_SESSION_TOKEN = $values['aws_session_token']
        $identity = aws sts get-caller-identity --region $region --output json --no-cli-pager
        if ($LASTEXITCODE -ne 0) { throw 'AWS STS validation failed. Start Learner Lab and copy fresh credentials.' }
        $account = ($identity -join "`n" | ConvertFrom-Json).Account
        if ($account -ne $expectedAccount) { throw 'AWS account does not match the existing course lab account. No credentials changed.' }
        $clustersJson = aws eks list-clusters --region $region --output json --no-cli-pager
        if ($LASTEXITCODE -ne 0) { throw 'EKS access failed. Check lab status and permissions.' }
        $clusters = ($clustersJson -join "`n" | ConvertFrom-Json).clusters
        if ($clusters -contains $cluster) {
            $status = aws eks describe-cluster --name $cluster --region $region --query 'cluster.status' --output text --no-cli-pager
            if ($LASTEXITCODE -ne 0) { throw 'EKS DescribeCluster failed. No credentials have been updated.' }
            Write-Host "AWS verified: $cluster status $status" -ForegroundColor Green
        } else {
            Write-Warning 'AWS account verified, but course-eks is not listed. A deployment requires an existing cluster; provisioning can still be planned.'
        }
    } finally {
        foreach ($n in $envNames) { [Environment]::SetEnvironmentVariable($n,$oldEnv[$n],'Process') }
    }
    # The API token is encrypted by Windows DPAPI for this user on this computer.
    $newToken = $ResetJenkinsToken -or -not (Test-Path -LiteralPath $cacheFile)
    if ($newToken) {
        Write-Host 'Enter your Jenkins API token (not your AWS session token or Jenkins password).'
        $secure = Read-Host 'Jenkins API token' -AsSecureString
    } else {
        $secure = (Get-Content -LiteralPath $cacheFile -Raw).Trim() | ConvertTo-SecureString
    }
    $token = (New-Object System.Net.NetworkCredential('', $secure)).Password
    if ([string]::IsNullOrWhiteSpace($token)) { throw 'Jenkins API token is empty.' }
    $auth = [Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes("${JenkinsUser}:$token"))
    $headers = @{ Authorization = "Basic $auth" }
    $token = $null; $auth = $null
    $store = "$base/credentials/store/system/domain/_/credential"
    $docs = @{}
    # Preflight all three existing IDs and types before writing anything.
    foreach ($key in $mapping.Keys) {
        $id = $mapping[$key]
        $url = "$store/$id/config.xml"
        try {
            $r = Invoke-WebRequest -Uri $url -Headers $headers -Method Get -UseBasicParsing -MaximumRedirection 0 -TimeoutSec 20
            [xml]$doc = $r.Content
        } catch { throw "Jenkins could not read $id. Check Jenkins, API token and permissions. Use -ResetJenkinsToken if needed." }
        $root = $doc.DocumentElement
        if ($root.Name -ne 'org.jenkinsci.plugins.plaincredentials.impl.StringCredentialsImpl' -or
            $root.SelectSingleNode('id').InnerText -ne $id -or -not $root.SelectSingleNode('secret')) {
            throw "Unexpected credential type or ID for $id; no credentials changed."
        }
        $docs[$key] = $doc
    }
    if ($newToken) {
        New-Item -ItemType Directory -Path $cacheDir -Force | Out-Null
        $secure | ConvertFrom-SecureString | Set-Content -LiteralPath $cacheFile -Encoding ASCII
    }
    foreach ($key in $mapping.Keys) {
        $id = $mapping[$key]
        $doc = $docs[$key]
        $doc.DocumentElement.SelectSingleNode('secret').InnerText = $values[$key]
        try {
            $r = Invoke-WebRequest -Uri "$store/$id/config.xml" -Headers $headers -Method Post -ContentType 'application/xml; charset=utf-8' -Body ($utf8.GetBytes($doc.OuterXml)) -UseBasicParsing -MaximumRedirection 0 -TimeoutSec 20
            if ($r.StatusCode -ne 200) { throw 'Unexpected HTTP response.' }
        } catch { throw "Jenkins update failed or could not be confirmed for $id. Do not run builds; rerun the refresh with the complete credential block." }
        $updated += $id
        Write-Host "Updated: $id" -ForegroundColor Green
    }
    if (-not $JenkinsOnly) {
        $awsDir = Join-Path $env:USERPROFILE '.aws'
        $file = Join-Path $awsDir 'credentials'
        New-Item -ItemType Directory -Path $awsDir -Force | Out-Null
        $old = if (Test-Path -LiteralPath $file) { [IO.File]::ReadAllText($file) } else { '' }
        $lines = @('[default]')
        foreach ($key in $mapping.Keys) { $lines += "$key=$($values[$key])" }
        $section = ($lines -join "`n") + "`n`n"
        $pattern = '(?ms)^[ \t]*\[default\][ \t]*(?:\r?\n|$).*?(?=^[ \t]*\[|\z)'
        $regex = New-Object System.Text.RegularExpressions.Regex($pattern)
        if ($regex.Matches($old).Count -gt 1) { throw 'Multiple [default] sections in local credentials file. Jenkins updated; fix the local file separately.' }
        if ($regex.IsMatch($old)) {
            # MatchEvaluator avoids interpreting dollar signs in secret values as replacements.
            $new = $regex.Replace($old, [System.Text.RegularExpressions.MatchEvaluator]{ param($m) $section }, 1)
        } else {
            $new = $old.TrimEnd() + "`n`n" + $section
        }
        [IO.File]::WriteAllText($file, $new, $utf8)
        Write-Host 'Updated local AWS default profile; other profiles preserved.' -ForegroundColor Green
        if ($oldEnv.Values | Where-Object { $_ }) { Write-Warning 'AWS environment overrides were detected. Clear stale AWS_ACCESS_KEY_ID, AWS_SECRET_ACCESS_KEY and AWS_SESSION_TOKEN in your calling terminal before using the local profile.' }
        if ($env:AWS_SHARED_CREDENTIALS_FILE) { Write-Warning 'AWS_SHARED_CREDENTIALS_FILE is set; AWS CLI may use a different credentials file.' }
    }
    Write-Host 'SUCCESS: all three Jenkins AWS credentials refreshed.' -ForegroundColor Green
    Write-Host 'You can now start a new cloud, deploy, frontend or monitoring build.'
} catch {
    Write-Host ('Refresh stopped: ' + $_.Exception.Message) -ForegroundColor Red
    if ($updated.Count -gt 0) { Write-Warning ("Confirmed Jenkins updates: " + ($updated -join ', ') + '. Rerun the full refresh if all three were not completed.') }
    exit 1
} finally {
    $values.Clear()
    $headers = $null; $docs = $null; $secure = $null; $new = $null; $old = $null; $section = $null; $lines = $null
}
