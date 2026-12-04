# One-time setup on Windows for the local AI agent: installs JDK 21, Git and the GitHub CLI (winget), clones the review
# branch into a folder of its own, installs the Android SDK/NDK the build needs, and checks the build works.
# Run in PowerShell:   powershell -ExecutionPolicy Bypass -File setup-windows.ps1  [-Folder C:\qwen-work]
param([string]$Folder = "$HOME\qwen-work")
$ErrorActionPreference = "Stop"
$Repo = "https://github.com/phantoml123/basic-claude-work-directory.git"
$Branch = "ccr-cd3ae8b0-zhbj0l"
$Sdk = "$HOME\android-sdk"

function Need($id) { winget install --id $id -e --accept-source-agreements --accept-package-agreements --silent; if ($LASTEXITCODE -ne 0 -and $LASTEXITCODE -ne -1978335189) { Write-Host "winget couldn't install $id (it may already be installed)" } }
Write-Host "== Installing JDK 21, Git and GitHub CLI"
Need "EclipseAdoptium.Temurin.21.JDK"
Need "Git.Git"
Need "GitHub.cli"
# pick up the new PATH and JAVA_HOME without reopening the window
$env:Path = [Environment]::GetEnvironmentVariable("Path", "Machine") + ";" + [Environment]::GetEnvironmentVariable("Path", "User")
$jdk = Get-ChildItem "C:\Program Files\Eclipse Adoptium" -Directory -Filter "jdk-21*" | Select-Object -First 1
if ($jdk) { $env:JAVA_HOME = $jdk.FullName; [Environment]::SetEnvironmentVariable("JAVA_HOME", $jdk.FullName, "User") }

Write-Host "== Cloning the review branch into $Folder"
if (-not (Test-Path "$Folder\.git")) { git clone -b $Branch $Repo $Folder } else { git -C $Folder pull }

Write-Host "== Android SDK into $Sdk"
$sm = "$Sdk\cmdline-tools\latest\bin\sdkmanager.bat"
if (-not (Test-Path $sm)) {
    New-Item -ItemType Directory -Force "$Sdk\cmdline-tools" | Out-Null
    $zip = "$env:TEMP\cmdtools.zip"
    Invoke-WebRequest "https://dl.google.com/android/repository/commandlinetools-win-13114758_latest.zip" -OutFile $zip
    Expand-Archive $zip "$Sdk\cmdline-tools" -Force
    if (Test-Path "$Sdk\cmdline-tools\latest") { Remove-Item -Recurse -Force "$Sdk\cmdline-tools\latest" }
    Rename-Item "$Sdk\cmdline-tools\cmdline-tools" "latest"
}
[Environment]::SetEnvironmentVariable("ANDROID_HOME", $Sdk, "User"); $env:ANDROID_HOME = $Sdk
("y`n" * 20) | & $sm --sdk_root=$Sdk --licenses | Out-Null
& $sm --sdk_root=$Sdk "platform-tools" "platforms;android-36" "build-tools;36.0.0" "ndk;29.0.14206865" "cmake;3.31.6"
"sdk.dir=$($Sdk -replace '\\','\\')" | Set-Content "$Folder\scroll-revise\local.properties"

Write-Host "== Checking the build (first run downloads Gradle; takes a while)"
Push-Location "$Folder\scroll-revise"
.\gradlew.bat testDebugUnitTest --tests "com.scrollrevise.app.planet.ColonyTest"
Pop-Location
Write-Host ""
Write-Host "Done. Next (once): run 'gh auth login' and sign in with the agent's token. Then point Bionic at $Folder"
