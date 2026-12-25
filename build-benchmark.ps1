<#
.SYNOPSIS
    Runs a profiled Gradle build (:manager:assembleDebug --profile) and prints a task-timing summary.
.PARAMETER Abi
    Optional ABI filter (e.g. -Abi arm64-v8a).
.PARAMETER GradleArgs
    Additional arguments forwarded to gradlew.bat.
#>
[CmdletBinding(PositionalBinding = $false)]
param(
    [string]$Abi = "",
    [Parameter(ValueFromRemainingArguments = $true)]
    [string[]]$GradleArgs
)

$ErrorActionPreference = "Stop"
$RepoRoot = $PSScriptRoot
Set-Location $RepoRoot

$LogDir = Join-Path $RepoRoot "out\logs"
New-Item -ItemType Directory -Force -Path $LogDir | Out-Null
$Timestamp = Get-Date -Format "yyyyMMdd-HHmmss"
$LogFile = Join-Path $LogDir "build-benchmark-$Timestamp.log"

$ArgsList = @(":manager:assembleDebug", "--profile", "--console=plain")
if ($Abi -ne "") {
    $ArgsList += "-PabiFilter=$Abi"
}
if ($GradleArgs) {
    $ArgsList += $GradleArgs
}

Write-Host "=== OmniShizuku Build Benchmark ===" -ForegroundColor Cyan
Write-Host "Command : .\gradlew.bat $($ArgsList -join ' ')"
Write-Host "Log file: $LogFile"

$Stopwatch = [System.Diagnostics.Stopwatch]::StartNew()
$ErrorActionPreference = "Continue"
& .\gradlew.bat @ArgsList 2>&1 | ForEach-Object { "$_" } | Tee-Object -FilePath $LogFile
$ExitCode = $LASTEXITCODE
$ErrorActionPreference = "Stop"
$Stopwatch.Stop()

Write-Host ""
Write-Host ("Wall-clock Duration: {0:N1}s ({1:mm\:ss})" -f $Stopwatch.Elapsed.TotalSeconds, $Stopwatch.Elapsed) -ForegroundColor Yellow

$ProfileDir = Join-Path $RepoRoot "build\reports\profile"
if (Test-Path $ProfileDir) {
    $LatestProfile = Get-ChildItem -Path $ProfileDir -Filter "profile-*.html" | Sort-Object LastWriteTime -Descending | Select-Object -First 1
    if ($LatestProfile) {
        Write-Host "Profile Report: $($LatestProfile.FullName)" -ForegroundColor Cyan
        $Html = Get-Content $LatestProfile.FullName -Raw
        $SummaryMatches = [regex]::Matches($Html, '<tr>\s*<td[^>]*>([^<]+)</td>\s*<td class="numeric">([^<]+)</td>')
        Write-Host "Top Timing Breakdown:" -ForegroundColor Green
        $SummaryMatches | Select-Object -First 10 | ForEach-Object {
            Write-Host ("  {0,-32} {1}" -f $_.Groups[1].Value.Trim(), $_.Groups[2].Value.Trim())
        }
    }
}

exit $ExitCode
