# Glossary

Terms used in the code, config and docs. Code names are in backticks.

## Operations

| Term | Meaning |
|------|---------|
| Disenchant | Enchanted item in anvil slot 0, plain book in slot 1: the result is an enchanted book with the item's transferable enchantments; the item keeps the rest. Feature `AnvilFeature.DISENCHANTMENT`, config `disenchantment:`. |
| Shatter, shatterment | Enchanted book with two or more enchantments in slot 0, plain book in slot 1: the result book takes some enchantments (the split count) off the source book. Feature `AnvilFeature.SHATTERMENT`, config `shatterment:`. The code says "shatterment", commands and permissions say "shatter". |
| Split count | How many enchantments one shatter moves: a fixed number or a random `min`-`max` range (`shatterment.split-count`, `SplitCountRange`, 1 to 255). |
| Erase | Opt-in (`erase.enabled`). Enchanted item plus a catalyst: the result is the same item without its erasable enchantments, and no book. Shares worlds, materials and enchantment states with disenchant. |
| Catalyst | The slot-1 material that triggers erase (`erase.catalysts`, default `ECHO_SHARD`); one is used up per erase unless `consume-catalyst: false`. Books and air are never catalysts. |
| Grindstone extract | Opt-in (`grindstone.enabled`). One enchanted item on top, a plain book below: enchantments move onto the book. |
| Grindstone transfer | Opt-in (`grindstone.transfer.enabled`). Enchanted source on top, a different kind of item below: compatible enchantments move to the target. Two items of the same kind are a vanilla repair and are left alone. |
| Settlement | The common tail of every operation (`AnvilOperations.settle`): Pre event, build result, charge, write slots, then cooldown, Post event and feedback. A failed write is rolled back and refunded. |
| Pre / Post events | Public API events (`events/api/`). `Pre*` is cancellable and fires before the charge; `Post*` fires after delivery with `xpCost` and `economyCost`. |

## Enchantment states

Set per enchantment and feature in `enchantments-states` (`EnchantmentStateType`):

| State | Effect |
|-------|--------|
| `ENABLE` | Default. The enchantment is processed normally. |
| `KEEP` | Stays on the source item; never transferred or erased. |
| `DELETE` | Removed from the source, not transferred (destroyed). |
| `DISABLE` | Its presence blocks the whole operation. |

## Configuration and costs

| Term | Meaning |
|------|---------|
| Restriction mode | `worlds` / `materials` sections: `mode: DENYLIST` (listed entries are off) or `ALLOWLIST` (only listed entries are on). An empty allowlist disables the feature. |
| Enchantment group | Named list of keys in `enchantment-groups`, usable instead of a key in the enchantments commands. |
| Repair settings | `anvil.repair`: `reset` sets the result's prior-work (repair) cost to 0; `cost`, `base`, `multiply`, `enchantment-costs`, `max-cost` compute the XP cost. |
| Bypass too expensive | `anvil.bypass-too-expensive`: hide vanilla's "Too Expensive!" at 40+ levels; the real cost is still charged. |
| Cost multiplier | XP discount from LuckPerms meta `disenchantment_multiplier` or `disenchantment.discount.N` permissions. |
| Maintenance mode | `/disenchantment maintenance on`: blocks operations for players without `disenchantment.maintenance.bypass`. Session only, not saved. |
| Migration | Numbered config upgrade step (`config/migration/`); the config's `migration:` key is its version. Latest: 13. |
| Total getter | A `Config` getter that never throws and always returns a usable value, via `ConfigSpec` and `ConfigValues`. |

## Special anvils and Bedrock

| Term | Meaning |
|------|---------|
| Special anvil mode | `special-anvils.mode`: `ALL` (every anvil works, default), `MARKED` (only anvils placed from the special anvil item; remembered per chunk), `BLOCK_BELOW` (only anvils standing on `block-below`). Vanilla anvil use is never restricted. |
| Virtual anvil | An anvil inventory with no world position (`Player#openAnvil`, other plugins' menus); `special-anvils.allow-virtual-anvils` decides whether it works. |
| Bedrock fallback | Chest-menu anvil (`BedrockAnvilGUI`) for Bedrock players (Geyser/Floodgate), opened by `/disenchantment anvil` or sneak-click. |

## Code structure

| Term | Meaning |
|------|---------|
| NMS module | One `v1_*` Maven module per Minecraft range, each with an `NMS_<module>` class loaded by name by `NMSMapper`. |
| `MinecraftVersion` | Enum of known versions; `resolve` matches the server version numerically and picks the module. |
| `LATEST` | The fallback entry for versions newer than the table; maps to the newest module. |
| Plugin adapter | `ISupportedPlugin` implementation that reads and edits enchantments of a third-party enchantment plugin; lives in a module's `plugins` package. |
| `IPluginEnchantment` | Common handle for one enchantment, vanilla or third-party: key, level, add/remove on item and book. |
| Stats | Optional operation log (`logging.operations`) in SQLite, read through the in-memory `StatsCache`. `StatsManager.getInstance()` is `null` when off. |
| Cell | An e2e target: server software at a Minecraft version, e.g. `paper@1.21.11` ([E2E.md](E2E.md)). |
