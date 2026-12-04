# Windows version of check.sh: unit tests (and screenshots in app\build\shots\) plus a debug APK build.
# Usage: powershell -ExecutionPolicy Bypass -File tools\agent\check.ps1 [-Quick]
param([switch]$Quick)
$ErrorActionPreference = "Stop"
Set-Location "$PSScriptRoot\..\.."
if ($Quick) { .\gradlew.bat testDebugUnitTest --tests "com.scrollrevise.app.planet.*" } else { .\gradlew.bat testDebugUnitTest assembleDebug }
if ($LASTEXITCODE -ne 0) { Write-Host "CHECK FAILED"; exit 1 }
Write-Host "CHECK PASSED"
