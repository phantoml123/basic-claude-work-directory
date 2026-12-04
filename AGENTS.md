# Instructions for AI agents (local Qwen via LM Studio Bionic)

The project is the Android app in `scroll-revise/` (Kotlin, Jetpack Compose, Gradle). Read `scroll-revise/README.md`
and, for the Moon game, `scroll-revise/docs/planet/`.

## Rules
- **Never commit or push to `main` or `ccr-cd3ae8b0-zhbj0l`.** Work on your own branch `qwen/<short-topic>`, made from
  `ccr-cd3ae8b0-zhbj0l`. Hand work in only with `scroll-revise/tools/agent/submit.sh <topic> "<summary>"`, which runs
  the checks, pushes your branch and opens a pull request for review. Never merge, force-push, rebase shared branches,
  or delete branches.
- Before submitting, `scroll-revise/tools/agent/check.sh` must print `CHECK PASSED`. While working,
  `check.sh --quick` runs just the Moon tests. Never skip, disable or delete a test to make it pass.
- On Windows use the PowerShell versions: `powershell -ExecutionPolicy Bypass -File tools\agent\check.ps1 [-Quick]`
  and `... -File tools\agent\submit.ps1 <topic> "<summary>"` (run from `scroll-revise\`).
- Keep each change small and about one thing. Don't touch `tools/models/` (3D model pipeline), `app/src/main/assets/`
  or binary files unless asked.
- Screenshot tests write PNGs to `scroll-revise/app/build/shots/`: look at them after UI changes.
- Game art and UI: no orange; mid/dark greys; realistic; no text on buildings. UI text says what's happening in words,
  not only numbers. Every button must respond (say why if it can't act). No two-finger panning in the base view.
- Write plain English in comments, commits and UI text.
