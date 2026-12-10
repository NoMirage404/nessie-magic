# Resource format v1

All community resources are UTF-8 JSON with explicit `schemaVersion: 1`, `kind` and an ID matching `[a-zA-Z0-9][a-zA-Z0-9_.-]{0,79}`. Unknown fields are rejected by Kotlin serialization. Future schemas are rejected until a migration is implemented. A resource version is author-provided metadata; schema compatibility is exact v1. Dependency version ranges/migrations are not implemented in this alpha.

| File | kind | Model |
| --- | --- | --- |
| `*.style.json` | `style` | `StyleCard` |
| `*.rule.json` | `rule` | `RulePack` containing `TextRule` |
| `*.trigger.json` | `trigger` | `TriggerConfig` |
| `*.workflow.json` | `workflow` | `Workflow` containing ordered `WorkflowStep` |
| `*.pack.zip` | multiple JSON entries | bounded ZIP, never executable |

Canonical examples are in `app/src/main/assets/resources`. The runtime models in `core/Models.kt` define defaults. `ResourceCodec` is the authoritative validator.

## Style

Individual style exports use `NessieMagic-<card name>-v<card version>.style.json`, for example `NessieMagic-中文转文言文-v1.0.0.style.json`. The file name can be changed. Imports use the JSON kind and schema, and same-ID replacement uses the JSON `id`. Pack entry names use resource IDs.

Fields: `id`, `name`, `author`, `version`, `description`, `icon` (text/emoji), `tags`, `systemPrompt`, `examples: [{input,output}]`, optional `recommendedModel`, `generation: {temperature,topP,maxTokens}`, `dependencies: [resourceId]`, `useProfileGeneration`.

`recommendedModel` is advisory text only: importing does not change the selected model, create a connection or make a request. Model binding lives in private host settings. `useProfileGeneration: true` uses the selected profile's parameters. A custom prompt can implement translation, rewriting, tone, characters, business or other styles. This schema is inspired by open role-card conventions but does not claim binary compatibility with SillyTavern PNG cards.

## Rule

Pack fields: `id`, `name`, `version`, `rules`, `conflict: SEQUENTIAL | FIRST_MATCH`, `dependencies`.

Rule fields: `id`, `name`, `enabled`, `match`, `pattern`, `action`, `value`, `suffix`, `choices`, `dictionary`, `priority`, `maxExecutions`, `allowRepeat`, `scope`, `caseSensitive`.

- `match`: `KEYWORD`, `REGEX`, `WHOLE_WORD`, `PREFIX`, `SUFFIX`, `COMMAND`, `ALWAYS`.
- `action`: `REPLACE`, `DELETE`, `BEFORE`, `AFTER`, `BOTH`, `RANDOM_PHRASE`, `RANDOM_EMOTICON`, `EXPAND`, `UPPERCASE`, `LOWERCASE`, `FULL_WIDTH`, `HALF_WIDTH`, `DICTIONARY`, `DATETIME`.
- `scope`: `ALL`, `SELECTION`, `CURRENT_LINE`; selection offsets are UTF-16.
- `value` is a literal string, not executable code and not regex replacement syntax. `BOTH` uses `value` before and `suffix` after. `RANDOM_PHRASE` replaces; `RANDOM_EMOTICON` appends one choice.
- Variables: `{{date}}` ISO local date, `{{time}}` local HH:mm, `{{datetime}}` ISO offset datetime, `{{year}}` local year. Device time zone applies.
- RE2/J guarantees linear regex matching and rejects lookaround/backreferences. Zero-length matches are ignored. Patterns ≤512 characters; pack ≤256 rules; executions 1–100; dictionary ≤10,000 nonempty keys. Dictionary conversion uses a precompiled longest-prefix trie. It can hold custom simplified/traditional words or phrases; it is not a language model.
- Repeat suppression keys are `packId/ruleId`, scoped to the current editor; deletion/session change clears suppression. Own-write events are always suppressed from automatic processing, even if `allowRepeat` is true. This flag permits a later deliberate/user-triggered match, not an infinite self-loop.

```json
{"schemaVersion":1,"kind":"rule","id":"my-rules","name":"我的规则","rules":[{"id":"gg","name":"感谢短语","match":"COMMAND","pattern":"/gg","action":"EXPAND","value":"感谢，合作愉快！"}]}
```

## Trigger

Fields: `id`, `name`, `enabled`, `debounceMs` (200–10,000), `conditions: [{kind,value}]`, `combination: ANY | ALL`, `allowPackages`, `denyPackages`, `dependencies`.

Condition kinds: `MANUAL`, `REALTIME`, `KEYWORD`, `SPACE`, `PUNCTUATION`, `IDLE`, `COMMAND`, `SELECTION`, `APPLICATION`. Application condition `value` is a package name. Host-wide privacy/app exclusions always win. Automatic processing must also be enabled in host settings; importing an enabled trigger alone does not start it. Manual toolbar actions explicitly select a processor and bypass automatic trigger conditions while preserving all write/privacy guards.

## Workflow

Fields: `id`, `name`, `version`, `steps: [{type: RULE|AI,resourceId,enabled}]`, optional `triggerId`, `dependencies`. There are 1–12 steps. Referenced rule/style/trigger resources must exist. Explicit and implicit dependencies are checked for missing references and cycles. Workflows cannot execute code or recursively invoke other workflows. A cross-app result is available for preview after all enabled stages succeed and is written after explicit confirmation and editor validation.

## Pack import / repository

Individual resources ≤1 MiB; ZIP ≤64 JSON entries and ≤8 MiB expanded; total custom resource store ≤8 MiB and ≤256 resources. Absolute/traversal/backslash ZIP names and all non-JSON files are rejected. Entries are read in memory and **never extracted**. Duplicate incoming IDs, missing dependencies and cycles fail the transaction. Same-ID replacements are shown before import; writes use `AtomicFile`.

API keys, request endpoints, provider connections and extension approvals have no fields in these models and cannot be imported/exported as community resources. Prompts are untrusted text, so review any private data you authored before sharing.

A custom repository is an HTTPS JSON index, for example a GitHub raw file:

```json
{"schemaVersion":1,"name":"My resources","entries":[{"name":"My style","version":"1.0.0","url":"https://your-host.example/my.style.json","sha256":"<64 hexadecimal characters>","zip":false}]}
```

No repository is queried automatically. Index ≤256 KiB/256 entries; downloads ≤8 MiB, HTTPS with no redirects, mandatory SHA-256. The checksum protects integrity relative to the index, not the trustworthiness of the index author. Users review imported prompts/rules.
