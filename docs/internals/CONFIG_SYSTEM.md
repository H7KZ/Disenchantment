# Config and I18n System

`core/src/main/java/com/jankominek/disenchantment/config/`

The config system has three main parts: `Config.java` (typed accessors for `config.yml`), `I18n.java` (typed accessors
for locale files), and the migration system (`migration/`) that upgrades old config files.

---

## Config.java

`config/Config.java` - pure static class with no instances. All methods read from or write to `Disenchantment.config` (a
`FileConfiguration`).

### Batch Mode

```java
Config.beginBatch();
// multiple set calls
Config.commitBatch();
```

When `batchMode = true`, individual setter calls do **not** call `plugin.saveConfig()`. `commitBatch()` saves once. Used
by GUI screens that change multiple values in one click.

### `FeatureConfig` Interface

```java
public interface FeatureConfig {
    boolean isEnabled();
    List<World> getDisabledWorlds();
    boolean setDisabledWorlds(List<World> worlds);
    HashMap<String, EnchantmentStateType> getEnchantmentStates();
    boolean setEnchantmentStates(HashMap<String, EnchantmentStateType> enchantmentStates);
}
```

`Config.forFeature(AnvilFeature feature)` returns an anonymous `FeatureConfig` implementation backed by either
`Config.Disenchantment` or `Config.Shatterment`, allowing feature-agnostic code in GUI screens to pass a feature
argument.

### `invalidateCaches()`

```java
Config.invalidateCaches();
```

Nulls every cache on both `Config.Disenchantment` and `Config.Shatterment`: `ENCHANTMENT_STATES_CACHE`,
`ENCHANTMENT_CHANCES_CACHE`, `REPAIR_COSTS_CACHE` (`getEnchantmentCosts`) and `REPAIR_ECONOMY_COSTS_CACHE`
(`getEnchantmentEconomyCosts`). Called by `ConfigUtils.setupConfig()` after a reload. These values are read on every
`PrepareAnvilEvent`, so they are parsed once and cached (chances/costs as **unmodifiable** maps); the next read after
invalidation re-parses from the updated YAML.

Setters that write a cached key must null or refresh the matching cache themselves (`setEnchantmentChance` nulls it,
`setEnchantmentStates` replaces it). Anything that edits those keys without a setter (tests, `config.set`) must call
`Config.invalidateCaches()`; `DisenchantmentTestBase.setConfig` does.

`Config.isReadOnly()` / `setReadOnly(boolean)`: when true all saves are suppressed (see `ConfigUtils.setupConfig()`).

Other accessors: `Config.isUpdateCheckerEnabled()` (`update-checker`, default `true`) and
`Config.getOperationsRetentionDays()` / `Config.Logging.getOperationsRetentionDays()` (`logging.operations-retention-days`,
default `0` = keep forever, negatives read as `0`).

`Config.Grindstone` holds the grindstone settings: `isEnabled()`, `isCursesEnabled()`,
`getPrepareEventPriority()` / `getClickEventPriority()`, nested `Sound`, `Repair`, `Economy` and `Transfer`
(`isEnabled()`, `isAllowOverMax()`, `getMaxEnchantments()`, own `Repair` and `Economy`). Values are read straight from the
config on every call (no caches, so `invalidateCaches()` needs no entry).

---

## Config Inner Class Hierarchy

```
Config
├── isPluginEnabled() / setPluginEnabled(boolean)
├── getLocale() / getLocales()
├── EventPriorities (static inner class)
│   ├── getDisenchantEvent()      → EventPriority
│   ├── getDisenchantClickEvent() → EventPriority
│   ├── getShatterEvent()         → EventPriority
│   └── getShatterClickEvent()    → EventPriority
├── Logging (static inner class)
│   ├── getLevel()                → LogLevelType
│   └── isSaveReportsEnabled()    → boolean
├── SpecialAnvils (static inner class, read-only accessors, no setters/caches)
│   ├── getMode()                 → SpecialAnvilMode (unknown → ALL)
│   ├── getBlockBelow()           → Material (unknown / non-block → LAPIS_BLOCK)
│   ├── isAllowVirtualAnvils() / isDropSpecialItem() / isHintMessageEnabled()
│   ├── getItemName() / getItemLore()   → raw strings with '&' codes
│   └── isRecipeEnabled() / getRecipeShape() / getRecipeIngredients()
├── Disenchantment (static inner class)
│   ├── isEnabled() / setEnabled(boolean)
│   ├── getDisabledWorlds() / setDisabledWorlds(List<World>)
│   ├── getDisabledMaterials() / setDisabledMaterials(List<Material>)
│   ├── getEnchantmentStates() / setEnchantmentStates(HashMap<String, EnchantmentStateType>)
│   ├── Economy (static inner class)
│   │   ├── isEnabled() / setEnabled(boolean)
│   │   ├── getCost() / setCost(double)
│   │   ├── isShowCostEnabled() / setShowCostEnabled(boolean)
│   │   └── isChargeMessageEnabled() / setChargeMessageEnabled(boolean)
│   └── Anvil (static inner class)
│       ├── Sound (static inner class)
│       │   ├── isEnabled() / setEnabled(boolean)
│       │   ├── getVolume() / setVolume(double)
│       │   └── getPitch() / setPitch(double)
│       └── Repair (static inner class)
│           ├── isResetEnabled() / setResetEnabled(boolean)
│           ├── isCostEnabled() / setCostEnabled(boolean)
│           ├── getBaseCost() / setBaseCost(double)
│           ├── getCostMultiplier() / setCostMultiplier(double)
│           └── getEnchantmentCosts() → Map<String, Integer>
└── Shatterment (static inner class)
    ├── isEnabled() / setEnabled(boolean)
    ├── getDisabledWorlds() / setDisabledWorlds(List<World>)
    ├── getEnchantmentStates() / setEnchantmentStates(HashMap<String, EnchantmentStateType>)
    ├── getSplitCount()            → SplitCountRange (min, max; default 1-1)
    ├── Economy (static inner class)  [same shape as Disenchantment.Economy]
    └── Anvil (static inner class)    [same shape as Disenchantment.Anvil]
```

Two further read-only sections sit at the end of `Config`: `Config.Feedback` (`Particles`, `FailureSound`, `isNotEnoughXpMessageEnabled()`, `isPreviewLoreEnabled()`) and `Config.Erase` (`isEnabled()`, `getCatalysts()`, `isConsumeCatalyst()`, `isEraseCurses()`, the two event priorities, and `Economy` / `Anvil.Sound` / `Anvil.Repair` shaped like the disenchantment ones). They have no setters and no caches - every accessor reads the live config with a default, so a config without the section (and a migrated one) behaves like the template.

All setters return `boolean` - `true` if the persisted value equals the requested value (a sanity check). Most callers
ignore the return value.

---

## ConfigKeys Enum

`types/ConfigKeys.java` - maps symbolic names to YAML dot-paths.

Key groups:

| Prefix               | Example Keys                                                | YAML Path prefix    |
|----------------------|-------------------------------------------------------------|---------------------|
| global               | `ENABLED`, `LOCALE`, `LOCALES`                              | root                |
| `LOGGING_*`          | `LOGGING_LEVEL`, `LOGGING_SAVE_REPORTS`                     | `logging.`          |
| `EVENT_PRIORITIES_*` | `EVENT_PRIORITIES_DISENCHANT`                               | `event-priorities.` |
| `DISENCHANTMENT_*`   | `DISENCHANTMENT_ENABLED`, `DISENCHANTMENT_REPAIR_COST_BASE` | `disenchantment.`   |
| `SHATTERMENT_*`      | `SHATTERMENT_ENABLED`, `SHATTERMENT_SPLIT_COUNT`            | `shatterment.`      |
| `FEEDBACK_*`        | `FEEDBACK_PARTICLES_TYPES`, `FEEDBACK_PREVIEW_LORE`           | `feedback.`         |
| `ERASE_*`           | `ERASE_ENABLED`, `ERASE_CATALYSTS`                           | `erase.`            |

Each constant has `getKey()` returning the dot-path string.

---

## I18n.java

`config/I18n.java` - pure static class reading from `Disenchantment.localeConfig`.

### Color translation

All strings go through:

```java
private static String translateColors(String text) {
    return LegacyComponentSerializer.legacySection().serialize(
        LegacyComponentSerializer.legacyAmpersand().deserialize(text));
}
```

This converts `&c`, `&l`, etc. color codes to `§` section sign format as expected by `Player.sendMessage()`.

If `text` is null (missing translation key), returns `"> Missing translation <"`.

### Inner class hierarchy

```
I18n
├── getPrefix()
├── Messages (static inner class) — chat messages to players
│   ├── requiresPermission(), invalidArgument(), ...
│   ├── enchantmentIsEnabled(String), enchantmentIsDisabled(String), ...
│   ├── materialIsEnabled(String), materialIsDisabled(String)
│   ├── repairCostIsEnabled(), repairBaseCostIsSet(String cost), ...
│   ├── soundIsEnabled(), soundVolumeIsSet(String volume), ...
│   ├── worldNotFound(String), worldIsEnabled(String), worldIsDisabled(String)
│   └── economyCost(String), economyInsufficientFunds(String), economyCharged(String), ...
├── States (static inner class) — localized state names
│   └── enable(), keep(), delete(), disable()
├── Commands (static inner class) — command output strings
│   ├── Help.title(String page), Help.pages() → List<List<String>>
│   ├── Status.title(), Status.global(String), Status.disenchantment(String), Status.shatterment(String)
│   ├── Enchantments.Disenchantment.*, Enchantments.Shatterment.*
│   ├── Materials.*
│   ├── Repair.Disenchantment.*, Repair.Shatterment.*
│   ├── Sound.Disenchantment.*, Sound.Shatterment.*
│   ├── Worlds.Disenchantment.*, Worlds.Shatterment.*
│   └── Economy.Disenchantment.*, Economy.Shatterment.*
└── GUI (static inner class) — GUI inventory titles and item labels
    ├── back(), previous(), next()
    ├── Navigation.inventory(), Navigation.Plugin.*, Navigation.Worlds.*, ...
    ├── Worlds.inventory(), Worlds.Lore.*, Worlds.Help.*
    ├── Repair.Disenchantment.*, Repair.Shatterment.*
    ├── Enchantments.inventory(), Enchantments.Lore.*, Enchantments.Help.*
    ├── Materials.inventory(), Materials.Lore.*, Materials.Help.*
    ├── Sound.Disenchantment.*, Sound.Shatterment.*
    └── Economy.Disenchantment.*, Economy.Shatterment.*
```

### I18nKeys Enum

`types/I18nKeys.java` - maps symbolic names to locale YAML dot-paths. Same pattern as `ConfigKeys` but for locale files.
Each constant has `getKey()`.

---

## ConfigUtils

`utils/ConfigUtils.java`

### `setupConfig()` -> `boolean`

Returns `true` if the on-disk config was loaded, `false` if the bundled defaults are in use (parse failure). Callers
(`Disenchantment.enable()/reload()`) ignore the return value; they only need the side effects below.

1. `plugin.saveDefaultConfig()` - extracts `config.yml` from JAR if not present.
2. **Strict load** - `new YamlConfiguration().load(file)`. (`YamlConfiguration.loadConfiguration(File)` swallows
   parse errors into an empty config, which used to be migrated and saved over the user's file.)
   - **On `InvalidConfigurationException`/`IOException`:** log `SEVERE` with the parser message, copy the file to
     `config.yml.broken-<yyyyMMdd-HHmmss>`, **do not save**, then after `plugin.reloadConfig()` overwrite the in-memory
     config with the bundled defaults and call `Config.setReadOnly(true)`.
3. Loads the bundled `config.yml` from the JAR as `newConfig` (the template).
4. `applyAndSave`: `ConfigMigrations.apply(plugin, oldConfig, newConfig)`. If it throws, the file is left untouched.
   If `oldVersion >= newVersion` nothing is rewritten. Otherwise `config.yml` is copied to `config.yml.bak`
   (`REPLACE_EXISTING`) **before** the migrated config is saved; if the backup fails the save is skipped.
5. Calls `plugin.reloadConfig()`, `Config.setReadOnly(!loaded)`, `Config.invalidateCaches()`. Validation runs later, in
   `Disenchantment.enable()/reload()` (see [ConfigValidator](#configvalidator)).

### `validateConfigFile()` -> `String`

Strict parse of `config.yml` with no side effects; returns `null` when it is valid (or missing), otherwise the parser
message. `Reload.execute` calls it first and refuses to reload on an error, so a running server keeps its current
settings instead of dropping to defaults.

### Read-only mode (`Config.isReadOnly()`)

While `readOnly` is true, `Config.save()` and `Config.commitBatch()` skip `plugin.saveConfig()`. This guarantees
commands/GUI edits cannot overwrite a broken file. It is recomputed on every `setupConfig()`.

### `setupLocaleConfigs()`

Iterates `Config.getLocales()` (the `locales` list in config.yml). For each locale code:

- file missing -> `plugin.saveResource(...)` extracts it from the JAR;
- file present -> `mergeMissingLocaleKeys(locale, file)`: loads the user's file strictly (a parse error is logged and the
  file left alone), adds every leaf key present in the bundled `locales/<locale>.yml` but absent from the user's file,
  and saves only if something was added. User values are never changed. Locale files carry no comments, so rewriting
  them loses nothing.

`Disenchantment` loads `localeConfig` from the (now merged) file, so new keys are visible without any `I18n` change.
Keep `en.yml` and `cs.yml` key sets identical - `LocaleMergeTest.bundledLocalesDefineTheSameKeys` enforces it. A custom
locale that is not in the `locales` list is not merged.

---

## Migration System

`config/migration/`

### How it works

Config files have a `migration` integer key (e.g. `migration: 9`). When the plugin loads:

1. `ConfigMigrations.apply()` reads `oldConfig.getInt("migration", 0)` and `newConfig.getInt("migration", 0)`.
2. For each version step `i` from `oldVersion + 1` to `newVersion`, it loads `migrations/<i>.yml` from the JAR, looks up
   `migrations.get(i)`, and calls `migrate(oldConfig, configTemplate)`.
3. The migrated config is returned and saved.

### `IConfigMigration`

```java
public interface IConfigMigration {
    FileConfiguration migrate(FileConfiguration oldConfig, FileConfiguration configTemplate);
}
```

Each migration step returns the updated `FileConfiguration`. Typically it copies known keys from `oldConfig` into
`configTemplate` (which already has the new defaults) using
`ConfigUtils.copyKeys(Set<String>, oldConfig, configTemplate)`.

### Registered Migrations

| Step | Class        | Purpose                                                                 |
|------|--------------|-------------------------------------------------------------------------|
| 1    | `Migration1` | Initial migration from pre-versioned configs                            |
| 2    | `Migration2` | Adds new keys                                                           |
| 3    | `Migration3` | Adds new keys                                                           |
| 4    | `Migration4` | Adds new keys                                                           |
| 5    | `Migration5` | Adds new keys                                                           |
| 6    | `Migration6` | Adds new keys                                                           |
| 7    | `Migration7` | Adds new keys                                                           |
| 8    | `Migration8` | Adds new keys                                                           |
| 9    | `Migration9` | Adds economy keys (`disenchantment.economy.*`, `shatterment.economy.*`) |
| 10   | `Migration10` | Adds `enchantment-chances` and `anvil.repair.max-cost`                 |
| 11   | `Migration11` | Adds `cost-multiplier.luckperms` and `cooldown.*`                      |
| 12   | `Migration12` | Moves flat `disabled-worlds`/`disabled-materials` into `worlds`/`materials` `{mode, list}` |
| 13   | `Migration13` | Adds `update-checker: true`, `logging.operations-retention-days: 0`, the `feedback` section (defaults on) and the `erase` section (`enabled: false`) plus `event-priorities.erase` / `erase-click`. Copies **leaf** keys only, so the template's new defaults inside existing sections (`logging`) survive |

Each step needs both a `MigrationN` class and a full-default `migrations/N.yml` template; `ConfigMigrations.apply`
saves the template of the *last* step, so every `migrations/N.yml` must contain every key of that version. The migrated
file is only written (after a `config.yml.bak` backup) when `oldVersion < newVersion`.

---

## Total getters and validation

Every `Config` getter is **total**: it never throws and never returns a value that would break a caller, for any YAML
input. Two classes make that uniform:

| Class                      | Role                                                                                                                                                                                                                                                                                                       |
|----------------------------|------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `config/ConfigSpec.java`   | Table of every scalar option: kind (`BOOLEAN`, `DECIMAL`, `INTEGER`, `ENUM`, `STRING`), default, min/max, pattern. `resolve(raw)` returns the effective value, `problem(raw)` explains what was wrong.                                                                                                      |
| `config/ConfigValues.java` | Lenient parsers. `bool/decimal/integer/enumeration/string(ConfigKeys)` read a scalar through its spec. `parseEnchantmentStates`, `parseChances`, `parseXpCosts`, `parseEconomyCosts`, `parseGroups`, `parseMaterials`, `parseSplitCount` handle structured options; they take an optional `problems` list (getters pass `null`, the validator passes a list). |

Because the getters and the validator call the same code, a warning always describes what the plugin actually does.

Rules the parsers follow:

- Numbers: any `Number`, or a numeric string (`","` accepted as decimal separator). NaN/Infinity are rejected, results
  are clamped to the spec range. A non-number yields the default, never `0`.
- Booleans: real booleans or the strings `true`/`false` (any case); anything else yields the default.
- Enums: trimmed, `Locale.ROOT` upper-casing, `-`/space read as `_`; unknown yields the default.
- `enchantments-states`: `key:state`, `ns:key:state` (namespace dropped) or the YAML mistake `- key: state`. Entries with
  no/unknown state are skipped; keys are lower-cased. `EnchantmentStateType.getStateByName` is null-safe.
- `enchantment-chances` / `enchantment-costs`: unusable entries are **skipped** (a skipped chance means "always
  succeeds", a skipped cost means "use the formula"); keys are lower-cased, so `AnvilCostUtils` lower-cases the lookup key.
- `split-count`: number, `{min, max}` (a missing bound mirrors the other), or a string `"2-5"`/`"2..5"`/`"2 to 5"`;
  reversed ranges are swapped; clamped to 1-`MAX_SPLIT_COUNT` (255).
- Material names go through `ConfigValues.matchMaterial` (`Material.matchMaterial` plus a case-insensitive
  `minecraft:` prefix; legacy materials rejected). `disenchant:materials` uses the same method.
- `setDisabledWorlds` / `setDisabledMaterials` merge back stored names that do not currently resolve
  (`ConfigValues.keepUnresolved`), so editing a list never drops hand-written entries.
- `setVolume` / `setPitch` store the clamped value.

### ConfigValidator

`config/ConfigValidator.java` collects `ConfigIssue(path, message)` records and never modifies the file.

- `validateAndLog()` is called from `Disenchantment.enable()` and `Disenchantment.reload()` right after the plugin
  adapters are activated (so loaded worlds are visible). It logs one `Config: <path>: <message>` warning per issue plus a
  `Config: N problems found, see above.` summary, and stores the result for `getLastIssues()`.
- `validate(FileConfiguration, FileConfiguration template)` is the pure, testable core.
- Checks: every `ConfigSpec` (`spec.problem`); unknown/misspelt keys against the bundled `config.yml` (empty template
  sections such as `enchantment-chances: { }` are user-defined maps and are not recursed; "did you mean" uses edit
  distance); restriction `mode`/`list` shape; `ALLOWLIST` with an empty list (`Config.validateRestrictions()` still exists
  but nothing calls it); `erase.catalysts`
  (unknown / BOOK / air / none usable), `special-anvils.block-below` and the recipe (`SpecialAnvilRecipe.validate()`, only while
  enabled), particle lists with no resolvable name (`ParticleUtils.exists`), costs of erase and grindstone; unknown
  materials; worlds not currently loaded (only when at least one world is loaded); enchantment keys in states / chances /
  costs / groups; malformed state entries; split-count; locale file availability; webhook shape.
- Enchantment keys are checked against `Registry.ENCHANTMENT`. Plugin adapters do not expose their key lists, so a bare
  non-vanilla key gets a soft warning ("ignore if it comes from a custom enchantment plugin") and keys in another
  namespace are accepted. `foreignNamespaceKeys` remembers `ns:key:state` entries because the state parser drops the namespace.
- Single reporter: the validator is the only place a config problem is logged, so each is reported once. Feature code
  (`EraseUtils`, `ParticleUtils.resolve`, `SpecialAnvilRecipe.build`) falls back silently; add new checks here, not there.
- Exposure: `Reload` prints the problem count to the sender, `DiagnosticUtils.buildReport` adds a `Config Problems` block.
- Tests: `ConfigTotalityTest` (junk input against every getter), `ConfigValidatorTest`, `ConfigValidationWiringTest`.

---

## How to Add a New Config Key

1. Add a constant to `ConfigKeys` enum with the YAML dot-path:
   ```java
   MY_NEW_KEY("disenchantment.my-new-key"),
   ```
2. Register it in the `ConfigSpec` static block (`bool(ConfigKeys.MY_NEW_KEY, false);`, or `decimal`/`integer`/
   `enumeration`/`string` with default and range). Then add a getter (and optional setter) to the appropriate inner
   class in `Config.java` that reads through `ConfigValues` so the value is always valid:
   ```java
   public static boolean isMyNewKeyEnabled() {
       return ConfigValues.bool(ConfigKeys.MY_NEW_KEY);
   }
   ```
   Never call `config.getBoolean/getInt/getDouble` directly: they return `0`/`false` for wrong types and let NaN through.
3. Add the default value to `core/src/main/resources/config.yml`, with a comment for server owners.
4. Add a migration step so existing configs get the key (below). Migration 13 has shipped, so the next key needs step 14;
   several keys added before one release can share a step. `config.yml` and the newest `migrations/<N>.yml` must hold
   the same keys and defaults.
5. If the value can be wrong in a way the spec cannot express (unknown names, cross-key rules), add a check to
   `ConfigValidator`.
6. Document it in `docs/user/CONFIG.md`; add tests (`ConfigTotalityTest` covers specs, `ConfigValidatorTest` checks).

There is no automatic merge of missing config keys (only locale keys are merged), so a key without a migration step is
absent from existing servers' files and reads as its default.

---

## How to Add a New Migration Step

1. Create `MigrationN.java` in `config/migration/steps/` implementing `IConfigMigration`:
   ```java
   public class MigrationN implements IConfigMigration {
       @Override
       public FileConfiguration migrate(FileConfiguration oldConfig, FileConfiguration configTemplate) {
           Set<String> keys = new LinkedHashSet<>();
           for (String key : oldConfig.getKeys(true)) {
               if (!oldConfig.isConfigurationSection(key)) keys.add(key);
           }
           keys.remove("migration");
           keys.remove("locales");
           ConfigUtils.copyKeys(keys, oldConfig, configTemplate);
           return configTemplate;
       }
   }
   ```
   Copying leaf keys (as `Migration13` does) keeps the template's new defaults inside existing sections. Rename or move
   keys explicitly, as `Migration12` does.
2. Create `core/src/main/resources/migrations/N.yml`: a copy of `config.yml` at version N (every key, `migration: N`).
3. Register it in `ConfigMigrations.migrations`: `Map.entry(N, new MigrationN())`.
4. Set `migration: N` in `core/src/main/resources/config.yml`.
5. Add `MigrationNTest` next to `Migration13Test` (test `config/` package): migrate an N-1 config, check the new keys
   and the kept values.
