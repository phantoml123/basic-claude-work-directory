# Windows version of submit.sh: checks, commits on qwen/<topic>, pushes that branch only, opens a pull request.
# Usage: powershell -ExecutionPolicy Bypass -File tools\agent\submit.ps1 <topic> "<summary>"
param([Parameter(Mandatory)][string]$Topic, [Parameter(Mandatory)][string]$Summary)
$ErrorActionPreference = "Stop"
$Base = if ($env:REVIEW_BRANCH) { $env:REVIEW_BRANCH } else { "ccr-cd3ae8b0-zhbj0l" }
Set-Location "$PSScriptRoot\..\.."
& "$PSScriptRoot\check.ps1"; if ($LASTEXITCODE -ne 0) { exit 1 }
$Br = "qwen/$Topic"
git switch -c $Br 2>$null; if ($LASTEXITCODE -ne 0) { git switch $Br }
git add -A; git commit -m $Summary -m "Made by the local Qwen agent; checked with tools/agent/check.ps1."
git push -u origin $Br
gh pr create --base $Base --head $Br --title $Summary --body "Local Qwen agent. Checks passed. Needs review before merging."
