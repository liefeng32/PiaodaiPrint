#!/usr/bin/env bash
# Build helper. On an ARM64 Linux host (for example an Android phone running
# Ubuntu in proot), AGP's bundled AAPT2 is x86_64 and cannot run. If a Termux
# ARM64 AAPT2 wrapper has been prepared at /opt/termux-aapt2/wrapper/aapt2,
# this script points AGP at it automatically.
set -euo pipefail
cd "$(dirname "$0")/.."

export ANDROID_HOME="${ANDROID_HOME:-/opt/android-sdk}"
export ANDROID_SDK_ROOT="${ANDROID_SDK_ROOT:-/opt/android-sdk}"

args=()
if [ -x /opt/termux-aapt2/wrapper/aapt2 ]; then
  args+=("-Pandroid.aapt2FromMavenOverride=/opt/termux-aapt2/wrapper/aapt2")
fi

exec ./gradlew "$@" "${args[@]}"
