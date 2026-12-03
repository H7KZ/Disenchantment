# Plugin Adapter System

`core/src/main/java/com/jankominek/disenchantment/plugins/`

The adapter system allows Disenchantment to read and manipulate enchantments added by third-party enchantment plugins.
Each supported plugin gets an adapter class in the `plugins` package (`<module>/src/main/java/plugins/`) of each NMS
module that supports it.

---

## `ISupportedPlugin`

`plugins/ISupportedPlugin.java`

```java
public interface ISupportedPlugin {

    String getName();
    // The plugin name exactly as registered on the server (matches Bukkit.getPluginManager().getPlugin(name)).
    // Used by SupportedPluginManager to detect if the plugin is installed.

    default List<IPluginEnchantment> getItemEnchantments(ItemStack item, World world) {
        return getItemEnchantments(item);
    }
    // Returns all enchantments from this plugin present on the item.
    // World parameter available for plugins that have per-world enchantment registries.
    // Defaults to calling the world-less overload.

    List<IPluginEnchantment> getItemEnchantments(ItemStack item);
    // World-less overload. Must be implemented.

    default void activate() {}
    // Called once when the adapter is activated at startup.
    // Use for any one-time initialization (caching API references, etc.).
}
```

---

## `IPluginEnchantment`

`plugins/IPluginEnchantment.java`

The common wrapper for a single enchantment instance, regardless of whether it comes from vanilla Bukkit or a
third-party plugin.

```java
public interface IPluginEnchantment {

    String getKey();
    // Unique enchantment key. For vanilla: the lower-case key without namespace (e.g. "mending").
    // For third-party: the plugin-specific ID or key.
    // Used as the map key in enchantment state lookups and deduplication.

    int getLevel();
    // Enchantment level as stored on the item.

    default ItemStack addToBook(ItemStack book) { return addToItem(book); }
    // Applies this enchantment to an enchanted book (for the disenchant result).
    // Default delegates to addToItem().

    default ItemStack removeFromBook(ItemStack book) { return removeFromItem(book); }
    // Removes this enchantment from a book.
    // Default delegates to removeFromItem().

    default ItemStack addToItem(ItemStack item) { return item; }
    // Adds this enchantment to an arbitrary item.
    // Must be overridden by adapters — the default is a no-op.

    default ItemStack removeFromItem(ItemStack item) { return item; }
    // Removes this enchantment from an arbitrary item.
    // Must be overridden by adapters — the default is a no-op.
}
```

For vanilla enchantments, `EnchantmentUtils` creates `IPluginEnchantment` wrappers that call standard Bukkit
`EnchantmentStorageMeta.addStoredEnchant()` / `removeStoredEnchant()` for books, and `ItemMeta.addEnchant()` /
`removeEnchant()` for regular items.

---

## `SupportedPluginManager`

`plugins/SupportedPluginManager.java`

Manages the lifecycle of all adapters. Holds a static `List<ISupportedPlugin> activatedPlugins`.

### Key methods

```java
public static void activatePlugins(List<String> plugins)
```

Called once during `Disenchantment.enable()` with the names of all currently loaded plugins.

- Gets the supported list from `nms.getSupportedPlugins()`.
- For each name in `plugins`, looks up a matching adapter by `getSupportedPluginByName(name)`.
- If found, adds to `activatedPlugins` and calls `adapter.activate()`.

```java
public static List<ISupportedPlugin> getAllActivatedPlugins()
```

Returns the list of adapters whose server-side plugin is installed and running.

```java
public static List<ISupportedPlugin> getAllSupportedPlugins()
```

Returns all adapters available in the current NMS module (from `nms.getSupportedPlugins()`), regardless of whether they
are installed.

```java
public static void deactivateAllPlugins()
```

Clears `activatedPlugins`. Called during `disable()`.

### How adapters are used in event handlers

`AnvilEventGuards.collectEnchantments()` always collects from both sources, in this order:

- First, the vanilla collector (uses `EnchantmentUtils.getItemEnchantments()`) seeds every key it finds.
- Then, for each activated adapter (`SupportedPluginManager.getAllActivatedPlugins()`), the plugin-specific collector
  overlays the adapter's own enchantments.

The vanilla collector runs unconditionally - even when adapters are active - because a namespace-scoped adapter (e.g.
Vane) reports only its own enchantments and returns an empty list for a normal item's `minecraft:*` enchantments. Gating
the vanilla collector on "no adapters active" would drop those enchantments whenever such an adapter is present.

Deduplication is by key: vanilla seeds each key first (`putIfAbsent`), then plugin adapters overlay on collision
(`put`), so an adapter that owns a key keeps its custom add-to-book/lore handling while vanilla supplies the keys no
adapter claims. This prevents double-charging when both a vanilla wrapper and a plugin wrapper claim the same key.

The click-side removal paths (`DisenchantClickEvent`, `ShatterClickEvent`) mirror this: they always strip the result
book's vanilla stored enchantments from the source item **and** let each active adapter strip its own keys; otherwise a
namespace-scoped adapter would leave vanilla enchantments on the source (an item dupe).

---

## Supported Plugins Per NMS Module

| Plugin               | v1_18_R1 | v1_20_R4 | v1_21_R1 | v1_21_R4 | v1_21_R5 |
|----------------------|----------|----------|----------|----------|----------|
| AdvancedEnchantments | Yes      | Yes      | Yes      | Yes      | Yes      |
| EcoEnchants          | Yes      | Yes      | Yes      | Yes      | Yes      |
| EnchantsSquared      | Yes      | Yes      | Yes      | Yes      | Yes      |
| UberEnchant          | Yes      | Yes      | Yes      | Yes      | Yes      |
| ExcellentEnchants    | No       | No       | Yes      | Yes      | Yes      |
| Vane                 | No       | No       | Yes      | Yes      | Yes      |
| Zenchantments        | No       | No       | Yes      | Yes      | Yes      |

**Note on EcoEnchants:** compiled against `com.willfp:eco` from Maven (no JAR in `libs/`); standard EcoEnchants
releases work.

---

## Adapter Class Naming Convention

Each adapter is `<Plugin>_<module>` in the module's top-level `plugins` package:

```
v1_21_R1/src/main/java/plugins/
    AdvancedEnchantments_v1_21_R1.java
    EcoEnchants_v1_21_R1.java
    EnchantsSquared_v1_21_R1.java
    ExcellentEnchants_v1_21_R1.java
    UberEnchant_v1_21_R1.java
    Vane_v1_21_R1.java
    Zenchantments_v1_21_R1.java
```

`NMS_<module>.getSupportedPlugins()` instantiates them as `new plugins.AdvancedEnchantments_v1_21_R1()`.

---

## Third-Party JARs

Each module that supports a plugin must have the plugin's JAR in `<module>/libs/`:

```
v1_21_R1/libs/
    AdvancedEnchantments-9.21.1.jar
    EnchantsSquared-2.5.16.jar
    ...
```

These are declared as `system`-scope Maven dependencies in the module's `pom.xml`:

```xml
<dependency>
    <groupId>net.advancedplugins</groupId>
    <artifactId>ae</artifactId>
    <version>9.21.1</version>
    <scope>system</scope>
    <systemPath>${pom.basedir}/libs/AdvancedEnchantments-9.21.1.jar</systemPath>
</dependency>
```

System-scope dependencies are included at compile time but **not** bundled in the output JAR - they are only present on
the server as separate plugins.

---

## PlaceholderAPI Integration

`plugins/placeholderapi/DisenchantmentPlaceholderExpansion.java`

Registered in `Disenchantment.enable()` if PlaceholderAPI is detected:

```java
if (Bukkit.getPluginManager().getPlugin("PlaceholderAPI") != null) {
    new DisenchantmentPlaceholderExpansion().register();
}
```

Extends PAPI's `PlaceholderExpansion`. Provides plugin-specific placeholders (e.g. for use in scoreboards or chat
formatting plugins).

---

## How to Implement a New Plugin Adapter

1. Obtain the plugin's JAR. Place it in `<target-module>/libs/<PluginName>.jar`.

2. Add a system-scope Maven dependency in `<target-module>/pom.xml`.

3. Create the adapter class in `<target-module>/src/main/java/plugins/`:
   ```java
   package plugins;

   public class MyPlugin_v1_21_R1 implements ISupportedPlugin {

       @Override
       public String getName() {
           return "MyPlugin";  // exact plugin name as registered with Bukkit
       }

       @Override
       public List<IPluginEnchantment> getItemEnchantments(ItemStack item) {
           List<IPluginEnchantment> result = new ArrayList<>();
           // Use MyPlugin's API to get enchantments from the item
           for (MyPluginEnchantment enc : MyPluginAPI.getEnchantments(item)) {
               result.add(new IPluginEnchantment() {
                   public String getKey() { return enc.getId(); }
                   public int getLevel() { return enc.getLevel(); }
                   public ItemStack addToItem(ItemStack item) {
                       return MyPluginAPI.addEnchantment(item, enc);
                   }
                   public ItemStack removeFromItem(ItemStack item) {
                       return MyPluginAPI.removeEnchantment(item, enc);
                   }
               });
           }
           return result;
       }
   }
   ```

4. Register the adapter in the target NMS module's `getSupportedPlugins()`:
   ```java
   // In NMS_v1_21_R1.getSupportedPlugins():
   add(new plugins.MyPlugin_v1_21_R1());
   ```

5. If you need to support all NMS modules, repeat steps 1-4 for each module. The adapter class can often be identical;
   only the JAR reference and class name suffix change. Put adapters that need newer APIs only in the modules that
   have them (ExcellentEnchants, Vane and Zenchantments are `v1_21_*` only).

6. Add the plugin name to `softdepend` in `core/src/main/resources/plugin.yml`, so Bukkit loads it first.

7. Build and start a server with the plugin installed. The startup log lists active adapters
   (`Plugin adapters active: MyPlugin`); `logging.level: DEBUG` traces activation (`ADAPTER`).

8. Add the plugin to the user docs (`docs/user/FAQ.md`, README support list) and, if possible, an e2e scenario.

A plugin that rewrites anvil slots a tick later (as EnchantsSquared does) is already covered: the blank-book removal in
`AnvilEventGuards.scheduleSecondItemRemoval()` waits 2 ticks.
