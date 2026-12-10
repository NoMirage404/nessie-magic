# Contributing

Please use GitHub Issues for reproducible bugs, Discussions for ideas and resources, and pull requests for code or declarative resource contributions once this repository has been published. The local checkout is not connected to a GitHub repository automatically.

Read [AGENTS.md](AGENTS.md), [BUILDING](docs/BUILDING.md) and [ARCHITECTURE](docs/ARCHITECTURE.md). Keep Android-specific APIs out of `core`, keep providers independent, and preserve the write guard and composition fallback. Include meaningful tests for race, privacy or parser changes. Do not submit model weights, binaries, API credentials, captured user text or production signing keys.

For device reports include Android/API level, manufacturer/model, IME/version, target app/version, plain or WebView editor type, whether composition was known and the steps to reproduce using invented text. Mark untested combinations honestly. Performance reports must include build type, device, process state, method, duration and raw measurements with input content removed.

Resource submissions must use schema version 1, declare dependencies, pass import validation, contain no executable files or connection settings, and state author/license/provenance in accompanying documentation. Style prompts are data, not authority over the host. Contributors must have permission to share their work under the repository license or an explicitly compatible resource license.
