# E2E coverage map

Which user-visible behaviour the real-server suite ([E2E.md](E2E.md)) proves, and which it does not. One row per key of
`core/src/main/resources/config.yml` and per method of the `NMS` interface. Core unit tests run on `MockNMS`, whose
repair-cost writes do nothing, so a behaviour that reaches an `NMS` module is proven only by an e2e test.

Columns:

- **Documented behaviour**: from `docs/user/` (file named when not CONFIG.md). `config.yml` comment marks a key whose only
  user documentation is the bundled `config.yml` comment (a docs gap in itself).
- **NMS**: the `NMS` methods the behaviour goes through, implemented in every module (`v1_18_R1`, `v1_20_R4`, `v1_21_R1`,
  `v1_21_R4`, `v1_21_R5`); "-" = core only.
- **E2E**: the class that proves it, `partial` with what is missing, or `none`.
- **Gap**: the id in the ranked list below, or why it is not a gap.

## NMS interface

| Method | Documented behaviour | Callers | E2E | Gap |
|---|---|---|---|---|---|
| `canItemBeEnchanted` | Materials GUI lists enchantable materials (HOW_TO "Open and use the in-game GUI") | `MaterialsGUI` filter only | `NmsGuiE2E` (materials page) | - |
| `getRegisteredEnchantments` | Enchantments GUI and `disenchant:enchantments` / chances commands list every enchantment on the server (COMMANDS) | `EnchantmentsGUI`, 4 commands | `NmsGuiE2E` (enchantments page, 1.21 registry vs older) | - |
| `getMaterials` | Materials GUI and `disenchant:materials` list materials | `MaterialsGUI`, `DisenchantMaterials` | `NmsGuiE2E` (materials page) | - |
| `getSupportedPlugins` | Third-party enchantments (AdvancedEnchantments, EcoEnchants, ...) are disenchanted too (FAQ "custom enchantments") | `SupportedPluginManager` | none | G20 |
| `getRepairCost` | The XP charged is the cost shown in the anvil | disenchant/shatter/erase click | `CostFormulaE2E`, `ShatterCostE2E`, `EraseCostE2E` | - |
| `setAnvilRepairCost` | The anvil shows the formula cost | `AnvilEventGuards.applyDisplayedCost` | `CostFormulaE2E` (via the charge) | - |
| `setAnvilRepairCostBypass` | `bypass-too-expensive`: the anvil shows 1 level, the real cost is charged (config.yml comment, FAQ) | `applyDisplayedCost` | `TooExpensiveE2E`, `ShatterCostE2E`, `EraseCostE2E` | - |
| `setItemRepairCost` | `*.repair.reset` puts the work penalty back to 0 | disenchant, shatter, erase (anvil, Bedrock), grindstone extract and transfer | `RepairResetE2E`, `ShatterRepairResetE2E`, `EraseRepairResetE2E`, `GrindstoneRepairResetE2E` | - |
| `setTexture` | GUI heads show their skin (HOW_TO GUI) | `GUIComponent` heads | `NmsGuiE2E` partial (head present, no WARN; the skin is not readable: no skull profile in `ItemView`) | G10 |

## Config keys

| Key | Documented behaviour | NMS | E2E | Gap |
|---|---|---|---|---|---|
| `migration` | Do not edit | - | - | internal |
| `locales` | Do not edit | - | - | internal |
| `enabled` | Global switch for the whole plugin | - | `WorldsAndSwitchesE2E` | - |
| `update-checker` | 8-hourly SpigotMC check, logs a line when newer | - | none | G33 |
| `locale` | Message language (`en`, `cs`) | - | `AdminSettingsE2E` | - |
| `event-priorities.disenchant-click` | Listener priority vs other plugins; needs reload | - | none | G31 |
| `event-priorities.disenchant` | same | - | none | G31 |
| `event-priorities.shatter-click` | same | - | none | G31 |
| `event-priorities.shatter` | same | - | none | G31 |
| `event-priorities.erase-click` | same | - | none | G31 |
| `event-priorities.erase` | same | - | none | G31 |
| `event-priorities.grindstone` | same | - | none | G31 |
| `event-priorities.grindstone-click` | same | - | none | G31 |
| `logging.level` | NONE / INFO startup summary / DEBUG per-operation lines | - | `AdminSettingsE2E` (DEBUG traces, INFO does not) | - |
| `logging.save-reports` | Crash reports written to `logs/crash-*.txt` | - | `RefundOnWriteFailureE2E` partial (on only) | G32 |
| `logging.operations` | Record operations to `stats.db` | - | `StatsE2E` | - |
| `logging.operations-retention-days` | Old records deleted at startup | - | none | G32 |
| `logging.discord-webhook` | Crash reports POSTed | - | none | G33 |
| `disenchantment.enabled` | Feature switch | - | `RestrictionsE2E` | - |
| `disenchantment.worlds.mode` | DENYLIST / ALLOWLIST; empty ALLOWLIST blocks everywhere | - | `DisabledWorldE2E` (empty ALLOWLIST) | G23 (DENYLIST with a list) |
| `disenchantment.worlds.list` | Worlds the mode applies to | - | `WorldsAndSwitchesE2E`, `DisabledWorldE2E`, `PermissionsE2E` (bypass) | - |
| `disenchantment.materials.mode` | DENYLIST / ALLOWLIST | - | `RestrictionsE2E` | - |
| `disenchantment.materials.list` | Materials the mode applies to | - | `RestrictionsE2E` | - |
| `disenchantment.enchantments-states` | ENABLE/KEEP/DELETE/DISABLE | - | `RestrictionsE2E` | - |
| `disenchantment.enchantment-chances` | Failed roll destroys the enchantment; all fail = plain book (FAQ) | - | `DisenchantChancesE2E` | - |
| `disenchantment.cost-multiplier.luckperms` | LuckPerms meta multiplier, else `disenchantment.discount.N` nodes (config.yml comment) | - | none | G14 |
| `disenchantment.cooldown.seconds` | Minimum seconds between operations (config.yml comment, FAQ) | - | `CooldownE2E` | - |
| `disenchantment.cooldown.use-cmi` | Delegate cooldown to CMI | - | none | G34 |
| `disenchantment.cooldown.use-essentials` | Delegate cooldown to EssentialsX | - | none | G34 |
| `disenchantment.anvil.sound.enabled` | Sound on success | - | none | G27 |
| `disenchantment.anvil.sound.volume` | Sound volume | - | none | G27 |
| `disenchantment.anvil.sound.pitch` | Sound pitch | - | none | G27 |
| `disenchantment.anvil.repair.reset` | Work penalty to 0 | `setItemRepairCost` | `RepairResetE2E` | - |
| `disenchantment.anvil.repair.cost` | `false` = free | `set/getRepairCost` | `CostFormulaE2E` | - |
| `disenchantment.anvil.repair.base` | Formula base | `set/getRepairCost` | `CostFormulaE2E` | - |
| `disenchantment.anvil.repair.multiply` | Formula multiplier | `set/getRepairCost` | `CostFormulaE2E` | - |
| `disenchantment.anvil.repair.enchantment-costs` | Flat per-enchantment XP; `{xp, economy}` form also sets money | `set/getRepairCost` | `CostFormulaE2E` (xp) | G16 (economy override) |
| `disenchantment.anvil.repair.max-cost` | Cap | `set/getRepairCost` | `CostFormulaE2E` | - |
| `disenchantment.anvil.bypass-too-expensive` | Off: cost >= 40 refused (not creative); on: shows 1, charges real (FAQ) | `setAnvilRepairCostBypass`, `getRepairCost` | `TooExpensiveE2E` | - |
| `disenchantment.economy.enabled` | Charge money | - | `EconomyE2E` | - |
| `disenchantment.economy.cost` | Flat amount | - | `EconomyE2E` | - |
| `disenchantment.economy.show-cost` | Action bar cost while result pending | - | none | G28 |
| `disenchantment.economy.charge-message` | Chat confirmation after charge | - | `ChargeMessagesE2E` | - |
| `enchantment-groups` | Group names usable in the enchantments commands (config.yml comment) | - | `AdminSettingsE2E` (group state command) | - |
| `shatterment.enabled` | Feature switch | - | `RestrictionsE2E` | - |
| `shatterment.worlds.mode` | As disenchantment | - | `ShatterRulesE2E`, `WorldsAndSwitchesE2E` | - |
| `shatterment.worlds.list` | As disenchantment | - | `ShatterRulesE2E`, `WorldsAndSwitchesE2E` | - |
| `shatterment.materials.mode` | As disenchantment, checked against the book | - | `ShatterRulesE2E`, `WorldsAndSwitchesE2E` | - |
| `shatterment.materials.list` | same | - | `ShatterRulesE2E`, `WorldsAndSwitchesE2E` | - |
| `shatterment.enchantments-states` | As disenchantment | - | `ShatterRulesE2E` | - |
| `shatterment.enchantment-chances` | As disenchantment | - | `ShatterRulesE2E` | - |
| `shatterment.split-count` | Enchantments split off per shatter (1-255, range) | - | `ShatterRulesE2E` | - |
| `shatterment.anvil.sound.enabled` | Sound on success | - | none | G27 |
| `shatterment.anvil.sound.volume` | Volume | - | none | G27 |
| `shatterment.anvil.sound.pitch` | Pitch | - | none | G27 |
| `shatterment.anvil.repair.reset` | Book's work penalty to 0 | `setItemRepairCost` | `ShatterRepairResetE2E` | - |
| `shatterment.anvil.repair.cost` | `false` = free | `set/getRepairCost` | `ShatterCostE2E` | - |
| `shatterment.anvil.repair.base` | Formula base | `set/getRepairCost` | `CostFormulaE2E` | - |
| `shatterment.anvil.repair.multiply` | Formula multiplier | `set/getRepairCost` | `CostFormulaE2E` | - |
| `shatterment.anvil.repair.enchantment-costs` | Per-enchantment cost | `set/getRepairCost` | `ShatterCostE2E` | - |
| `shatterment.anvil.repair.max-cost` | Cap | `set/getRepairCost` | `ShatterCostE2E` | - |
| `shatterment.anvil.bypass-too-expensive` | As disenchantment | `setAnvilRepairCostBypass` | `ShatterCostE2E` | - |
| `shatterment.economy.enabled` | Charge money | - | `EconomyE2E` | - |
| `shatterment.economy.cost` | Flat amount | - | `EconomyE2E` | - |
| `shatterment.economy.show-cost` | Action bar | - | none | G28 |
| `shatterment.economy.charge-message` | Chat confirmation | - | none | G28 |
| `feedback.particles.enabled` | Particles on success | - | none | G27 |
| `feedback.particles.types` | Particle names, unknown skipped | - | none | G27 |
| `feedback.particles.erase-types` | Erase particles | - | none | G27 |
| `feedback.particles.count` | Per name | - | none | G27 |
| `feedback.particles.spread` | Spread | - | none | G27 |
| `feedback.particles.scope` | PLAYER / WORLD | - | none | G27 |
| `feedback.failure-sound.enabled` | Sound on refusal | - | none | G27 |
| `feedback.failure-sound.sound` | Sound key | - | none | G27 |
| `feedback.failure-sound.volume` | Volume | - | none | G27 |
| `feedback.failure-sound.pitch` | Pitch | - | none | G27 |
| `feedback.not-enough-xp-message` | "You need N levels" message | - | `ChargeMessagesE2E` | - |
| `feedback.preview-lore` | Result book lists transfer and cost in lore; removed when taken | - | `PreviewLoreE2E` | - |
| `erase.enabled` | Feature switch | - | `EraseModeE2E` | - |
| `erase.catalysts` | Accepted second-slot materials; BOOK etc. rejected | - | `EraseRulesE2E`, `EraseModeE2E` | - |
| `erase.consume-catalyst` | One catalyst used; creative too | - | `EraseModeE2E` | G15 (creative) |
| `erase.erase-curses` | Curses erased too | - | `EraseModeE2E` | - |
| `erase.anvil.sound.enabled` | Sound | - | none | G27 |
| `erase.anvil.sound.volume` | Volume | - | none | G27 |
| `erase.anvil.sound.pitch` | Pitch | - | none | G27 |
| `erase.anvil.repair.reset` | Item work penalty to 0 | `setItemRepairCost` | `EraseRepairResetE2E` | - |
| `erase.anvil.repair.cost` | XP cost on/off | `set/getRepairCost` | `EraseCostE2E` | - |
| `erase.anvil.repair.base` | Formula base | `set/getRepairCost` | `EraseCostE2E` | - |
| `erase.anvil.repair.multiply` | Formula multiplier | `set/getRepairCost` | `EraseCostE2E` | - |
| `erase.anvil.repair.enchantment-costs` | Per-enchantment | `set/getRepairCost` | `EraseCostE2E` | - |
| `erase.anvil.repair.max-cost` | Cap | `set/getRepairCost` | `EraseCostE2E` | - |
| `erase.anvil.bypass-too-expensive` | Off: 40+ refused; on: real cost | `setAnvilRepairCostBypass` | `EraseCostE2E` | - |
| `erase.economy.enabled` | Charge money | - | `EconomyMoreE2E` | - |
| `erase.economy.cost` | Amount | - | `EconomyMoreE2E` | - |
| `erase.economy.show-cost` | Action bar | - | none | G28 |
| `erase.economy.charge-message` | Chat confirmation | - | none | G28 |
| `special-anvils.mode` | ALL / MARKED / BLOCK_BELOW | - | `SpecialAnvilE2E`, `SpecialAnvilPlacementE2E` | - |
| `special-anvils.block-below` | Block under the anvil | - | `SpecialAnvilE2E` | - |
| `special-anvils.allow-virtual-anvils` | Anvils without a position count as special | - | none | G22 |
| `special-anvils.drop-special-item` | Broken special anvil drops the special item | - | `SpecialAnvilOptionsE2E` (off), `SpecialAnvilPlacementE2E` (on); both skip below 1.20.5 | - |
| `special-anvils.hint-message` | Tell the player the anvil is not special | - | `SpecialAnvilOptionsE2E` (off), `SpecialAnvilE2E` (on) | - |
| `special-anvils.item.name` | Special item name | - | `SpecialAnvilOptionsE2E` | - |
| `special-anvils.item.lore` | Special item lore | - | `SpecialAnvilOptionsE2E` | - |
| `special-anvils.recipe.enabled` | Register recipe | - | `SpecialAnvilE2E` | - |
| `special-anvils.recipe.shape` | Shape | - | `SpecialAnvilE2E` | - |
| `special-anvils.recipe.ingredients` | Ingredients, ANVIL = any damage | - | `SpecialAnvilOptionsE2E` | - |
| `grindstone.enabled` | Extract switch | - | `GrindstoneE2E` | - |
| `grindstone.curses` | false: curses stay; true: move (extract and transfer) | - | `GrindstoneRulesE2E` | - |
| `grindstone.repair.reset` | Item work penalty to 0 after extract | `setItemRepairCost` | `GrindstoneRepairResetE2E` | - |
| `grindstone.repair.cost` | XP on/off | - | `GrindstoneCostE2E` | - |
| `grindstone.repair.base` | Formula base | - | `GrindstoneCostE2E` | - |
| `grindstone.repair.multiply` | Formula multiplier | - | `GrindstoneCostE2E` | - |
| `grindstone.repair.enchantment-costs` | Per-enchantment | - | `GrindstoneCostE2E` | - |
| `grindstone.repair.max-cost` | Cap | - | `GrindstoneCostE2E` | - |
| `grindstone.sound.enabled` | `block.grindstone.use` on success | - | none | G27 |
| `grindstone.sound.volume` | Volume | - | none | G27 |
| `grindstone.sound.pitch` | Pitch | - | none | G27 |
| `grindstone.economy.enabled` | Charge money | - | `EconomyE2E` | - |
| `grindstone.economy.cost` | Amount | - | `EconomyE2E` | - |
| `grindstone.economy.show-cost` | Action bar | - | none | G28 |
| `grindstone.economy.charge-message` | Chat confirmation | - | none | G28 |
| `grindstone.transfer.enabled` | Transfer switch | - | `GrindstoneE2E` | - |
| `grindstone.transfer.allow-over-max` | Over-max levels lowered unless true | - | `GrindstoneRulesE2E` | - |
| `grindstone.transfer.max-enchantments` | Cap per transfer, highest first | - | `GrindstoneRulesE2E` | - |
| `grindstone.transfer.repair.reset` | Both items' penalty to 0 | `setItemRepairCost` | `GrindstoneRepairResetE2E` | - |
| `grindstone.transfer.repair.cost` | XP on/off | - | `GrindstoneCostE2E` | - |
| `grindstone.transfer.repair.base` | Base, default 15 | - | `GrindstoneCostE2E` | - |
| `grindstone.transfer.repair.multiply` | Multiplier | - | `GrindstoneCostE2E` | - |
| `grindstone.transfer.repair.enchantment-costs` | Per-enchantment | - | `GrindstoneCostE2E` | - |
| `grindstone.transfer.repair.max-cost` | Cap | - | `GrindstoneCostE2E` | - |
| `grindstone.transfer.economy.enabled` | Charge money | - | `EconomyMoreE2E` | - |
| `grindstone.transfer.economy.cost` | Amount | - | `EconomyMoreE2E` | - |
| `grindstone.transfer.economy.show-cost` | Action bar | - | none | G28 |
| `grindstone.transfer.economy.charge-message` | Chat confirmation | - | none | G28 |
| `bedrock.fallback-enabled` | Command opens chest menu | - | `BedrockMenuE2E` | - |
| `bedrock.allow-java-players` | true: everyone may open | - | `BedrockOptionsE2E` | - |
| `bedrock.detect` | Methods in order | - | `BedrockMenuE2E` (PREFIX), `BedrockOptionsE2E` (a list without PREFIX); FLOODGATE, GEYSER, UUID need a Bedrock client | G21 |
| `bedrock.prefixes` | Name prefixes | - | `BedrockMenuE2E` | - |
| `bedrock.open-on-sneak-click` | Sneak right-click opens the menu | - | none | G21 |

## Behaviour without a key

| Behaviour | Documented in | E2E | Gap |
|---|---|---|---|
| Creative players pay no XP and no money | FAQ "Creative mode" | `CreativeModeE2E`, `EraseCostE2E`, `TooExpensiveE2E` | - |
| A stack of more than one source item gives no result | FAQ "stack of items" | `SourceItemRulesE2E`, `EraseRulesE2E` | - |
| A tagged blank book (name, lore, PDC) is not accepted | FAQ "blank book is not accepted" | `SourceItemRulesE2E` (name, lore) | - |
| Permissions `disenchantment.anvil.*`, `grindstone.*`, `anvil.special`, `bypass.world/material` | PERMISSIONS | `PermissionsE2E` (deny nodes, world and material bypass), `DiscountE2E` (`disenchantment.discount.N`) | - |
| `/disenchantment maintenance` blocks operations, vanilla anvil use keeps working | FAQ | `WorldsAndSwitchesE2E` | - |

## Ranked gaps

Tier 1: the behaviour runs through an NMS module, so no unit test can reach it. Tier 2: money, XP or items can be lost or
duplicated. Tier 3: the rest. Within a tier, by how much a player loses when it breaks.

| Id | Tier | Gap | Oracle | Area | Status |
|---|---|---|---|---|---|
| G1 | 1 | `shatterment.anvil.repair.reset` | Vanilla combine price of the leftover book onto an item: book penalty adds to the price (RepairResetE2E pattern); control reset off | shatter | covered: `ShatterRepairResetE2E` |
| G2 | 1 | `erase.anvil.repair.reset` | Same pattern on the erased item; control off | erase | covered: `EraseRepairResetE2E` |
| G3 | 1 | `grindstone.repair.reset`, `grindstone.transfer.repair.reset` (both items) | Same pattern on the stripped item and the target; control off | grindstone | covered: `GrindstoneRepairResetE2E` |
| G4 | 1 | `*.anvil.bypass-too-expensive` (disenchant, shatter, erase) | Off: 40+ cost leaves result untakeable, no charge; on: real cost (formula literal) charged; creative excluded | economy/xp, NMS | covered: `TooExpensiveE2E`, `ShatterCostE2E`, `EraseCostE2E` |
| G5 | 1 | Erase XP cost formula (`erase.anvil.repair.*`) | Levels charged equal the doc formula literal, not the event value | erase | covered: `EraseCostE2E` |
| G6 | 1 | Shatter `repair.cost: false`, `max-cost`, `enchantment-costs` | Levels charged vs literal | shatter | covered: `ShatterCostE2E` |
| G9 | 1 | NMS `getMaterials`, `canItemBeEnchanted`, `getRegisteredEnchantments` via admin GUIs | `PlayerState.openWindow` contents: materials GUI holds enchantable items only (diamond sword yes, dirt no); enchantments GUI holds a vanilla enchantment added in that version (e.g. `breach` on 1.21+, `sharpness` everywhere) | NMS-per-version | covered: `NmsGuiE2E` (found and fixed: the Enchantments page threw on 1.18 to 1.20.4) |
| G10 | 1 | NMS `setTexture` (1.18 reflection path) | GUI opens, head item present, no WARN `Failed to set texture` in `logLines` | NMS-per-version | partial: `NmsGuiE2E` checks the head and no WARN; the skin needs a skull profile in `ItemView` (Proofstone request) |
| G20 | 1 | NMS `getSupportedPlugins` adapters | Needs third-party enchantment plugin jars (licensed); blocked | NMS-per-version | blocked: needs licensed third-party enchantment plugin jars |
| G11 | 2 | `enchantment-chances` (disenchant, shatter) at 0.0 and 1.0 | Chance 0: plain book, enchantment gone from source; 1.0 control | disenchant, shatter | covered: `DisenchantChancesE2E`, `ShatterRulesE2E` |
| G12 | 2 | `shatterment.split-count` | Count N moves exactly N enchantments; control 1 | shatter | covered: `ShatterRulesE2E` |
| G13 | 2 | `disenchantment.cooldown.seconds` | Second take within window refused, no charge; after window works | restrictions | covered: `CooldownE2E` (found and fixed: the wait message was never sent) |
| G15 | 2 | Creative: no XP, no money; erase catalyst still consumed | Levels and balance unchanged in creative; survival control charged | economy | covered: `CreativeModeE2E`, `EraseCostE2E` |
| G16 | 2 | Economy for erase and grindstone transfer; per-enchantment economy override | Balance moves by the documented amount; off control | economy | covered: `EconomyMoreE2E` |
| G7 | 2 | Grindstone cost formula (`grindstone.repair.*`, transfer base 15) | Levels charged equal doc literal | grindstone | covered: `GrindstoneCostE2E` |
| G8 | 2 | Stacked source and tagged blank book rejected | No result, nothing consumed; plain single item control | restrictions | covered: `SourceItemRulesE2E`, `EraseRulesE2E` (PDC tag not: `give` cannot set PDC) |
| G17 | 2 | `shatterment.enchantments-states` KEEP/DELETE/DISABLE | As RestrictionsE2E, on shatter | shatter | covered: `ShatterRulesE2E` |
| G18 | 2 | `feedback.preview-lore` on/off; delivered book has no preview lore | Result-slot lore present / absent; delivered book lore empty either way | disenchant | covered: `PreviewLoreE2E` |
| G19 | 2 | `grindstone.curses`, `transfer.allow-over-max`, `transfer.max-enchantments` | Enchantments on result vs source | grindstone | covered: `GrindstoneRulesE2E` |
| G23 | 3 | World DENYLIST with a list; shatter worlds and materials | No result in listed world / material; control | restrictions | covered: `WorldsAndSwitchesE2E`, `ShatterRulesE2E` |
| G24 | 3 | Permissions (deny nodes), `erase.catalysts` rejects BOOK | Needs a permission attachment (hooks plugin); no result when denied | restrictions | covered: `PermissionsE2E` (found and fixed: a denied node was ignored and a denied take still completed), `EraseRulesE2E` |
| G25 | 3 | `enabled: false`, maintenance mode | No result, vanilla anvil use still works | restrictions | covered: `WorldsAndSwitchesE2E` |
| G22 | 3 | `allow-virtual-anvils`, `drop-special-item: false`, `hint-message: false` | Hooks opens a virtual anvil; dropped item plain; no hint message | special anvils | partial: `SpecialAnvilOptionsE2E` (drop, hint, permission); `allow-virtual-anvils` blocked: no Proofstone API opens a virtual anvil |
| G21 | 3 | Bedrock `allow-java-players`, `UUID` detect, sneak-click | `openWindow` present / absent | special anvils | partial: `BedrockOptionsE2E` (allow-java-players, detect list); sneak-click blocked: no client sneak; FLOODGATE/GEYSER/UUID need a Bedrock client |
| G26 | 3 | Custom special-anvil name, lore, recipe ingredients | Given item name/lore equal the configured text | special anvils | covered: `SpecialAnvilOptionsE2E` |
| G28 | 3 | Messages: `not-enough-xp-message`, `charge-message`, `show-cost` (action bar) | `client.awaitMessage`; action bar needs a Proofstone API | economy | partial: `ChargeMessagesE2E` (disenchant charge message, not-enough-xp); shatter, erase and grindstone charge messages open; `show-cost` blocked: no action-bar reader |
| G14 | 3 | `cost-multiplier` discount nodes, LuckPerms | Needs permissions (as G24); LuckPerms part blocked | economy | covered: `DiscountE2E` (discount nodes); LuckPerms blocked: needs the LuckPerms jar |
| G29 | 3 | `enchantment-groups` via command | Effect of the command on a later disenchant (replies are best effort) | restrictions | covered: `AdminSettingsE2E` |
| G30 | 3 | `locale: cs` | A refusal message in Czech | restrictions | covered: `AdminSettingsE2E` |
| G31 | 3 | `event-priorities.*` | Hooks plugin listener at a fixed priority sees the result or not | restrictions | open: needs a hooks listener whose priority a test can set, and a reload per priority |
| G32 | 3 | `logging.level` DEBUG/NONE, `save-reports: false`, retention | `logLines` contents | restrictions | partial: `AdminSettingsE2E` (DEBUG vs INFO); `save-reports: false` and retention open |
| G27 | 3 | Sounds and particles | Needs a Proofstone sound/particle packet API; blocked | - | blocked: needs a Proofstone sound and particle packet reader |
| G33 | 3 | Update checker, Discord webhook | An HTTP double the plugin can reach | admin | blocked: `update-checker` and `logging.discord-webhook` need a network double |
| G34 | 3 | CMI and EssentialsX cooldown delegation | The delegate cooldown applies | restrictions | blocked: `cooldown.use-cmi` and `use-essentials` need the CMI and EssentialsX jars |
