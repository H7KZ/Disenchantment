# AGENTS.md

Instructions for coding agents (and humans) working in this repository. Tool-specific files such as
`.claude/CLAUDE.md` import this one; keep shared rules here.

## Project

Disenchantment is a Spigot/Paper/Folia plugin that extends the anvil: **disenchant** (item -> enchanted book),
**shatter** (split an enchanted book), and opt-in **erase** (remove enchantments with a catalyst) and **grindstone**
extract/transfer. Optional layers: special anvils, Bedrock chest-menu fallback, Vault economy, cooldowns, SQLite stats,
PlaceholderAPI, third-party enchantment plugin adapters. Supports Minecraft 1.18 to 26.x.

Multi-module Maven:

| Module | Java | Role |
|--------|------|------|
| `core/` | 17 | All plugin logic, the `NMS` interface, tests |
| `v1_18_R1/` | 17 | NMS for 1.18 - 1.20.4 (NBT editing) |
| `v1_20_R4/` | 21 | NMS for 1.20.5 - 1.20.6 (NBT editing) |
| `v1_21_R1/`, `v1_21_R4/`, `v1_21_R5/` | 21 | NMS for 1.21+ (Bukkit API); `v1_21_R5` is also the `LATEST` fallback |
| `dist/` | - | Shades everything into `target/Disenchantment-<version>.jar` |
| `e2e/` | 21 | Real-server suite on Proofstone; separate project, not in the root reactor, needs Docker |

Words like shatterment, catalyst, split count, KEEP/DELETE, cell: [GLOSSARY.md](docs/engineering/GLOSSARY.md).

## Commands

```bash
mvn clean verify -B --offline                           # full build and tests; needs Spigot BuildTools in ~/.m2
mvn test -pl core --offline                             # core tests only, no BuildTools needed
mvn test -pl core --offline -Dtest=StatsCacheTest#testRecord
python .github/scripts/check-conventions.py            # comment, typography and reference rules (CI runs it)
python .github/scripts/check-javadoc.py --strict       # Javadoc on public/protected core members (CI runs it)
```

Use JDK 21. BuildTools setup (1.18, 1.20.6, 1.21.1, 1.21.8, all `--remapped`): [SETUP.md](docs/engineering/SETUP.md).
If `mvn` is not on PATH, use the Maven bundled with IntelliJ. e2e: [E2E.md](docs/engineering/E2E.md).

A change is done when the full build passes, both convention checks report nothing, and the doc that owns the topic is
updated.

## Invariants

- `core` and `v1_18_R1` compile for Java 17: no Java 18+ APIs (`List.getFirst`, ...) there.
- Folia: schedule through `SchedulerUtils`; `Bukkit.getScheduler()` throws on Folia.
- Check every abortable precondition before charging the player. After the charge, the result is delivered or refunded
  (`AnvilOperations.settle`).
- Anvil-result clicks other than a plain left/right pickup are cancelled (`AnvilEventGuards.isUnsafeResultClick`);
  loosening this duplicates items.
- `PrepareAnvilEvent` fires on every rename keystroke: no messages, random re-rolls or heavy work there.
- Vanilla enchantments are always collected, whether or not a plugin adapter is active.
- `StatsManager.getInstance()` is `null` when `logging.operations: false`; null-check every call. Read stats from
  `StatsCache` only; never query SQLite on the main thread.
- Anvil and grindstone listeners register through `EventExecutor` at the configured `EventPriority`, not `@EventHandler`.
- Event handler bodies catch and report through `DiagnosticUtils.throwReport(e)`.
- `Disenchantment.enable()`, `reload()` and `disable()` stay in step: anything registered or cached in one is handled
  in the others.
- `Config` getters are total: read through `ConfigValues`/`ConfigSpec`, never `config.getInt` and friends.
- `en.yml` and `cs.yml` hold the same keys (`LocaleMergeTest`).
- `events/api/` is public API for other plugins: do not change existing signatures.

## Traps

- **Config keys need a migration.** Migration 13 has shipped; a new key needs step 14 (class, `migrations/14.yml`,
  registration, `migration: 14`). Missing config keys are not merged in; missing locale keys are.
- **Version detection is numeric.** A patch of a known line already maps to that line's module, and anything newer than
  the table maps to `LATEST`. Often no code change is needed for a new Minecraft version.
- **`MinecraftVersion.currentVersionAtMost` / `AtLeast` compare the byte `value`**, inclusively; versions that share a
  value (1.21.9 to 1.21.11) compare as equal.
- **Commands use colons** (`disenchant:worlds`), and `CommandRegister` checks `disenchantment.command.use` for every
  subcommand except `anvil`.
- **Adapters live in a top-level `plugins` package** of each `v1_*` module, with their JARs in `libs/` as `system`
  dependencies.
- **The blank-book removal waits 2 ticks** because EnchantsSquared rewrites the slot one tick later; do not make it
  synchronous.
- **Tests extend `DisenchantmentTestBase`** (MockBukkit + `MockNMS`); it resets the static globals. Use
  `setConfig(key, value)`, which also clears config caches.

## How-tos

| Task | Doc |
|------|-----|
| Subcommand, config option, locale message, API event, listener, GUI screen | [RECIPES.md](docs/engineering/RECIPES.md) |
| Plugin adapter | [PLUGIN_ADAPTERS.md](docs/internals/PLUGIN_ADAPTERS.md#how-to-implement-a-new-plugin-adapter) |
| Minecraft version | [ADDING_NEW_VERSION.md](docs/engineering/ADDING_NEW_VERSION.md) |
| Tests | [TESTING.md](docs/engineering/TESTING.md) |
| Release | [CONTRIBUTING.md](docs/engineering/CONTRIBUTING.md#releasing) |

## Where things are

Design and module map: [ARCHITECTURE.md](docs/engineering/ARCHITECTURE.md). Per-subsystem detail:
[docs/internals/](docs/internals/README.md) (CORE, EVENTS, CONFIG_SYSTEM, COMMAND_SYSTEM, GUI_SYSTEM, NMS,
PLUGIN_ADAPTERS, UTILS). Full index: [docs/README.md](docs/README.md). User-facing behaviour is documented in
`docs/user/`; the public API in `docs/api/`.

## Conventions

Full rules: [CONVENTIONS.md](docs/engineering/CONVENTIONS.md).

- 4-space indentation, braces on the same line; match surrounding style. Static imports for the `Disenchantment`
  globals (`plugin`, `logger`, `nms`, `config`, `localeConfig`).
- Comments say why, in one or two lines; no restating, history, separators or commented-out code.
- No issue, PR, ticket, ADR or commit ids in code, tests, build files or workflows; state the reason instead.
- Javadoc on public types and members of `core`; skip it on `@Override` methods.
- ASCII punctuation in comments and developer docs; never change string literals for this.
- Conventional Commits (`feat:`, `fix:`, `docs:`, `test(e2e):` ...).
- When behaviour changes, update the doc that owns the topic (see the docs index).
