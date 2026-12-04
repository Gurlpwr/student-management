$ErrorActionPreference = 'Stop'
$repo = (Resolve-Path (Join-Path $PSScriptRoot '../..')).Path
$report = Join-Path $repo 'target/site/jacoco/jacoco.xml'
if (-not (Test-Path $report)) { throw 'Run .\mvnw.cmd clean verify first.' }
[xml]$xml = Get-Content $report -Raw
$names = @('Course','CourseRepository','ICourseService','CourseService','CourseController','CourseRequest','CourseResponse','CourseMapper','CourseNotFoundException','DuplicateCourseException','CourseHasEnrollmentsException','CourseExceptionHandler')
$classes = @($xml.report.package.class | Where-Object { $_.name -like 'tn/esprit/studentmanagement/*' -and $names -contains ($_.name -split '/')[-1] })
if (-not $classes.Count) { throw 'No Course Management classes found in JaCoCo report.' }
function Get-Coverage($counters, $kind) {
    $covered = 0; $missed = 0
    foreach ($c in $counters) { if ($c.type -eq $kind) { $covered += [int]$c.covered; $missed += [int]$c.missed } }
    $total = $covered + $missed
    $pct = if ($total) { '{0:N2}%' -f (100.0 * $covered / $total) } else { 'N/A' }
    [PSCustomObject]@{ Metric=$kind; Covered=$covered; Total=$total; Coverage=$pct }
}
Write-Host 'Course Management coverage (selected classes)'
Get-Coverage @($classes | ForEach-Object { $_.counter }) 'LINE'
Get-Coverage @($classes | ForEach-Object { $_.counter }) 'BRANCH'
Write-Host 'Whole application coverage'
Get-Coverage @($xml.report.counter) 'LINE'
Get-Coverage @($xml.report.counter) 'BRANCH'
