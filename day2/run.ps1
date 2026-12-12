param(
    [ValidateSet('mysql')]
    [string]$Profile = 'mysql',
    [int]$Port = 8080,
    [switch]$PackageOnly,
    [switch]$CheckInsert,
    [ValidateSet('none', 'create', 'read')]
    [string]$Persistence = 'none',
    [long]$TicketId = 0,
    [switch]$SeedUsers,
    [switch]$CheckUsers,
    [switch]$CheckLogs,
    [switch]$CheckPaging,
    [switch]$CheckTimeline
)

$ErrorActionPreference = 'Stop'
[Console]::OutputEncoding = New-Object System.Text.UTF8Encoding
$OutputEncoding = [Console]::OutputEncoding

$workspaceDirectory = Split-Path -Parent $PSScriptRoot
$repositoryPath = Join-Path $workspaceDirectory '.tools/m2'

# Maven 解析顺序：工作区内置副本 -> PATH 中的 mvn。内置副本不入库，别人 clone 后走 PATH。
$localMaven = Join-Path $workspaceDirectory '.tools/apache-maven-3.9.16/bin/mvn.cmd'
$mavenPath = $localMaven
if (!(Test-Path -LiteralPath $mavenPath)) {
    $systemMaven = Get-Command 'mvn.cmd' -ErrorAction SilentlyContinue
    if ($null -eq $systemMaven) {
        $systemMaven = Get-Command 'mvn' -ErrorAction SilentlyContinue
    }
    if ($null -eq $systemMaven) {
        throw 'Maven not found. Install Maven 3.9+ and put mvn on PATH, or place a copy under .tools/apache-maven-3.9.16.'
    }
    $mavenPath = $systemMaven.Source
}

# JDK 解析顺序：标准安装目录 -> JAVA_HOME -> PATH 中的 java。
# 不再写死单一安装路径，换机器不必改脚本。
$candidateJavaHomes = @()
$standardJdk = Join-Path $env:ProgramFiles 'Java/jdk-21'
if (Test-Path -LiteralPath (Join-Path $standardJdk 'bin/java.exe')) {
    $candidateJavaHomes += $standardJdk
}
if ($env:JAVA_HOME -and (Test-Path -LiteralPath (Join-Path $env:JAVA_HOME 'bin/java.exe'))) {
    $candidateJavaHomes += $env:JAVA_HOME
}
if ($candidateJavaHomes.Count -eq 0) {
    throw 'JDK 21 not found. Set JAVA_HOME to a JDK 21 installation before running this script.'
}
$taskJavaHome = $candidateJavaHomes[0]
$javaPath = Join-Path $taskJavaHome 'bin/java.exe'

if ($SeedUsers -and ($Profile -ne 'mysql' -or $Persistence -ne 'none')) {
    throw 'Use -Profile mysql -SeedUsers, separately from the persistence demo.'
}

if ($Persistence -ne 'none' -and $Profile -ne 'mysql') {
    throw 'Use -Profile mysql with -Persistence create or read.'
}
if ($Persistence -eq 'read' -and $TicketId -le 0) {
    throw 'Use -TicketId with the positive ID printed by the create command.'
}

if (($Profile -eq 'mysql' -and !$PackageOnly) -or $CheckInsert -or $CheckUsers -or $CheckLogs -or $CheckPaging -or $CheckTimeline) {
    $localConfiguration = Join-Path $PSScriptRoot 'database-local.properties'
    if (!(Test-Path -LiteralPath $localConfiguration)) {
        throw 'Copy database-local.properties.example to database-local.properties and configure credentials locally first.'
    }
}

$previousJavaHome = $env:JAVA_HOME
Push-Location $PSScriptRoot
try {
    $env:JAVA_HOME = $taskJavaHome
    $buildArguments = @('-B', '-ntp', "-Dmaven.repo.local=$repositoryPath")
    $databaseTests = @()
    if ($CheckInsert) { $databaseTests += 'TicketMapperInsertTest' }
    if ($CheckUsers) { $databaseTests += 'UserMapperTest' }
    if ($CheckLogs) { $databaseTests += @('TicketLogMapperTest', 'TicketAcceptanceTransactionTest') }
    if ($CheckPaging) { $databaseTests += @('TicketPaginationTest', 'TicketServiceTest', 'TicketPaginationControllerTest') }
    if ($CheckTimeline) { $databaseTests += @('TicketTimelineTest', 'TicketTimelineServiceTest', 'TicketTimelineControllerTest') }
    if ($databaseTests.Count -gt 0) {
        $testNames = $databaseTests -join ','
        $buildArguments += @('-Dlearning.mysql.checks=true', "-Dtest=$testNames")
    }
    $buildArguments += 'package'
    & $mavenPath @buildArguments
    if ($LASTEXITCODE -ne 0) {
        throw 'Maven build failed. Check the output above.'
    }

    if (!$PackageOnly) {
        $jarPath = Join-Path $PSScriptRoot 'target/campus-help-0.0.1-SNAPSHOT.jar'
        $applicationArguments = @("--spring.profiles.active=$Profile", "--server.port=$Port")
        if ($Persistence -ne 'none' -or $SeedUsers) {
            $applicationArguments += '--spring.main.web-application-type=none'
        }
        if ($Persistence -ne 'none') {
            $applicationArguments += @("--learning.persistence.action=$Persistence", "--learning.persistence.id=$TicketId")
        }
        if ($SeedUsers) {
            $applicationArguments += '--learning.seed-users=true'
        }
        & $javaPath '-Dfile.encoding=UTF-8' '-Dstdout.encoding=UTF-8' '-Dstderr.encoding=UTF-8' '-jar' $jarPath @applicationArguments
        if ($LASTEXITCODE -ne 0) {
            throw 'Application failed. Check the output above.'
        }
    }
} finally {
    $env:JAVA_HOME = $previousJavaHome
    Pop-Location
}
