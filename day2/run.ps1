param(
    [ValidateSet('basics', 'mysql')]
    [string]$Profile = 'basics',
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
$mavenPath = Join-Path $workspaceDirectory '.tools/apache-maven-3.9.16/bin/mvn.cmd'
$repositoryPath = Join-Path $workspaceDirectory '.tools/m2'
$taskJavaHome = Join-Path $env:ProgramFiles 'Java/jdk-21'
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

if (!(Test-Path -LiteralPath $mavenPath)) {
    throw 'Project-local Maven is missing. Use Maven 3.6.3 or newer to build day2/pom.xml.'
}
if (!(Test-Path -LiteralPath $javaPath)) {
    throw 'JDK 21 was not found at Program Files/Java/jdk-21. Update taskJavaHome in this script to your JDK 21 directory.'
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
