<#
.SYNOPSIS
    Runs a clean build ONLY when genuinely needed (corrupted caches, ABI/signing changes, or release verification).
    Avoid using this for normal day-to-day builds.
.PARAMETER Variant
    Debug or Release. Defaults to Debug.
.PARAMETER GradleArgs
    Additional arguments forwarded to gradlew.bat.
#>
[CmdletBinding(PositionalBinding = $false)]
param(
    [ValidateSet("Debug", "Release")]
    [string]$Variant = "Debug",
    [Parameter(ValueFromRemainingArguments = $true)]
    [string[]]$GradleArgs
)

$ErrorActionPreference = "Stop"
$RepoRoot = $PSScriptRoot
Set-Location $RepoRoot

$LogDir = Join-Path $RepoRoot "out\logs"
New-Item -ItemType Directory -Force -Path $LogDir | Out-Null
$Timestamp = Get-Date -Format "yyyyMMdd-HHmmss"
$LogFile = Join-Path $LogDir "build-clean-$($Variant.ToLower())-$Timestamp.log"

$AssembleTask = ":manager:assemble$Variant"
$ArgsList = @("clean", $AssembleTask, "--console=plain")
if ($GradleArgs) {
    $ArgsList += $GradleArgs
}

Write-Host "=== OmniShizuku Clean Build ($Variant) ===" -ForegroundColor Yellow
Write-Host "Note: Clean builds discard local task outputs and are much slower than incremental builds."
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

if ($ExitCode -eq 0) {
    $OutApk = Join-Path $RepoRoot "out\apk"
    if (Test-Path $OutApk) {
        Get-ChildItem -Path $OutApk -Filter "*$($Variant.ToLower())*.apk" -ErrorAction SilentlyContinue |
            Sort-Object LastWriteTime -Descending | ForEach-Object {
                Write-Host ("  - {0} ({1:N2} MB)" -f $_.FullName, ($_.Length / 1MB)) -ForegroundColor Green
            }
    }
} else {
    Write-Host "Clean build failed with exit code $ExitCode. See log: $LogFile" -ForegroundColor Red
}

exit $ExitCode
