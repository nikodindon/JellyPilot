# Development environment

This file records the local setup used to build and verify JellyPilot v0.2. It contains **no secrets**.

## Workstation

- Linux Mint (x86_64), Android SDK installed locally.
- JDK 17, Gradle wrapper 8.13, Android Gradle Plugin 8.13.2, Kotlin 2.2.21.
- Memory-constrained Gradle settings in `gradle.properties` (`-Xmx2048m`, Kotlin daemon 1.5 GB, no parallel builds).
- Jellyfin server runs on the same LAN at **`http://192.168.2.157:8096`**, version **10.11.11**, server id
  `d7da0ebdf0294fa1bf84ef09ae52d9e1`.
- Libraries used for smoke tests: **Films** (movies, 60 items) and **Séries** (TV shows).
- The server's reported `LocalAddress` (`192.168.1.19`) is stale; always use `192.168.2.157` from the LAN.

## Test device

- Realme phone, model **RMX3834**, Android 15 / API 35, 720×1600, 320 dpi.
- Connected over USB (`adb devices`); debug build installed as `fr.jellypilot.app`.
- Playback smoke test: `#Iamhere` on `/data/movies5` successfully played via HLS with resume and external SRT
  subtitles. Tested play/pause, subtitle/audio selection, and playback speed sheet on device.
- Direct-play fallback is not yet fully device-verified: available HEVC 10-bit test content exceeds this handset's
  decoder capabilities, while supported H.264 test files reside on missing server paths.
- Logcat: `adb logcat -d --pid=$(adb shell pidof fr.jellypilot.app)`.

## Local credentials

`local.properties` is gitignored and may contain:

```properties
sdk.dir=/path/to/Android/Sdk
jellyfin.test.url=http://192.168.2.157:8096
jellyfin.test.user=<test user>
jellyfin.test.password=<test password>
```

The test account is intentionally **not** reproduced in source, docs, commits or screenshots. Use a dedicated
Jellyfin account for development.

## Build and run

```bash
./gradlew assembleDebug --no-configuration-cache
./gradlew installDebug
adb shell am start -n fr.jellypilot.app/.MainActivity
```

Quality gates:

```bash
./gradlew ktlintCheck detekt testDebugUnitTest
scripts/test-device-ui.sh <adb-serial>   # device must be awake and unlocked
```

On this machine, builds occasionally compete with the Jellyfin server for memory. If the Gradle daemon dies, run
`./gradlew --stop`, check `free -h`, and retry; builds are deliberately serialized.

Use the device-test script on a personal development phone: it installs APKs with `adb install -r` and runs the
instrumentation runner directly, without uninstalling the app afterwards. Gradle's `connectedDebugAndroidTest`
cleanup removed the app and its local configuration during testing; reserve that path for disposable devices.
The script checks the instrumentation summary and fails if the runner does not report success. The direct-runner
path was verified with an identical preferences-file digest before and after the six instrumented tests.

## Network caveat during testing

The phone once auto-connected to a different Wi-Fi network and could no longer reach `192.168.2.157`. For UI
verification, USB port forwarding can bridge the phone to the development machine:

```bash
adb reverse tcp:8096 tcp:8096
```

Then use `http://127.0.0.1:8096` in the app. This is a loopback address, so the private-host validation still
applies. The normal LAN URL remains the documented default. Remove the rule with `adb reverse --remove tcp:8096`.

## Verification captures

Temporary screenshots taken with `adb exec-out screencap -p > /tmp/<name>.png` during v0.1:

- `/tmp/onboarding2.png` — onboarding
- `/tmp/addserver_result2.png` — validated server card
- `/tmp/login.png` — login form
- `/tmp/home_loopback.png` — home hero/resume rows
- `/tmp/home_scroll_ok.png` — home scrolled rows
- `/tmp/library.png` — library grid
- `/tmp/detail_scrolled2.png` — detail with cast/similar
- `/tmp/profile_final.png` — profile and theme controls
- `/tmp/search.png`, `/tmp/pilot.png` — placeholders

These files are local artifacts only and are not committed.
