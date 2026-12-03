# CLAUDE.md

Disenchantment: Spigot/Paper/Folia plugin that adds disenchanting (item -> book) and shattering (split a book) to the
anvil, plus erase and grindstone modes. Multi-module Maven: `core/` (all logic), `v1_*` (one NMS module per MC range),
`dist/` (shaded JAR). Map and design: [docs/engineering/ARCHITECTURE.md](../docs/engineering/ARCHITECTURE.md).
Docs index: [docs/README.md](../docs/README.md).

## Commands

```bash
mvn clean verify -B --offline                           # full verification (needs Spigot BuildTools in ~/.m2, see SETUP.md)
mvn test -pl core --offline                             # core tests only, no BuildTools needed
mvn test -pl core --offline -Dtest=StatsCacheTest#testRecord
python .github/scripts/check-conventions.py            # comments, typography, references (also in CI)
```

If `mvn` is not on PATH, use the Maven bundled with IntelliJ. `e2e/` is a separate project, not in the root reactor;
it needs Docker (see [E2E.md](../docs/engineering/E2E.md)).

## Invariants

- `core` and `v1_18_R1` compile for Java 17: no Java 18+ APIs there. Other `v1_*` modules are Java 21.
- Folia: schedule through `SchedulerUtils`; `Bukkit.getScheduler()` throws on Folia.
- `StatsManager.getInstance()` returns `null` when `logging.operations: false`; null-check every call site.
- Read stats from `StatsCache` only; never query SQLite on the main thread.
- Check every abortable precondition before charging the player; after the charge the result must be delivered or
  refunded.
- Anvil listeners register through `EventExecutor` at the configured `EventPriority`, not `@EventHandler`.
- Event handler bodies catch and report through `DiagnosticUtils.throwReport(e)`.
- Tests extend `DisenchantmentTestBase` (MockBukkit + `MockNMS`); it resets the static globals.
- New MC version: follow [ADDING_NEW_VERSION.md](../docs/engineering/ADDING_NEW_VERSION.md) (`MinecraftVersion` enum,
  `NMS_v*` class, adapters, root and `dist` POMs).

## Conventions ([CONVENTIONS.md](../docs/engineering/CONVENTIONS.md))

- 4-space indentation; match surrounding style.
- Comments say why, in one or two lines; no restating, no history, no separators, no commented-out code.
- No issue, PR, ticket, ADR or commit ids in code or tests; state the reason.
- Javadoc on public types and members of `core`; skip it on `@Override` methods.
- ASCII punctuation in comments and developer docs; never change string literals for this.
- Conventional Commits (`feat:`, `fix:`, `docs:`, `test(e2e):` ...).
- When behaviour changes, update the doc that owns the topic (see the docs index).
