# Android input compatibility and safe fallback

## Verified API behavior from official documentation

Consulted during implementation on 2026-12-08:

- [AccessibilityService](https://developer.android.com/reference/android/accessibilityservice/AccessibilityService): `onCreateInputMethod/getInputMethod`, focused windows and accessibility overlays.
- [AccessibilityServiceInfo](https://developer.android.com/reference/android/accessibilityservice/AccessibilityServiceInfo): API 33 `FLAG_INPUT_METHOD_EDITOR`.
- [InputMethod](https://developer.android.com/reference/android/accessibilityservice/InputMethod): `onUpdateSelection` composing candidates and explicit infinite-loop warning; `onFinishInput` default clears composition, so this host overrides it without editing.
- [AccessibilityInputConnection](https://developer.android.com/reference/android/accessibilityservice/InputMethod.AccessibilityInputConnection): `getSurroundingText` may block for seconds/fail/return less text; styled text can expose composing spans. `setSelection` + `commitText` are separate asynchronous operations.
- [AccessibilityNodeInfo](https://developer.android.com/reference/android/view/accessibility/AccessibilityNodeInfo): `ACTION_SET_TEXT`, selection actions, password and API 34 sensitivity flags.
- [Android 13 restricted settings](https://support.google.com/android/answer/12623953): user-controlled authorization for sideloaded accessibility apps.

Documentation verification is not device compatibility verification. Keep measured results in `VALIDATION.md`.

## Decisions

| Situation | Behavior |
| --- | --- |
| Android 13+, current composing candidate range | Cancel/skip processing and never write |
| Committed callback and consistent editor/text/selection | Preview and explicit confirmation before writeback. Opt-in automatic tasks can prepare a preview. |
| Surrounding-text offset is -1 (officially unknown), or connection metadata unavailable | Manual preview and explicit confirmation using the revalidated focused node |
| Focus lookup absent in a custom/virtual editor | Use its focused event node or refresh the retained focused node, only within the current focused application window |
| Android 9–12 or unknown composing state | Manual result preview and explicit “finished composing” confirmation |
| Surrounding text offset/selection/package mismatch | Reject, do not try clipboard or key injection |
| Missing surrounding-text support | Manual fallback, still compare node identity/text/revision/selection |
| No `ACTION_SET_TEXT`, rejected action or inconsistent echo | Explain failure; no retries or alternate unsafe write |
| Password/private/sensitive/excluded editor, lock | Destroy overlay, cancel work, clear snapshots |
| User types/deletes/selects/switches app or editor during request | Cancel and invalidate; stale output cannot pass write guard |
| Local model failure | Error, no online fallback |

The first version uses one node-addressed `ACTION_SET_TEXT` for actual text replacement, then requests a mapped cursor position. A minimal range patch is computed, but partial cross-app writes using separate select/commit IPC calls are deliberately not enabled: the public API does not provide a compare-and-replace transaction and IME changes can interleave. Full replacement can affect editor-specific spans/formatting; rich text editors require compatibility testing. A successful action return only means the target accepted the request, so an observed echo is required for undo eligibility.

No public Android API can guarantee atomicity between final state validation and a different app applying an asynchronous edit. Focused node identity and freshness checks reduce this risk; the project does not claim an impossible universal guarantee. High-risk editors must remain excluded and unknown states use preview.

## Manual test matrix

Test Android 9/10/12 (manual fallback), 13/14/15/16 and multiple brands, including Samsung, Pixel/AOSP, Xiaomi, Oppo/OnePlus, Vivo and Honor when hardware is available. Test Gboard, Samsung Keyboard and common Chinese IMEs with actual versions recorded.

For each combination exercise:

1. Pinyin candidate composition, segmentation, candidate replacement, long phrases, space/punctuation commit and backspace while composing.
2. Selection, reversed selection, mid-text edits, surrogate-pair emoji, multiline and RTL input.
3. Rapid field/app switches, app background/foreground, screen lock, orientation, split screen and floating/split keyboards.
4. User edit/delete while AI runs, cancel, timeout, duplicate tap, stale response, own-write echo and undo after edits.
5. Password, visible/numeric password, incognito editor, secure/custom/WebView editors and excluded applications.
6. Offline operation, zero unsolicited traffic, idle CPU and memory with settings closed, actual power test and ≥72-hour stability.

Do not use personal messages as test data. The separate `test-editor` validates cross-process plumbing and can explicitly generate a composing span; it does not substitute for a real Chinese IME test.
