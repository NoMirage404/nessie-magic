# Privacy / 隐私说明

Nessie Magic does not operate an account service, relay server, model download service, analytics endpoint or advertising service. There are no telemetry, statistics, OCR, clipboard monitoring or automatic update checks in the app.

## Device-local processing

Only the focused, enabled, visible ordinary editor is eligible. Password flags and text/number password input types, Android 14+ accessibility-sensitive nodes, `IME_FLAG_NO_PERSONALIZED_LEARNING`, keyguard state, own app and user exclusion/allow lists are checked before reading text. Applications that withhold accessibility data cannot be made compatible by bypassing these checks.

Current input, results and bounded undo information exist only in process memory. They are cleared on editor/app changes, interruption, screen off and service destruction; undo is invalid after user text changes or 90 seconds. No input history is written to disk. Android and third-party applications manage their own input data independently.

Rules, resources, repository URL, model configurations, extension approvals and SAF model file references are local app configuration. Android cloud backup is disabled. API keys are encrypted with AES-GCM using an Android Keystore AES key. Hardware-backed storage depends on the device. Keystore invalidation means the key must be re-entered; the app does not silently store a plaintext fallback.

## Network

Network calls occur only for a user-configured online AI task (manual or explicitly enabled automatic workflow), explicit model-list/connection tests, or a user-initiated community repository operation. AI text goes directly to the configured provider; that provider's privacy policy applies. Prompts and examples in a selected style are part of that request. No online fallback occurs after local inference failure. No update downloader is implemented yet.

Remote requests require HTTPS. Explicitly enabled plain HTTP is limited to loopback (`localhost`, `127.0.0.1`, `::1`) for local services. Redirects are disabled so credentials cannot silently move to a different endpoint. No API keys or model endpoints are accepted from community resource files. Resource exports exclude the entire private model configuration and secret store. A prompt can still contain personal information entered by its author: inspect your own resources before sharing them.

## Optional extensions

Extensions are separately installed executable APKs, distinct from declarative community resources. The user explicitly approves the service component and signer SHA-256. The host verifies the pin before binding, gives only explicitly used model files temporary read grants, forwards text only for a local task, cancels on lock and asks for unload before disconnecting. An independently installed engine must implement its own caller validation, resource limits and privacy policy. Android cannot force an arbitrary third-party process to honor an unload request; compatibility must be tested per engine.

The optional developer panel holds only timings, counts and current module status. It does not record input, output, prompts, keys or package history. Do not include private input, API keys or unredacted provider responses in GitHub reports.
