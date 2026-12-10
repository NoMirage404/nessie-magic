# Development roadmap

## Alpha foundation (this checkout)

- Kotlin modules, real accessibility adapter, privacy gates and guarded node writes.
- Offline rules, custom prompts/cards/providers, triggers/workflow lists and declarative resource manager.
- Optional extension IPC and SAF file references, no bundled inference.
- Build, unit/HTTP/Robolectric tests, independent editor fixture and instrumentation sources.

## Next acceptance gate

- API 28 and 33 fixture tests have passed for the initial input integration (see exact builds in VALIDATION). Next run API 35+ and real Chinese pinyin IMEs on multiple brands. Fix any composition/echo/focus regressions before recommending automatic mode.
- Expand integration tests for stale asynchronous results, selection/cursor restoration, app switch, lock, custom/WebView editors and IME floating modes.
- Measure release APK size, settings-closed PSS, idle CPU/network, rule latency and editor-ack latency separately. Perform eight-hour power measurements with a control run and at least 72-hour stability tests.
- Complete English UI/localization extraction (current runtime UI primarily Chinese, platform metadata includes English), accessibility labels/text scaling, error-preserving forms, tablet/multiwindow layout.
- Validate Gemini/Anthropic and multiple compatible providers against real user-authorized test endpoints; local HTTP protocol fixtures do not certify any vendor service.

## Extensibility and community

- Keep the optional local inference interface. Revisit a separately maintained engine once input compatibility and interactions stabilize. Measure cold-start and warm-response latency, peak memory and power on target phones before offering an extension. Users supply compatible model files through local import.
- Add richer dictionary/phrase resources for contextual simplified/traditional conversion, resource version constraints, migration and dependency resolution UI.
- Add repository list management, revision previews, signed metadata/trust UX and optional manual GitHub release checks. No background synchronizer or central server.
- Set up the maintainer GitHub repository, Issues/Discussions, resource PR templates, signing identity and reproducible Releases. These remote settings are not created by the local checkout.
