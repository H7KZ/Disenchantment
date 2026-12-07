# NMS Abstraction System

`core/src/main/java/com/jankominek/disenchantment/nms/`

The NMS (Net Minecraft Server) layer isolates all version-specific Minecraft internals behind a single interface. This
allows the plugin core to compile against Spigot API only, with each NMS module compiled against the specific server
version it targets.

---

## `NMS` Interface

`nms/NMS.java`

All methods have default no-op implementations (returning empty lists, `0`, or the builder unchanged). This means
partial NMS implementations compile without errors - useful if a specific method is not needed for a version.

```java
public interface NMS {

    default boolean canItemBeEnchanted(ItemStack item)
    // Returns true if the item can receive enchantments.
    // Used to validate the source item before collecting enchantments.
    // v1_21_R1 checks BINDING_CURSE, UNBREAKING, and MENDING canEnchantItem().

    default List<Enchantment> getRegisteredEnchantments()
    // Returns all enchantments known to the server, including third-party ones
    // (via Bukkit Registry.ENCHANTMENT or Enchantment.values() depending on version).
    // Used by EnchantmentsGUI to populate the enchantment list.

    default List<Material> getMaterials()
    // Returns all Material values available in this version.
    // Used by MaterialsGUI to populate the materials list.

    default List<ISupportedPlugin> getSupportedPlugins()
    // Returns adapters for all third-party enchantment plugins supported in this NMS module.
    // Instantiates adapter classes from the module's plugins/ package.

    default int getRepairCost(AnvilInventory anvilInventory, InventoryView inventoryView)
    // Reads the current anvil repair cost.
    // Pre-1.21: reads from AnvilInventory directly.
    // 1.21+: casts InventoryView to AnvilView and calls getRepairCost().

    default void setItemRepairCost(ItemStack item, int repairCost)
    // Sets the repair cost on an individual item.
    // Every module: casts ItemMeta to Repairable and calls setRepairCost().

    default void setAnvilRepairCost(AnvilInventory anvilInventory, InventoryView inventoryView, int repairCost)
    // Sets the cost displayed in the anvil UI.
    // Pre-1.21: AnvilInventory.setRepairCost().
    // 1.21+: casts InventoryView to AnvilView and calls setRepairCost().

    default HeadBuilder setTexture(HeadBuilder headBuilder, String texture)
    // Applies a Base64-encoded skin texture to a HeadBuilder for player head GUI items.
    // Implementation varies per version due to Profile API changes.
    // Returns the modified headBuilder.
}
```

---

## `NMSMapper`

`nms/NMSMapper.java`

### `NMS setup()`

1. Calls `MinecraftVersion.getServerVersion()` to get the detected version enum constant.
2. Calls `version.getNmsVersion()` - returns a string like `"v1_21_R1"` or `null` for INCOMPATIBLE.
3. If null, logs and returns null. Caller (`Disenchantment.enable()`) will disable the plugin.
4. Constructs class name: `"com.jankominek.disenchantment.nms.NMS_" + nmsVersion`.
5. Loads with `Class.forName(className)` - this resolves at runtime from the shaded JAR which contains all NMS modules.
6. Verifies `NMS.class.isAssignableFrom(clazz)`.
7. Instantiates with `clazz.getDeclaredConstructor().newInstance()` and returns the `NMS` instance.
8. Any exception logs the error and returns null.

### `boolean hasNMS()`

Same class resolution without instantiation. Used by `DiagnosticUtils` to include NMS status in reports.

---

## `MinecraftVersion` Enum

`nms/MinecraftVersion.java`

Maps every supported Minecraft release to its NMS module.

### Enum constants (selected)

| Constant            | Byte value | versionDotted | nmsVersion |
|---------------------|------------|---------------|------------|
| `LATEST`            | 127        | null          | `v1_21_R5` |
| `MINECRAFT_26_1_3`  | 29         | `26.1.3`      | `v1_21_R5` |
| `MINECRAFT_26_1_2`  | 28         | `26.1.2`      | `v1_21_R5` |
| `MINECRAFT_26_1_1`  | 27         | `26.1.1`      | `v1_21_R5` |
| `MINECRAFT_26_1`    | 26         | `26.1`        | `v1_21_R5` |
| `MINECRAFT_1_21_11` | 25         | `1.21.11`     | `v1_21_R5` |
| `MINECRAFT_1_21_10` | 25         | `1.21.10`     | `v1_21_R5` |
| `MINECRAFT_1_21_9`  | 25         | `1.21.9`      | `v1_21_R5` |
| `MINECRAFT_1_21_8`  | 24         | `1.21.8`      | `v1_21_R5` |
| `MINECRAFT_1_21_7`  | 23         | `1.21.7`      | `v1_21_R4` |
| `MINECRAFT_1_21_6`  | 22         | `1.21.6`      | `v1_21_R4` |
| `MINECRAFT_1_21_5`  | 21         | `1.21.5`      | `v1_21_R4` |
| `MINECRAFT_1_21_4`  | 20         | `1.21.4`      | `v1_21_R1` |
| `MINECRAFT_1_21_3`  | 19         | `1.21.3`      | `v1_21_R1` |
| `MINECRAFT_1_21_2`  | 18         | `1.21.2`      | `v1_21_R1` |
| `MINECRAFT_1_21_1`  | 17         | `1.21.1`      | `v1_21_R1` |
| `MINECRAFT_1_21`    | 16         | `1.21`        | `v1_21_R1` |
| `MINECRAFT_1_20_6`  | 15         | `1.20.6`      | `v1_20_R4` |
| `MINECRAFT_1_20_5`  | 14         | `1.20.5`      | `v1_20_R4` |
| `MINECRAFT_1_20_4`  | 13         | `1.20.4`      | `v1_18_R1` |
| `MINECRAFT_1_20_3`  | 12         | `1.20.3`      | `v1_18_R1` |
| ...                 | ...        | ...           | `v1_18_R1` |
| `MINECRAFT_1_18`    | 1          | `1.18`        | `v1_18_R1` |
| `INCOMPATIBLE`      | -1         | null          | null       |

The `value` (byte) field is used only for `currentVersionAtMost()` / `currentVersionAtLeast()` comparisons.

### Version Detection (`resolve()`)

Detection reads the numeric version from the `(MC: x.y[.z])` token of `Server#getVersion()` (falling back to the
leading `x.y[.z]` of `getBukkitVersion()`, then of `getVersion()`), and compares it numerically with every entry's
dotted version; enum order does not matter.

1. An exact match returns that entry.
2. Newer than every known entry -> `LATEST` (the newest module).
3. A patch release missing from the table (e.g. 1.21.12) gets the newest known entry of its `major.minor` line, so it
   uses that line's module. An unknown line at 1.21 or later -> `LATEST`.
4. No version can be parsed, or older than every entry (below 1.18) -> `INCOMPATIBLE` (`nmsVersion` is `null`, so
   `NMSMapper.setup()` returns `null` and the plugin disables itself).

The byte `value` exists only for `currentVersionAtMost()` / `currentVersionAtLeast()`. Values must not decrease
from older to newer releases; releases the code never needs to tell apart may share one (1.21.9 to 1.21.11 share 25).
Both comparisons are inclusive (`<=` / `>=`). Tests: `MinecraftVersionDetectionTest`, `MinecraftVersionTest`.

### Utility Methods

```java
public static boolean currentVersionAtMost(MinecraftVersion version)
// Returns true if serverVersion.value <= version.value.
// Returns false if serverVersion is INCOMPATIBLE.

public static boolean currentVersionAtLeast(MinecraftVersion version)
// Returns true if serverVersion.value >= version.value.
// Returns false if serverVersion is INCOMPATIBLE.

public static MinecraftVersion getServerVersion()
// Returns the cached serverVersion detected at class-load.

public String getVersionString()
// Returns the underscore form, e.g. "1_21_4", or null for LATEST/INCOMPATIBLE.

public String getNmsVersion()
// Returns the NMS module identifier, e.g. "v1_21_R1", or null for INCOMPATIBLE.
```

---

## Per-Module Differences

### `v1_18_R1` - Minecraft 1.18 to 1.20.4

- `setItemRepairCost()` uses the `Repairable` meta; `setAnvilRepairCost()` uses `AnvilInventory.setRepairCost()`.
- `getRegisteredEnchantments()` uses `Enchantment.values()`, copied into a mutable list.
- `setTexture()` calls the `PlayerProfile` API (servers have it from 1.18.1) reflectively, as the module compiles against
  1.18; only a 1.18.0 server falls back to writing CraftMetaSkull's `profile` field. The field write leaves the serialized
  profile stale, which 1.20.2+ logs as "Found inconsistent skull meta" on every head (`NmsGuiE2E` checks the Worlds page logs no WARN).
- Supported plugins: AdvancedEnchantments, EcoEnchants, EnchantsSquared, UberEnchant.

### `v1_20_R4` - Minecraft 1.20.5 to 1.20.6

- Same repair-cost approach as v1_18_R1.
- `setTexture()` uses `getServer().createPlayerProfile()` + `PlayerTextures.setSkin(URL)`, as v1_21_R1.
- Intermediate version that handles the 1.20.5 data component system changes.
- Supported plugins: AdvancedEnchantments, EcoEnchants, EnchantsSquared, UberEnchant.

### `v1_21_R1` - Minecraft 1.21 to 1.21.4

- `setItemRepairCost()` casts `ItemMeta` to `Repairable` and calls `setRepairCost()`.
- `setAnvilRepairCost()` casts `InventoryView` to `AnvilView` (new Paper/Bukkit interface in 1.21).
- `getRepairCost()` also uses `AnvilView.getRepairCost()`.
- `setTexture()` uses `getServer().createPlayerProfile()` + `PlayerTextures.setSkin(URL)`.
- `getRegisteredEnchantments()` uses `Registry.ENCHANTMENT.stream()`.
- `getMaterials()` uses `Registry.MATERIAL.stream()`.
- Supported plugins: AdvancedEnchantments, EcoEnchants, EnchantsSquared, ExcellentEnchants, UberEnchant, Vane,
  Zenchantments.

### `v1_21_R4` - Minecraft 1.21.5 to 1.21.7

- Same Bukkit API approach as v1_21_R1.
- Handles changes in 1.21.5 (data component API evolution).
- Supported plugins: AdvancedEnchantments, EcoEnchants, EnchantsSquared, ExcellentEnchants, UberEnchant, Vane,
  Zenchantments.

### `v1_21_R5` - Minecraft 1.21.8+ and LATEST fallback

- Same Bukkit API approach as v1_21_R1.
- This module is also used for the `LATEST` fallback enum, covering unknown future versions ≥ 1.21.8 and major version ≥
  2 (e.g. 26.x.x).
- Supported plugins: same as v1_21_R1/v1_21_R4.

---

## How NMS Modules Are Loaded

All NMS modules are shaded into the single output JAR by the `dist/` Maven module using `maven-shade-plugin`. At
runtime, `Class.forName("com.jankominek.disenchantment.nms.NMS_v1_21_R1")` succeeds because the class is present in the
shaded JAR.

Each NMS module has its own `src/main/java/com/jankominek/disenchantment/nms/NMS_v*.java` file plus a `plugins/`
sub-package for its adapters. All share the same package namespace `com.jankominek.disenchantment.nms` - they coexist in
the shaded JAR without conflicts because they have different class names.

See [PLUGIN_ADAPTERS.md](PLUGIN_ADAPTERS.md) for the adapter classes in each module's `plugins/` package.
