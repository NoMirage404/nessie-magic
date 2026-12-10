# Repository instructions

Nessie Magic is an Android accessibility-based input enhancement app. GPL-3.0-only. Keep changes reviewable and runnable.

## Invariants

- Never read password/sensitive/private/excluded editors. Inspect metadata before text.
- Never send a message, emulate Enter, paste through the clipboard, or invoke an editor send action.
- Every asynchronous result must match the editor identity, generation, revision, original text and selection immediately before writing.
- Every write requires explicit confirmation after preview. Unknown composition allows manual preview; composing blocks all writes.
- Own-write echoes must not retrigger rules or AI. No silent network fallback from local inference.
- No telemetry, accounts, ads, default input history, polling, keep-alive services or wake locks.
- Secrets stay in Android Keystore-backed AES-GCM storage, outside resources, logs, exports and source control.
- Community files are untrusted declarative JSON. Reject unknown fields, unsupported schemas, cyclic/missing dependencies, executable ZIP entries, unsafe paths and oversized data.
- Model engines and weights remain optional separate APKs. Do not add inference binaries to the host app.

## Structure and checks

- `core`: platform-independent Kotlin contracts, guards, rules, triggers, workflows, resource codec.
- `app`: accessibility integration, native floating View, Material 3 settings, providers, private settings and resources.
- `extension-api`: versioned AIDL contract, no runtime inference dependency.
- `test-editor`: separately installed cross-process test fixture; never shipped inside the host.
- Before delivery run `:core:test :app:testDebugUnitTest :app:lintDebug :app:assembleDebug`; compile `:app:assembleDebugAndroidTest :test-editor:assembleDebug` when changing device tests.
- Do not claim hardware compatibility, Android performance or long-duration stability from JVM/Robolectric tests. Record exact commands and unverified cases in `docs/VALIDATION.md`.
- Do not publish a release or commit signing keys. Release builds must use the maintainer's protected signing credentials.

Use JDK 17, Gradle wrapper 8.11.1, Android SDK 35 and Kotlin 2.1.20. `.tools/` is local-only. Never commit toolchains, model weights, input samples from users or real credentials.

The minimum supported OS is Android 9 (API 28); prioritize Android 13 and later. Android 9–12 use the manual preview fallback.
