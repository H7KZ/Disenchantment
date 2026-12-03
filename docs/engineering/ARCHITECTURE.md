# Architecture

This document describes the technical design of the Disenchantment plugin. See [SETUP.md](SETUP.md) to get your
environment ready, and [ADDING_NEW_VERSION.md](ADDING_NEW_VERSION.md) for the concrete steps to extend the NMS layer.

## System overview

Disenchantment is a Spigot/Paper/Folia plugin that intercepts vanilla anvil and grindstone interactions. Operations:

- **Disenchant**: enchanted item + blank book -> the enchantments move to the book.
- **Shatter**: multi-enchantment book + blank book -> a random subset splits onto the new book.
- **Erase** (opt-in): enchanted item + catalyst -> the enchantments are destroyed, no book.
- **Grindstone extract / transfer** (opt-in): extract onto a book, or move enchantments between items.

Each hooks a prepare event (`PrepareAnvilEvent` / `PrepareGrindstoneEvent`) to compute and preview the result, and
`InventoryClickEvent` to settle it when the player takes the result. Optional layers: special anvils (only marked
anvils work), the Bedrock chest-menu fallback (`/disenchantment anvil`), economy, cooldowns, stats and PlaceholderAPI.
Version-specific operations (repair cost, enchantment registry, skull textures) sit behind the `NMS` interface so the
same core runs on every supported Minecraft version.

## Module dependency diagram

```
┌─────────────────────────────────────────────────────────────┐
│                        dist/                                │
│        (maven-shade-plugin assembles final JAR)             │
└────────────────┬────────────────────────────────────────────┘
                 │ depends on all modules
    ┌────────────┼──────────────────────────────────┐
    │            │                                  │
    ▼            ▼                                  ▼
core/        v1_18_R1/   v1_20_R4/  v1_21_R1/  v1_21_R4/  v1_21_R5/
(shared)     └──────────────────────────────────────────────┘
                      each NMS module depends on core/
```

The `core/` module is a regular Maven dependency of every `v*` module. It provides the `NMS` interface, `NMSMapper`, and
all plugin logic. Each `v*` module provides one `NMS_v*_R*.java` class and a `plugins/` package of third-party adapters.
The `dist/` module has no source of its own - it exists solely to shade all modules into a single fat JAR.

## NMS abstraction layer

### NMS interface (`core/.../nms/NMS.java`)

All version-specific operations are declared here as `default` methods that return safe no-op values. Version modules
override only the methods they need:

| Method                                                   | Purpose                                                                                 |
|----------------------------------------------------------|-----------------------------------------------------------------------------------------|
| `canItemBeEnchanted(ItemStack)`                          | Determines whether an item can hold enchantments (used to validate slot 0 in the anvil) |
| `getRegisteredEnchantments()`                            | Returns all enchantments known to this MC version, including third-party ones           |
| `getMaterials()`                                         | Returns all `Material` values for this version (registry differs between versions)      |
| `getSupportedPlugins()`                                  | Returns the list of third-party plugin adapter instances for this NMS version           |
| `getRepairCost(AnvilInventory, InventoryView)`           | Reads the current repair cost from an anvil                                             |
| `setItemRepairCost(ItemStack, int)`                      | Writes the repair cost to an item's NBT/meta data                                       |
| `setAnvilRepairCost(AnvilInventory, InventoryView, int)` | Updates the anvil GUI's displayed repair cost                                           |
| `setTexture(HeadBuilder, String)`                        | Applies a Base64 skin texture to a player head item                                     |

### NMSMapper (`core/.../nms/NMSMapper.java`)

`NMSMapper.setup()` is called once during `onEnable()`. It:

1. Calls `MinecraftVersion.getServerVersion()` to get the detected version enum entry.
2. Reads the `nmsVersion` string from that entry (e.g. `"v1_21_R5"`).
3. Reflectively loads `com.jankominek.disenchantment.nms.NMS_<nmsVersion>` via `Class.forName`.
4. Instantiates it with `getDeclaredConstructor().newInstance()` and casts to `NMS`.
5. Returns `null` if the version is unsupported, causing the plugin to disable itself.

`NMSMapper.hasNMS()` is a lighter check used during diagnostics and testing to verify the class is on the classpath.

### MinecraftVersion enum (`core/.../nms/MinecraftVersion.java`)

The enum maps every known Minecraft version string to an NMS module identifier. It is ordered most-specific first so
that substring matching on the server version string (e.g. `"git-Paper-406 (MC: 1.21.4)"`) finds `1.21.4` before it
would accidentally match `1.21`.

Each entry carries four fields:

```java
MINECRAFT_1_21_4((byte) 20, "1_21_4", "1.21.4", "v1_21_R1"),
//               ordinal    underlined  dotted    nmsModule
```

The `ordinal` (byte) enables `currentVersionOlderThan` / `currentVersionNewerThan` comparisons used in features that
need to vary behaviour by MC version without adding another NMS module.

**Version mapping table:**

| NMS Module | Minecraft Versions                                 | Java |
|------------|----------------------------------------------------|------|
| `v1_18_R1` | 1.18, 1.18.1, 1.18.2, 1.19 - 1.19.4, 1.20 - 1.20.4 | 17   |
| `v1_20_R4` | 1.20.5, 1.20.6                                     | 21   |
| `v1_21_R1` | 1.21, 1.21.1, 1.21.2, 1.21.3, 1.21.4               | 21   |
| `v1_21_R4` | 1.21.5, 1.21.6, 1.21.7                             | 21   |
| `v1_21_R5` | 1.21.8 - 1.21.11+, 26.x.x, **LATEST**              | 21   |

**LATEST fallback:** Any version not matched by a named entry is detected by the `init()` fallback logic. If the MC
minor version is >= 21, or the major version is >= 2, `LATEST` is returned. `LATEST` maps to `v1_21_R5`, so future patch
releases and the new 26.x.x numbering scheme work out of the box without a code change.

**`INCOMPATIBLE`:** Returned for versions below 1.18. `NMSMapper.setup()` returns `null` when the nmsVersion field is
`null` (as it is for `INCOMPATIBLE`), and the plugin disables itself.

## Disenchanting - end-to-end flow

### Phase 1: Preview (`PrepareAnvilEvent` -> `DisenchantEvent`)

1. `DisenchantListener` (an `EventExecutor`) receives `PrepareAnvilEvent` at the configured priority.
2. `DisenchantEvent.onEvent` delegates to the private `handler` method.
3. Guards check: plugin enabled, disenchantment feature enabled, world not disabled.
4. `AnvilEventGuards.collectEnchantments` inspects slot 0 (the item) and slot 1 (the book). It calls
   `EventUtils.Disenchantment.getDisenchantedEnchantments` to determine which enchantments are eligible, filtering by
   disabled-enchantments config and per-world rules.
5. If the enchantment list is empty, the handler exits - no result is set, allowing vanilla behaviour.
6. A permission check runs (`disenchantment.anvil.disenchant`).
7. A new `ENCHANTED_BOOK` `ItemStack` is constructed and each eligible `IPluginEnchantment` is applied to it via
   `addToBook(book)`.
8. `e.setResult(book)` sets the anvil output slot.
9. `AnvilEventGuards.applyAnvilCostAndSchedule` computes the XP cost using `AnvilCostUtils.countAnvilCost` (formula:
   `base + sum(level_n * multiply * position_multiplier)`) and writes it to the anvil via `nms.setAnvilRepairCost`.
10. If economy is configured and enabled, an action bar message shows the money cost.

### Phase 2: Execution (`InventoryClickEvent` -> `DisenchantClickEvent`)

1. `DisenchantClickListener` receives `InventoryClickEvent` at the configured priority.
2. `DisenchantClickEvent` runs the entry checks: plugin and feature enabled, world, anvil result slot
   (`AnvilEventGuards`), special anvil, maintenance, unsafe click type (only a plain left/right pickup is allowed, to
   block item duplication), pending book removal, cooldown, XP and permission.
3. `AnvilOperations.settle` does the rest, the same way for disenchant, shatter and erase:
   `PreDisenchantEvent` (cancellable) -> build every item (strip the source, chance rolls, restore levels clamped by
   the anvil) -> take the payment (economy, then XP) -> write the slots and put the book on the cursor -> cooldown ->
   `PostDisenchantEvent` (with `xpCost` and `economyCost`) -> sound and particles.
4. If writing fails after the payment, slots and cursor are restored, XP and money refunded and the click cancelled.

Details: [internals/EVENTS.md](../internals/EVENTS.md#shared-settlement-anviloperations).

## Shattering - end-to-end flow

Shattering follows the same two-phase pattern via `ShatterListener` / `ShatterEvent` (PrepareAnvilEvent) and
`ShatterClickListener` / `ShatterClickEvent` (InventoryClickEvent).

The key difference is input validation and result construction:

- Slot 0 must be an `ENCHANTED_BOOK` (not an arbitrary item).
- Slot 1 must be a regular `BOOK`.
- `EventUtils.Shatterment.getShattermentEnchantments` collects the eligible enchantments; `ShatterEvent` picks a random
  subset of `shatterment.split-count` (a number or a `min-max` range, default `1`) and never empties the source book.
  The subset is cached per player while the inputs stay the same, because `PrepareAnvilEvent` fires on every rename
  keystroke and a re-roll would make the preview flicker; `reload()` clears the cache.
- The result book gets only the selected enchantments; the source book retains the rest.
- On click, the source book's selected enchantments are removed, and the result is delivered to the cursor.
- Custom events `PreShatterEvent` and `PostShatterEvent` are fired analogously.

## Static globals pattern

The main class `Disenchantment` holds the plugin instance, the active `NMS`, the config, the locale config and the
logger in static fields, set in `onEnable()` before any other subsystem and read through static imports. This avoids
passing the plugin through every layer; the trade-off is that tests must reset the fields after each test (see
[TESTING.md](TESTING.md)). The full field list is in [internals/CORE.md](../internals/CORE.md#static-globals).

## Listener registration via EventExecutor

Listeners are not registered via the standard `@EventHandler` annotation. Instead, the `EventExecutor` pattern is used
so that the `EventPriority` can be read from config at plugin startup and applied at registration time:

```java
// In DisenchantListener constructor:
getServer().getPluginManager().registerEvent(
        PrepareAnvilEvent.class,
        listener,       // anonymous Listener placeholder
        priority,       // read from Config.EventPriorities.getDisenchantEvent()
        this,           // this class IS the EventExecutor
        plugin,
        false
);

// EventExecutor.execute() delegates to the static event class:
@Override
public void execute(Listener l, Event e) throws EventException {
    DisenchantEvent.onEvent(e);
}
```

This pattern is used for every operation listener: `DisenchantListener`, `DisenchantClickListener`, `ShatterListener`,
`ShatterClickListener`, `EraseListener`, `EraseClickListener` and `GrindstoneListener` (prepare and click). `GUIClickEvent`,
`SpecialAnvilListener`, `BedrockListener` and `AnvilSessionListener` use plain `@EventHandler` methods.

## Economy hook via ServerLoadEvent

Vault economy is hooked in a `ServerLoadEvent` handler, not in `onEnable()`:

```java
getServer().getPluginManager().registerEvents(new Listener() {
    @EventHandler
    public void onServerLoad(ServerLoadEvent event) {
        EconomyUtils.setup();
    }
}, plugin);
```

**Why:** VaultUnlocked registers its vault2->vault1 bridge service *after* all plugins have finished `onEnable()`, as
part of the server's Done startup phase. Hooking Vault in `onEnable()` (or even on a one-tick delay) would find no
economy service registered yet. `ServerLoadEvent` fires once after the server is fully done loading, by which point
VaultUnlocked's bridge is present.

## Config migration system

`config.yml` carries a `migration` number (13 today). On startup `ConfigUtils.setupConfig()` runs every step from the
user's number up to the bundled one (`ConfigMigrations`, one `IConfigMigration` per step plus a full template
`migrations/<N>.yml`), backs the old file up as `config.yml.bak` and saves the result. A step with no registered handler
is logged and skipped. Details and the add-a-key checklist: [internals/CONFIG_SYSTEM.md](../internals/CONFIG_SYSTEM.md)
and [RECIPES.md](RECIPES.md#add-a-config-option).

## Plugin adapter system

Third-party enchantment plugin support is provided per-NMS-module via the `ISupportedPlugin` / `IPluginEnchantment`
interfaces.

### ISupportedPlugin

```java
public interface ISupportedPlugin {
    String getName();                                          // plugin name as registered on server
    List<IPluginEnchantment> getItemEnchantments(ItemStack);  // reads enchantments from an item
    default List<IPluginEnchantment> getItemEnchantments(ItemStack, World) { ... }
    default void activate() {}                                // called when the adapter is activated
}
```

Each NMS module's `NMS_v*_R*.getSupportedPlugins()` returns the full list of adapters that module can support
(regardless of whether those plugins are installed).

### SupportedPluginManager

At startup, `SupportedPluginManager.activatePlugins(loadedPluginNames)` is called with the names of all currently loaded
server plugins. It cross-references these against the list from `nms.getSupportedPlugins()` and activates any that
match. Only activated adapters are consulted at runtime.

### Per-module adapter coverage

| Adapter              | v1_18_R1 | v1_20_R4 | v1_21_R1 | v1_21_R4 | v1_21_R5 |
|----------------------|----------|----------|----------|----------|----------|
| AdvancedEnchantments | yes      | yes      | yes      | yes      | yes      |
| EcoEnchants          | yes      | yes      | yes      | yes      | yes      |
| EnchantsSquared      | yes      | yes      | yes      | yes      | yes      |
| UberEnchant          | yes      | yes      | yes      | yes      | yes      |
| ExcellentEnchants    | - | - | yes      | yes      | yes      |
| Vane                 | - | - | yes      | yes      | yes      |
| Zenchantments        | - | - | yes      | yes      | yes      |

Third-party JARs are stored in each module's `libs/` directory and declared as `system`-scope Maven dependencies so they
are on the compile classpath without being published to Maven Central.

## Core package layout

`core/src/main/java/com/jankominek/disenchantment/`:

| Package           | Contents                                                                                                                     |
|-------------------|------------------------------------------------------------------------------------------------------------------------------|
| (root)            | `Disenchantment` - plugin main class, static globals, `enable`/`disable`/`reload`                                            |
| `anvils`          | Special anvils: `SpecialAnvilStore` (chunk PDC marks), `SpecialAnvilItem`, `SpecialAnvilListener`, `SpecialAnvilRecipe`        |
| `commands`        | `CommandRegister` (dispatch), `CommandCompleter`, `CommandBuilder` record, executor/completer interfaces                      |
| `commands/impl`   | One class per subcommand (`Help`, `Reload`, `DisenchantWorlds`, ...)                                                          |
| `config`          | `Config` (typed getters/setters), `ConfigSpec`, `ConfigValues`, `ConfigValidator`, `ConfigIssue`, `I18n`                      |
| `config/migration`| `ConfigMigrations`, `IConfigMigration`, `steps/Migration1..13`                                                               |
| `events`          | Handlers: `DisenchantEvent`/`DisenchantClickEvent`, `Shatter*`, `Erase*`, `Grindstone*` + `GrindstoneOps`, `GUIClickEvent`; shared `AnvilEventGuards`, `AnvilOperations`, `BedrockOperation` |
| `events/api`      | Public Pre/Post events for disenchant, shatter, erase, grindstone extract and transfer                                        |
| `guis`            | `InventoryBuilder`, `ItemBuilder`, `HeadBuilder`, `GUIComponent`, `GUIItem`                                                   |
| `guis/impl`       | Screens: `NavigationGUI`, `WorldsGUI`, `MaterialsGUI`, `EnchantmentsGUI`, `RepairGUI`, `SoundGUI`, `EconomyGUI`, `SplitCountGUI`, `StatsGUI`, `BedrockAnvilGUI` |
| `listeners`       | `EventExecutor` wrappers registered at configured priorities, plus `AnvilSessionListener`, `BedrockListener`                  |
| `nms`             | `NMS` interface, `NMSMapper`, `MinecraftVersion`                                                                             |
| `plugins`         | `ISupportedPlugin`, `IPluginEnchantment`, `SupportedPluginManager`; `placeholderapi/` expansion                              |
| `stats`           | SQLite stats: `StatsManager`, `StatsDatabase`, `StatsCache`, `StatsListener`, records                                         |
| `types`           | Enums: `ConfigKeys`, `I18nKeys`, `PermissionType`, `PermissionGroupType`, `EnchantmentStateType`, `AnvilEventType`, ...        |
| `utils`           | Cost, economy, cooldown, scheduler (Folia), diagnostics, Bedrock detection, update checker, ... (see [internals/UTILS.md](../internals/UTILS.md)) |

`core/src/main/resources/`: `plugin.yml`, `config.yml`, `locales/{en,cs}.yml`, `migrations/1..13.yml`.
