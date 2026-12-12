param(
    [string]$MainClass = 'campushelp.Main'
)

$ErrorActionPreference = 'Stop'

[Console]::OutputEncoding = New-Object System.Text.UTF8Encoding
$OutputEncoding = [Console]::OutputEncoding

$sourceDirectory = Join-Path $PSScriptRoot 'src/campushelp'
$outputDirectory = Join-Path $PSScriptRoot 'out'
$sourceFiles = @(Get-ChildItem -LiteralPath $sourceDirectory -Filter '*.java' | Select-Object -ExpandProperty FullName)

New-Item -ItemType Directory -Path $outputDirectory -Force | Out-Null
& javac -encoding UTF-8 -d $outputDirectory @sourceFiles
if ($LASTEXITCODE -ne 0) {
    throw 'Compilation failed. Check the compiler output above.'
}

& java '-Dfile.encoding=UTF-8' '-Dstdout.encoding=UTF-8' '-Dstderr.encoding=UTF-8' -cp $outputDirectory $MainClass
if ($LASTEXITCODE -ne 0) {
    throw 'Program failed. Check the exception above.'
}
