# Module contracts and lifecycle

The Android adapter owns editor state. The core engines accept immutable text/context and return transformed text. They do not have an Android context, network client, clipboard, send action or persistence capability.

```mermaid
flowchart LR
  E[Accessibility events] --> P[Privacy gate and editor snapshot]
  P --> T[Trigger Engine]
  T --> W[Workflow Engine]
  M[Manual toolbar] --> W
  W --> R[Offline Rule Engine]
  W --> A[AI Provider interface]
  A --> H[User-configured HTTP adapter]
  A --> L[Approved optional local APK]
  R --> G[Identity revision text selection composition guard]
  A --> G
  G --> V[Preview and explicit confirmation]
  V --> N[Guarded node write]
  N --> X[Own-write echo suppression]
  RM[Resource Manager] --> T
  RM --> W
```

## Core API

`EditorIdentity` includes package, window, stable node identity within this session and a monotonically advanced generation. `EditorSnapshot` includes revision, current text, normalized UTF-16 selection and `UNKNOWN / COMPOSING / COMMITTED` composition state. Text is bounded to 16,384 UTF-16 code units.

`WriteGuard.canApply` compares identity, generation, revision, original text and selection. Composing always blocks. Every write requires preview and explicit confirmation. `WriteGuard.diff` computes a surrogate-safe minimal patch and cursor mapping, although the Android writer uses a whole-node `ACTION_SET_TEXT` when no atomic range API is available.

`RuleEngine` compiles RE2 expressions and dictionary tries on demand, runs up to 256 enabled rules sorted by priority, and bounds execution count/output size. Literal matching uses simple string search for bounded practical packs; no unnecessary global Aho-Corasick index is built. Rule IDs are namespaced by pack for repeat suppression. Imported/edited resources invalidate the engine cache. `SEQUENTIAL / FIRST_MATCH` and per-rule scope/repeat/count are explicit data.

`TriggerEngine.matches(config, event)` is pure. Conditions combine with ANY/ALL and package allow/deny checks. Automatic events require known committed composition and can prepare a preview. The Android host owns cancellable debounce scheduling.

`WorkflowEngine.execute` processes up to 12 ordered rule/AI steps, checks coroutine cancellation between steps, rejects missing resources and does not recursively execute workflows. A failed step stops the pipeline without writing partial results. Rules after a text-changing workflow stage use the complete stage output; selection-only cross-app processing is sliced and stitched by the Android adapter.

`AiProvider.complete / models` receives a user-created `ModelProfile`, a secret supplied independently, and a `StyleCard`. Providers return plain text; errors remain errors. API adapters use bounded responses, timeouts, cancelled OkHttp calls, no redirects and no body logging. A style's `useProfileGeneration` selects model-config parameters; otherwise its own generation settings take priority.

## Android session lifecycle

Only text change, selection, focus and window change/state events are subscribed. The service queries only the focused application editor. It never enumerates text across the tree. Metadata/privacy checks precede `.text`. Keyboard bounds are queried on window events for overlay anchoring.

Every text or selection change invalidates pending work/preview. A single task key deduplicates work for the same editor revision and mode. Online starts are cancellably spaced at least three seconds apart. Stale results are discarded. A successful action request is followed by text/identity echo acknowledgement; a single bounded delayed read checks failure, without retries. An echo marks the output as ineligible for automatic retriggering until user edits it. Undo/original snapshots stay only in the current session and require an unchanged acknowledged output.

Android 13+ `InputMethod` subclasses receive composition/selection callbacks. Lifecycle overrides deliberately do not call the base `onFinishInput`, whose documented default clears active composing text. `getSurroundingText` is queried only when processing a task and runs off the main thread because official docs warn it can be slow. The result, offset, selection and composition spans are rechecked. Pre-13/unknown editors remain manual.

The overlay uses the native View type `TYPE_ACCESSIBILITY_OVERLAY`. It is destroyed on ineligible focus, lock, interrupt and service destruction. Settings and overlay share a user-selected seed color. Material color roles adapt controls for light and dark mode. The preview action is outside the scrollable text and follows the edge facing the main toolbar.

## Offline IPC

`extension-api` contains AIDL v1 only. `LocalProviderClient` discovers action `org.inputweave.LOCAL_PROVIDER_V1`, checks a locally approved component/certificate, binds explicitly and passes a bounded request with threads/context/token/timeout limits. Models use persistable SAF references; only the selected model gets a temporary read grant to the approved extension. Request cancellation invokes `cancel`. Idle completion schedules one 30-second unload/disconnect. Screen off cancels and disconnects immediately while the host service is active. No process is created before a local task/list request.

Extensions must validate calling UID, load models on demand, enforce all limits internally, support cancellation, lock handling and unloading even if the host dies. See [EXTENSIONS](EXTENSIONS.md). An installed extension is executable software, so user approval and independent trust are essential; community JSON cannot install or authorize it.
