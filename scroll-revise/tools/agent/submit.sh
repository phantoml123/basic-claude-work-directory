#!/usr/bin/env bash
# Hand finished work over for review: commits it on its own qwen/<topic> branch, pushes that branch, and opens a pull
# request into the review branch. Never pushes to any other branch. Usage: tools/agent/submit.sh <topic> "<summary>"
set -euo pipefail
TOPIC="${1:?topic, e.g. fix-store-labels}"; SUMMARY="${2:?one-line summary}"
BASE="${REVIEW_BRANCH:-ccr-cd3ae8b0-zhbj0l}"
cd "$(dirname "$0")/../.."
tools/agent/check.sh
BR="qwen/$TOPIC"
git switch -c "$BR" 2>/dev/null || git switch "$BR"
git add -A && git commit -m "$SUMMARY" -m "Made by the local Qwen agent; checked with tools/agent/check.sh."
git push -u origin "$BR"
gh pr create --base "$BASE" --head "$BR" --title "$SUMMARY" --body "Local Qwen agent. Checks passed (tools/agent/check.sh). Needs review before merging."
