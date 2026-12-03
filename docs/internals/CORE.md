# Core Plugin Class

`core/src/main/java/com/jankominek/disenchantment/Disenchantment.java`

The main entry point. Extends `JavaPlugin`. All subsystems are initialized here and the globally-shared static
references live here.

---

## Static Globals

These fields are set once during `enable()` and accessed throughout the codebase via static imports.

| Field          | Type                       | Purpose                                                                                         |
|----------------|----------------------------|-------------------------------------------------------------------------------------------------|
| `plugin`       | `Disenchantment`           | The `JavaPlugin` instance. Used to access `getDataFolder()`, `getServer()`, scheduler, etc.     |
| `nms`          | `NMS`                      | The version-specific NMS implementation loaded by `NMSMapper`.                                  |
| `config`       | `FileConfiguration`        | The live plugin config. Set from `getConfig()` after `ConfigUtils.setupConfig()`.               |
| `localeConfig` | `FileConfiguration`        | The active locale file loaded into memory. Set from `YamlConfiguration.loadConfiguration(...)`. |
| `logger`       | `java.util.logging.Logger` | The plugin logger. Set from `getLogger()`.                                                      |
| `enabled`      | `boolean`                  | Runtime toggle mirror of `enabled:` in config. Only `/disenchantment status` reads it; event handlers read `Config.isPluginEnabled()`. |
| `maintenanceEnabled` | `boolean`            | Session-only maintenance switch (`/disenchantment maintenance`), never persisted; read by `AnvilEventGuards`. |
| `startedAt`    | `Instant`                  | Captured at start of `enable()`. Used to calculate uptime in diagnostic reports.                |
| `commandName`  | `String` (static final)    | `"disenchantment"` - the root command registered in `plugin.yml`.                               |
| `spigotmcId`   | `int` (static final)       | `110741` - SpigotMC resource ID for the update checker.                                         |
| `bstatsId`     | `int` (static final)       | `19058` - bStats plugin ID.                                                                     |

---

## Plugin Lifecycle

### `onEnable()` / `onDisable()`

Thin wrappers around `enable()` / `disable()`. An exception from `enable()` goes to `DiagnosticUtils.throwReport(e)`
(full crash report) and the plugin disables itself, instead of staying half-initialised.

### `enable()` - startup sequence

1. **Statics** - `plugin`, `logger`, `startedAt`.
2. **Config** - `ConfigUtils.setupConfig()` (saves the default, parses strictly, applies migrations with a
   `config.yml.bak` backup). A YAML syntax error never overwrites the file: it is copied to
   `config.yml.broken-<timestamp>`, defaults are used in memory and saves are suppressed. Config is loaded before NMS so
   debug logging works during NMS setup; the debug flag is synced from `logging.level`.
3. **NMS** - `NMSMapper.setup()`; `null` means unsupported version: log SEVERE and disable.
4. **Locale** - `ConfigUtils.setupLocaleConfigs()` extracts bundled locales (existing files are kept, missing keys merged
   in). The configured locale is loaded from `plugins/Disenchantment/locales/<locale>.yml`, falling back to `en`, then to
   the JAR resource. No locale at all: SEVERE and disable.
5. **Runtime flag** - `Disenchantment.enabled = Config.isPluginEnabled()`.
6. **Adapters** - `SupportedPluginManager.activatePlugins(<names of loaded plugins>)`.
7. **Validation** - `ConfigValidator.validateAndLog(false)`: everything except world names.
8. **`ServerLoadEvent` hook** (one-shot anonymous listener) - validates world names (world plugins such as Multiverse
   load worlds after every plugin enabled) and calls `EconomyUtils.setup()`. Economy is hooked here because VaultUnlocked
   registers its Vault bridge after all `onEnable()` calls; a one-tick delay is still too early on Paper.
9. **Startup log** - at INFO: NMS module (`NMS module: <class>`, asserted by the e2e suite) and active adapters; at DEBUG
   also MC version, Folia flag, locale, priorities and economy settings.
10. **Listeners** - `DisenchantListener` (also registers `AnvilSessionListener`), `DisenchantClickListener`,
    `ShatterListener`, `ShatterClickListener`, `EraseListener`, `EraseClickListener`, `GrindstoneListener` (each at its
    configured `EventPriority`), then `GUIClickEvent`, `SpecialAnvilListener`, `BedrockListener` as plain `Listener`s.
    Then `SpecialAnvilRecipe.register()`.
11. **Command** - `CommandRegister` (executor) and `CommandCompleter` (tab completer) on `disenchantment`.
12. **bStats** - `metrics = new BStatsMetrics(...)`, kept so it can be shut down; then `StatsManager.init(...)` if
    `logging.operations` is true.
13. **Update checker** - `UpdateChecker.run(...)`, task added to `tasks`.
14. **PlaceholderAPI** - registers `DisenchantmentPlaceholderExpansion` when the plugin is present.

### `disable()`

`BedrockAnvilGUI.closeAll()` first (Bukkit does not close inventories of a disabled plugin, so inputs are handed back),
then cancel `tasks` and all plugin tasks, deactivate adapters, reset `EconomyUtils`, `LuckPermsUtils`,
`CooldownManager`, `SpecialAnvilListener`, unregister the recipe, `StatsManager.shutdown()`, `metrics.shutdown()`.

### `reload()` (`/disenchantment reload`)

Re-runs config and locale setup and the debug flag, `HandlerList.unregisterAll(plugin)`, clears shatter selections,
re-registers the same listeners as `enable()` (so new priorities apply), `SpecialAnvilRecipe.reregister()` (hands the
registration to the global region on Folia), re-activates adapters, `ConfigValidator.validateAndLog()` (with world
names), re-hooks economy, resets `LuckPermsUtils`, syncs `enabled`, and replaces `StatsManager` and `BStatsMetrics`
(the old submitter is shut down first). It logs `Disenchantment reloaded.`, which the e2e suite waits for.

**Keep `enable()` and `reload()` in step**: a new listener or subsystem must be added to both, and its state reset in
`disable()`.

### `onToggle(boolean)` and the `enabled` flag

`/disenchantment toggle` and the navigation GUI write `enabled:` in config through `Config.setPluginEnabled` and call
`onToggle`, which only sets the static `enabled`. Event handlers check `Config.isPluginEnabled()`, not the static field.

---

## Task Management

`tasks` is an `ArrayList<Object>` so it can hold both Folia `ScheduledTask` and Bukkit `BukkitTask`;
`SchedulerUtils.cancelTask(Object)` handles both. Only the update checker is added today. Add any long-running task
here so `disable()` cancels it.

---

## Stats System (`stats/`)

`StatsManager` is a nullable singleton (`getInstance()` is `null` when `logging.operations: false`). `StatsCache` is the
in-memory read path; `StatsDatabase` is the SQLite store, written through a single-thread executor.

- **Open**: `StatsManager.init` uses `StatsDatabase.openAsync`, which returns at once; opening `stats.db` and creating the schema are the
  first task on the writer thread, never on the global region thread (a slow disk must not stall a Folia tick during enable or
  `/disenchantment reload`, issue #90). A failed open is logged once and later writes are dropped. The blocking
  `StatsDatabase(File)`/`(String)` constructors remain for tests.
- **Boot**: `StatsManager.init` loads aggregates on the DB writer thread, then applies them to the cache and registers
  `StatsListener` through `SchedulerUtils.runGlobal` (global region thread on Folia, main thread on Spigot). Never use
  `Bukkit.getScheduler()` here - it throws `UnsupportedOperationException` on Folia. Failures in the callback are logged
  at SEVERE, not swallowed. The callback is skipped if the manager was shut down/replaced (reload) in the meantime.
- **Thread safety**: `StatsCache` totals are `LongAdder`/`DoubleAdder`; maps are `ConcurrentHashMap` updated with atomic
  `merge`. `record()` is safe from any region thread; readers (PAPI, bStats, GUI) may be async. `initialize()` is
  additive.
- **Pruning**: `StatsManager.pruneAsync(days)` / `StatsDatabase.pruneOlderThan(days)` delete operation records older than
  `days` days on the writer executor (no-op for `days <= 0`). Cached totals are not adjusted until the next boot.
- **Schema**: `operations` table with indexes on `player_uuid`, `operation_type`, `timestamp`. The legacy
  `idx_enchantment_keys` index is dropped on init.
