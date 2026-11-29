param([switch]$WaitForGate)
$ErrorActionPreference = 'Stop'
$repo = (Resolve-Path (Join-Path $PSScriptRoot '../../..')).Path
Push-Location $repo
$temporaryToken = $false
try {
    if (-not (Test-Path 'target/site/jacoco/jacoco.xml')) { throw 'Run .\mvnw.cmd clean verify before scanning.' }
    if (-not (Test-Path 'target/classes')) { throw 'Compiled classes missing.' }
    if (-not $env:SONAR_TOKEN) {
        $secure = Read-Host 'SonarQube project analysis token' -AsSecureString
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { $env:SONAR_TOKEN = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
        $temporaryToken = $true
    }
    $scope = '**/entities/Course.java,**/repositories/CourseRepository.java,**/services/ICourseService.java,**/services/CourseService.java,**/controllers/CourseController.java,**/dto/CourseRequest.java,**/dto/CourseResponse.java,**/mappers/CourseMapper.java,**/exceptions/*Course*.java'
    $testScope = '**/Course*Test.java,**/MySqlTestConfiguration.java,**/StudentManagementApplicationTests.java'
    $wait = $WaitForGate.IsPresent.ToString().ToLowerInvariant()
    $arguments = @('org.sonarsource.scanner.maven:sonar-maven-plugin:5.2.0.4988:sonar', '-Dsonar.host.url=http://localhost:9000', '-Dsonar.projectKey=student-management-course', '-Dsonar.projectName=Student Management - Course', "-Dsonar.inclusions=$scope", "-Dsonar.test.inclusions=$testScope", '-Dsonar.coverage.jacoco.xmlReportPaths=target/site/jacoco/jacoco.xml', '-Dsonar.junit.reportPaths=target/surefire-reports', '-Dsonar.java.source=17', "-Dsonar.qualitygate.wait=$wait")
    if ($env:JAVA_HOME) { $arguments += "-Dsonar.java.jdkHome=$env:JAVA_HOME" }
    & .\mvnw.cmd @arguments
    if ($LASTEXITCODE -ne 0) { throw 'Sonar scan or Quality Gate failed; inspect the output.' }
} finally {
    if ($temporaryToken) { Remove-Item Env:SONAR_TOKEN -ErrorAction SilentlyContinue }
    Pop-Location
}
