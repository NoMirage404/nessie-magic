# Building and distribution

## Toolchain

- JDK 17 (workspace verified with Zulu 17.0.17).
- Gradle wrapper 8.11.1 with the official distribution SHA-256 pinned.
- Android Gradle Plugin 8.9.2; Kotlin 2.1.20.
- Android SDK platform 35 and build-tools 35.0.0; minSdk 28, targetSdk 35.
- `local.properties`: `sdk.dir=/absolute/path/to/Android/Sdk` (do not commit).

No Android Studio installation is required. No ADB or developer setting is needed for normal app use. ADB/emulator are development/test tools only.

```sh
./gradlew :core:test :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
./gradlew :test-editor:assembleDebug :app:assembleDebugAndroidTest :test-editor:assembleDebugAndroidTest
./gradlew :app:assemblePreview
```

Windows: replace `./gradlew` with `gradlew.bat`. In this workspace `tools/build-local.ps1` locates a project-local JDK/Gradle/SDK and redirects Gradle caches and debug signing to ignored `.tools/` paths. Ordinary developer machines can use the wrapper and normal Android SDK environment variables.

Outputs:

- `app/build/outputs/apk/debug/app-debug.apk`: debug build, signed with a development certificate.
- `app/build/outputs/apk/preview/app-preview.apk`: R8/resource-shrunk, non-debuggable preview signed with a **development** certificate. Installable for evaluation; do not use this certificate for public update continuity.
- `app/build/outputs/apk/release/`: release APK, signed only when the variables below are provided; otherwise unsigned.
- `test-editor/build/outputs/apk/debug/test-editor-debug.apk`: separate development fixture; not included in host distribution.
- `app/build/reports/tests/testDebugUnitTest`, `core/build/reports/tests/test`, `app/build/reports/lint-results-debug.html`.

## Release signing

Generate and protect a maintainer keystore outside version control. Set `IW_KEYSTORE`, `IW_STORE_PASSWORD`, `IW_KEY_ALIAS`, `IW_KEY_PASSWORD` in your private build environment, then run `:app:assembleRelease`. The app never ships this keystore. `IW_DEBUG_KEYSTORE` optionally controls the development keystore path.

Verify with SDK `apksigner verify --verbose --print-certs <apk>`, compute SHA-256, attach source archives/license/change notes and checksums to a GitHub Release. Preserve the signing identity for updates. Version names/codes are set in `app/build.gradle.kts`.

The release workflow uses protected GitHub secrets `ANDROID_KEYSTORE_BASE64`, `ANDROID_STORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`. Without them, the publish job fails rather than distributing an unsigned or debug-signed release. No GitHub repository or release is created by a local build.

## Device tests

Install the host and fixture with default settings on an isolated emulator. Run the host Keystore tests first (instrumentation restarts its target process), then enable the host service in system settings and run the separate fixture UI tests:

```sh
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r test-editor/build/outputs/apk/debug/test-editor-debug.apk
./gradlew :app:connectedDebugAndroidTest
# Enable Nessie Magic in system accessibility settings, then launch the host once.
./gradlew :test-editor:connectedDebugAndroidTest
```

The service must be enabled explicitly before the fixture tests. UI automation requests `FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES`; its instrumentation target is the fixture, so the host service is not force-stopped. The fixture tests assume the host's default manual-only settings and starter rules. Tests operate only on this fixture. See [COMPATIBILITY](COMPATIBILITY.md) for manual real-IME tests. CI can enable the service using the isolated test device shell; this does not grant the shipping app any ADB dependency. A previous host-targeted UI harness left dead service bindings on API 33 after instrumentation force-stopped the app; reboot the isolated emulator if this occurs.
