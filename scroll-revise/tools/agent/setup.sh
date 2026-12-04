#!/usr/bin/env bash
# One-time setup for a local AI agent (macOS / Linux / WSL): JDK 21 check, Android SDK + NDK, local.properties.
# Usage: tools/agent/setup.sh            (from scroll-revise/)
set -euo pipefail
cd "$(dirname "$0")/../.."
SDK="${ANDROID_HOME:-$HOME/android-sdk}"

java -version 2>&1 | grep -q '"21' || { echo "Install JDK 21 first (e.g. 'brew install openjdk@21' or Temurin 21), then re-run."; exit 1; }

if [ ! -x "$SDK/cmdline-tools/latest/bin/sdkmanager" ]; then
  case "$(uname)" in Darwin) OS=mac ;; *) OS=linux ;; esac
  mkdir -p "$SDK/cmdline-tools"
  curl -fL -o /tmp/cmdtools.zip "https://dl.google.com/android/repository/commandlinetools-${OS}-13114758_latest.zip"
  unzip -q -o /tmp/cmdtools.zip -d "$SDK/cmdline-tools" && rm -rf "$SDK/cmdline-tools/latest" && mv "$SDK/cmdline-tools/cmdline-tools" "$SDK/cmdline-tools/latest"
fi
SM="$SDK/cmdline-tools/latest/bin/sdkmanager"
yes | "$SM" --sdk_root="$SDK" --licenses >/dev/null
"$SM" --sdk_root="$SDK" "platform-tools" "platforms;android-36" "build-tools;36.0.0" "ndk;29.0.14206865" "cmake;3.31.6"
# Optional: an emulator to run the app (Robolectric tests don't need it).
if [ "${WITH_EMULATOR:-0}" = 1 ]; then
  ARCH=$([ "$(uname -m)" = arm64 ] || [ "$(uname -m)" = aarch64 ] && echo arm64-v8a || echo x86_64)
  "$SM" --sdk_root="$SDK" "emulator" "system-images;android-36;google_apis;$ARCH"
  echo no | "$SDK/cmdline-tools/latest/bin/avdmanager" create avd -n scroll -k "system-images;android-36;google_apis;$ARCH" --force
fi
echo "sdk.dir=$SDK" > local.properties
echo "Done. Check with: tools/agent/check.sh"
