# Local Provider v1

The preview ships the `ILocalProvider` contract and a host client for discovery, approval, binding and cancellation. An independent APK implementing `extension-api/src/main/aidl/org/inputweave/extension/ILocalProvider.aidl` is required for inference. The project postpones its own implementation until input compatibility and interaction stabilize. Users source compatible model files and explicitly import them from device storage. GitHub distributions contain software and source code. Online processing after a local error requires a user-selected online connection and a new request.

An extension exports an explicit service with action `org.inputweave.LOCAL_PROVIDER_V1`. Users inspect its component and signer SHA-256 in host settings, then approve it locally. Profile protocol is `local`, `localComponent` is the approved `package/class`, and `model` is an extension model ID or a model reference imported through SAF. Independent extension signers are supported; signature permissions cannot be used as the sole authorization mechanism because they would prevent community-signed APKs.

| AIDL call | Contract |
| --- | --- |
| `apiVersion()` | returns exactly 1; fast metadata call, no inference |
| `modelsJson()` | JSON array `[{"id":"...","name":"..."}]`, ≤64 KiB, fast metadata call |
| `generate(id,modelId,systemPrompt,text,limits,callback)` | oneway, enqueue work in an isolated engine process; do not block Binder |
| `cancel(id)` | oneway, cooperative cancellation and prompt resource release |
| `unload()` | oneway, release model/context/native allocations |
| callback `onResult(id,text)` | final nonempty plain text ≤16,384 UTF-16 units |
| callback `onError(id,code,safeMessage)` | sanitized error; never echo input/key/path secrets |

`limits`: `threads` 1–4, `contextLength` 256–8192, bounded `maxTokens`, `temperature`, `topP`, `idleUnloadMs: 30000`, `releaseOnLock: true`. With an imported file: `modelUri`, `modelName`, `modelBytes`; URI grants are read-only and revoked at disconnect. The extension must open through ContentResolver, validate type/size and model format, never execute arbitrary content from a model file.

Extensions must validate `Binder.getCallingUid()` on every entry before dispatching to a worker, explicitly authorize the host package/signer or user-approved host, bound input/Binder payload sizes, restrict model paths, enforce limits internally, load on demand, cancel in native loops, unload on idle/lock/host death and never make a network fallback. Implement independent screen-lock handling; host death can prevent an unload call. Fast synchronous metadata calls must not perform disk/model loading; a broken third-party Binder implementation can still hang its caller's worker. Future protocol versions should make metadata asynchronous.

Permissions/lifecycle tests must include signer changes, multi-signer rejection, missing or incompatible API, process death, locked device, revoked SAF grant, huge/malformed models, timeout, cancellation, consecutive jobs and memory after unload. APK-installed extensions are executable trusted software, not sandboxed JSON resources; host pinning cannot prove an extension's privacy or resource behavior.

Recommended future engine implementation: separate `:inference` process, native libraries only in that APK, bounded queue, memory-mapped local files, per-task thread/context caps, a cancellable token callback, no keep-alive/wakelock, reproducible builds and documented model licenses.
