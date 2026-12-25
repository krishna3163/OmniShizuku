<#
.SYNOPSIS
    Builds the OmniShizuku release APK using the Gradle wrapper without cleaning cached outputs.
.PARAMETER GradleArgs
    Additional arguments forwarded to gradlew.bat.
#>
param(
    [Parameter(ValueFromRemainingArguments = $true)]
    [string[]]$GradleArgs
)

$ErrorActionPreference = "Stop"
$RepoRoot = $PSScriptRoot
Set-Location $RepoRoot

$LogDir = Join-Path $RepoRoot "out\logs"
New-Item -ItemType Directory -Force -Path $LogDir | Out-Null
$Timestamp = Get-Date -Format "yyyyMMdd-HHmmss"
$LogFile = Join-Path $LogDir "build-release-$Timestamp.log"

$ArgsList = @(":manager:assembleRelease", "--console=plain", "--no-daemon", "--max-workers=1")
if ($GradleArgs) {
    $ArgsList += $GradleArgs
}
$HasGradleJvmArgs = $ArgsList | Where-Object { $_ -like "-Dorg.gradle.jvmargs=*" }
if (-not $HasGradleJvmArgs) {
    $ArgsList += "-Dorg.gradle.jvmargs=-Xmx2560m -XX:MaxMetaspaceSize=512m -XX:+UseG1GC -XX:SoftRefLRUPolicyMSPerMB=0 -Dfile.encoding=UTF-8"
}
$HasKotlinJvmArgs = $ArgsList | Where-Object { $_ -like "-Dkotlin.daemon.jvmargs=*" }
if (-not $HasKotlinJvmArgs) {
    $ArgsList += "-Dkotlin.daemon.jvmargs=-Xmx1792m -XX:MaxMetaspaceSize=512m -XX:+UseG1GC"
}

Write-Host "=== OmniShizuku Release Build ===" -ForegroundColor Cyan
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
    Write-Host "Generated Release APKs:" -ForegroundColor Green
    $ApkPaths = @()
    $OutApk = Join-Path $RepoRoot "out\apk"
    $BuildApk = Join-Path $RepoRoot "manager\build\outputs\apk\release"
    if (Test-Path $OutApk) {
        $ApkPaths += Get-ChildItem -Path $OutApk -Filter "*release*.apk" -ErrorAction SilentlyContinue
    }
    if (Test-Path $BuildApk) {
        $ApkPaths += Get-ChildItem -Path $BuildApk -Filter "*.apk" -ErrorAction SilentlyContinue
    }
    if ($ApkPaths.Count -gt 0) {
        $ApkPaths | Sort-Object LastWriteTime -Descending | ForEach-Object {
            Write-Host ("  - {0} ({1:N2} MB)" -f $_.FullName, ($_.Length / 1MB))
        }
    } else {
        Write-Host "  (No release APK found)"
    }
} else {
    Write-Host "Release build failed with exit code $ExitCode. See log: $LogFile" -ForegroundColor Red
}

exit $ExitCode
