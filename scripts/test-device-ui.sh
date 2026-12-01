#!/usr/bin/env bash
# Run instrumented tests without Gradle UTP uninstalling the user's debug app afterwards.
set -euo pipefail

serial="${1:-${ANDROID_SERIAL:-}}"
if [[ -z "$serial" ]]; then
    echo "Usage: scripts/test-device-ui.sh <adb-serial>" >&2
    exit 2
fi
root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
"$root/gradlew" -p "$root" assembleDebug assembleDebugAndroidTest --console=plain
adb -s "$serial" get-state
adb -s "$serial" install -r "$root/app/build/outputs/apk/debug/app-debug.apk"
adb -s "$serial" install -r "$root/app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk"
mkdir -p /tmp/opencode
log="$(mktemp /tmp/opencode/jellypilot-ui-tests.XXXXXX)"
trap 'rm -f -- "$log"' EXIT
adb -s "$serial" shell am instrument -w fr.jellypilot.app.test/androidx.test.runner.AndroidJUnitRunner | tee "$log"
if ! grep -Eq '^OK \([0-9]+ tests?\)' "$log"; then
    echo "Instrumented tests did not report success." >&2
    exit 1
fi
