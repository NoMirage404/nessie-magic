# Changelog

## 1.2 — 2026-12-10

- Reorganized settings around the task. AI styles and local rules have direct import actions, workflows contain trigger and app-scope settings, and Home focuses on accessibility and the toolbar.
- Placed the ending-punctuation switch and its explanation directly on the AI styles page. The AI preview identifies the style used and can open the style picker.
- Aligned card action rows with full-width buttons. Actions share the row evenly and stack when labels need more space.
- Set the built-in styles to 中文转文言文, 诗词, 全部都是喵 and 中文转英语, with descriptions matching their prompts. Individual exports use `NessieMagic-<name>-v<card-version>.style.json`.
- Removed the built-in 猫娘 preset. Existing user-imported cards remain available, and older copies of the 猫娘 card receive a description and tag correction when their metadata matches the old business card.
- Kept existing user-created cards and workflows. A workflow that uses an unavailable retired style can be repaired from its step list.

## 1.1 — 2026-12-09

- Updated the four built-in AI style cards to credit Mirage404. On upgrade, saved style cards carrying the old default credit receive the same change.
- Removed the dark press overlay from navigation tabs and kept a visible keyboard focus outline.
- Increased vertical padding and spacing in settings cards. Rapid tab changes now continue the moving indicator from its current position. Page transitions respect the system animation setting.

## 1.0 — 2026-12-09

- Updated the Chinese home screen text and version display.
- Sampled the default green from the mascot. Added a color wheel, brightness slider, RGB and HEX inputs under More, with local persistence and light/dark color roles.
- Added a moving selection indicator to the main navigation and the Local and AI tabs. The indicator respects the system animation setting.
- Kept preview text scrollable while docking its confirmation action next to the floating toolbar.

## 0.1.0-alpha03 — 2026-12-09

- Renamed the app to Nessie Magic and added the supplied mascot to the launcher and toolbar.
- Made preview confirmation mandatory for writeback. AI opens the preview immediately with progress, cancellation and errors.
- Added full-bar dragging, a dedicated hide button, nested toolbar back navigation, and Material 3 navigation and cards.
- Added persistent drag ordering for styles and workflows. The overlay follows the saved style order.
- Retained the local inference extension interface. Compatible models are user-supplied files and local failures never switch providers automatically.

## 0.1.0-alpha02 — 2026-12-08

- Replaced the floating handle with Menu / Local / Insert / AI, separate anchored panels, saved portrait/landscape positions, and reserved space above the keyboard.
- Added simple Chinese rule, phrase, style, provider and trigger forms; advanced parameters/JSON are optional. Simplified navigation and app-range selection.
- Preserved terminal punctuation and removed unrequested full stops; verified committed editors support a single processing tap, while unknown composition still requires preview.
- Added focused event-node/retained-node recovery and safe preview for unknown surrounding-text offsets. Kept all identity, revision, original-text and selection guards.
- Added malformed/emoji selection protection and UI regressions. 58 unit/local/HTTP tests and 12 API 33 cross-app tests passed on the final preview. Actual user-device WeChat remains unverified.

## 0.1.0-alpha01 — 2026-12-08

- Minimum supported Android version is Android 9 (API 28), following the updated project scope.
- Initial Kotlin Android host, platform-independent engines, versioned resources and optional AIDL extension contract.
- Event-driven accessibility editor integration with privacy gates, composing/selection checks, guarded writes, echo suppression and bounded undo.
- Native floating toolbar and Material 3 settings for rules, styles, BYOK providers, workflows, imports and extension approvals.
- OpenAI-compatible, Gemini and Anthropic protocol implementations, offline RE2 rules, character conversion dictionaries and custom repository support.
- Added JVM/Robolectric/HTTP tests, separate editor fixture, instrumentation test sources, build/release automation and project documentation.
- Verified manual fallback on API 28 and cross-process guards on API 33; real Trime pinyin candidate commit and manual rule writeback exercised.
- Limited compressed ZIP input and all entry counts; rejected directory payloads and unsafe Windows paths, with security regression tests.

This alpha does not include an offline inference engine. Compatibility, power, memory and long-duration stability remain subject to actual validation; consult `docs/VALIDATION.md` for measured results.
