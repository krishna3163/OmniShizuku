<#
.SYNOPSIS
    Builds or tests a specific Gradle module (e.g., -Module :common -Task assembleDebug).
.PARAMETER Module
    Gradle project path (e.g. :manager, :server, :database, :common). Defaults to :manager.
.PARAMETER Task
    Gradle task name (e.g. assembleDebug, testDebugUnitTest, compileDebugKotlin). Defaults to assembleDebug.
.PARAMETER GradleArgs
    Additional arguments forwarded to gradlew.bat.
#>
[CmdletBinding(PositionalBinding = $false)]
param(
    [string]$Module = ":manager",
    [string]$Task = "assembleDebug",
    [Parameter(ValueFromRemainingArguments = $true)]
    [string[]]$GradleArgs
)

$ErrorActionPreference = "Stop"
$RepoRoot = $PSScriptRoot
Set-Location $RepoRoot

$NormalizedModule = if ($Module.StartsWith(":")) { $Module } else { ":$Module" }
$TargetTask = "${NormalizedModule}:${Task}"

$LogDir = Join-Path $RepoRoot "out\logs"
New-Item -ItemType Directory -Force -Path $LogDir | Out-Null
$Timestamp = Get-Date -Format "yyyyMMdd-HHmmss"
$SafeName = ($TargetTask -replace '[:\\/\s]', '_').Trim('_')
$LogFile = Join-Path $LogDir "build-module-$SafeName-$Timestamp.log"

$ArgsList = @($TargetTask, "--console=plain")
if ($GradleArgs) {
    $ArgsList += $GradleArgs
}

Write-Host "=== OmniShizuku Module Build ($TargetTask) ===" -ForegroundColor Cyan
Write-Host "Command : .\gradlew.bat $($ArgsList -join ' ')"
Write-Host "Log file: $LogFile"

$Stopwatch = [System.Diagnostics.Stopwatch]::StartNew()
$ErrorActionPreference = "Continue"
& .\gradlew.bat @ArgsList 2>&1 | ForEach-Object { "$_" } | Tee-Object -FilePath $LogFile
$ExitCode = $LASTEXITCODE
$ErrorActionPreference = "Stop"
$Stopwatch.Stop()

Write-Host ""
Write-Host ("Duration: {0:N1}s ({1:mm\:ss})" -f $Stopwatch.Elapsed.TotalSeconds, $Stopwatch.Elapsed) -ForegroundColor Yellow

$ModuleDir = Join-Path $RepoRoot ($NormalizedModule.TrimStart(':') -replace ':', '\')
$ApkDir = Join-Path $ModuleDir "build\outputs\apk"
if ($ExitCode -eq 0 -and (Test-Path $ApkDir)) {
    $Apks = Get-ChildItem -Path $ApkDir -Recurse -Filter "*.apk" -ErrorAction SilentlyContinue
    if ($Apks.Count -gt 0) {
        Write-Host "Generated Module APKs:" -ForegroundColor Green
        $Apks | ForEach-Object { Write-Host ("  - {0} ({1:N2} MB)" -f $_.FullName, ($_.Length / 1MB)) }
    }
}

if ($ExitCode -ne 0) {
    Write-Host "Module build failed with exit code $ExitCode. See log: $LogFile" -ForegroundColor Red
}

exit $ExitCode
