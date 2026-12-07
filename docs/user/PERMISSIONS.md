# Permissions

All permission nodes for Disenchantment, their defaults, and what they control.

Permissions defaulting to `true` are granted to every player automatically. Permissions defaulting to `op` require the
player to be a server operator unless explicitly granted via a permission plugin such
as [LuckPerms](https://luckperms.net/).

**Group nodes.** Each `.all` node (`disenchantment.anvil.all`, `grindstone.all`, `command.all`, `gui.all`) is the parent
of the specific nodes in its section, and `disenchantment.all` is the parent of the `.all` nodes, the bypass nodes and
`command.use`. Setting a parent to `false` denies every node below it; setting a specific node to `false` denies just
that action, even though its `.all` parent is granted by default. For example, `disenchantment.anvil.disenchant: false`
blocks disenchanting while shattering keeps working.

## Table of Contents

- [Anvil Usage](#anvil-usage)
- [Grindstone Usage](#grindstone-usage)
- [Commands](#commands)
- [GUI](#gui)
- [Bypasses and Discounts](#bypasses-and-discounts)
- [Wildcard Permission](#wildcard-permission)

---

## Anvil Usage

These permissions control whether a player can use the disenchanting and book splitting features at the anvil. They
default to `true` so all players can use the core features out of the box.

| Permission                        | Description                                            | Default |
|-----------------------------------|--------------------------------------------------------|---------|
| `disenchantment.anvil.all`        | Allows disenchanting items and splitting books.        | `true`  |
| `disenchantment.anvil.disenchant` | Allows disenchanting items at the anvil.               | `true`  |
| `disenchantment.anvil.shatter`    | Allows splitting enchantments from books at the anvil. | `true`  |
| `disenchantment.anvil.erase`      | Allows erasing enchantments with a catalyst (erase mode, off by default). | `true`  |
| `disenchantment.anvil.special`    | Allows placing a special anvil. Without it the item is placed as a normal anvil (no mark). | `true`  |

> **Note:** If non-op players cannot use the anvil features, check whether a permission plugin (e.g. LuckPerms) has
> explicitly denied these nodes.
> See [FAQ.md](FAQ.md#why-cant-players-who-arent-server-operators-non-ops-use-the-plugin).

---

## Grindstone Usage

These permissions control the opt-in [grindstone features](CONFIG.md#grindstone-settings). They default to `true`, so once
a feature is enabled in the config every player can use it. Vanilla grindstone use is never affected.

| Permission                         | Description                                                              | Default |
|------------------------------------|--------------------------------------------------------------------------|---------|
| `disenchantment.grindstone.all`    | Allows both grindstone features.                                         | `true`  |
| `disenchantment.grindstone.extract`| Allows moving enchantments from an item onto a plain book.               | `true`  |
| `disenchantment.grindstone.transfer`| Allows moving enchantments from one item to another.                    | `true`  |

The cooldown, maintenance mode, world/material bypass permissions and cost discounts apply to these operations too.

---

## Commands

These permissions control access to `/disenchantment` commands. All default to `op`, except
`disenchantment.command.anvil` (`true`): the Bedrock menu has to be reachable by ordinary players, so the plugin checks
`disenchantment.command.use` itself for every other subcommand instead of in `plugin.yml`.
Operations done through the menu need the usual anvil permissions (`disenchantment.anvil.disenchant`,
`.shatter`, `.erase`).

### General

| Permission                          | Description                                                | Default |
|-------------------------------------|------------------------------------------------------------|---------|
| `disenchantment.command.use`        | Access to the base `/disenchantment` command (shows help). Required for every subcommand except `anvil`. | `op`    |
| `disenchantment.command.anvil`      | Access to `/disenchantment anvil`, the Bedrock chest-menu anvil. Works only with `bedrock.fallback-enabled`. | `true`  |
| `disenchantment.command.all`        | Access to every command.                                   | `op`    |
| `disenchantment.command.help`       | Access to the help command.                                | `op`    |
| `disenchantment.command.gui`        | Access to the GUI command.                                 | `op`    |
| `disenchantment.command.status`     | Access to the status command.                              | `op`    |
| `disenchantment.command.toggle`     | Access to the toggle command.                              | `op`    |
| `disenchantment.command.diagnostic` | Access to the diagnostic command and all its subcommands.  | `op`    |
| `disenchantment.command.reload`     | Access to the reload command.                              | `op`    |
| `disenchantment.command.give`       | Access to `/disenchantment give anvil` (special anvils).   | `op`    |

### Disenchant Configuration

| Permission                                       | Description                                               | Default |
|--------------------------------------------------|-----------------------------------------------------------|---------|
| `disenchantment.command.disenchant.enchantments` | Manage per-enchantment state overrides for disenchanting. | `op`    |
| `disenchantment.command.disenchant.worlds`       | Manage world restrictions for disenchanting.              | `op`    |
| `disenchantment.command.disenchant.materials`    | Manage material restrictions for disenchanting.           | `op`    |
| `disenchantment.command.disenchant.repair`       | Manage the XP repair cost settings for disenchanting.     | `op`    |
| `disenchantment.command.disenchant.sound`        | Manage the sound settings for disenchanting.              | `op`    |
| `disenchantment.command.disenchant.economy`      | Manage the economy cost settings for disenchanting.       | `op`    |

### Shatter Configuration

| Permission                                    | Description                                            | Default |
|-----------------------------------------------|--------------------------------------------------------|---------|
| `disenchantment.command.shatter.enchantments` | Manage per-enchantment state overrides for shattering. | `op`    |
| `disenchantment.command.shatter.worlds`       | Manage world restrictions for shattering.              | `op`    |
| `disenchantment.command.shatter.repair`       | Manage the XP repair cost settings for shattering.     | `op`    |
| `disenchantment.command.shatter.sound`        | Manage the sound settings for shattering.              | `op`    |
| `disenchantment.command.shatter.economy`      | Manage the economy cost settings for shattering.       | `op`    |

---

## GUI

These permissions control access to panels within the in-game configuration GUI (`/disenchantment gui`). All default to
`op`.

| Permission                              | Description                                    | Default |
|-----------------------------------------|------------------------------------------------|---------|
| `disenchantment.gui`                    | Open the configuration GUI.                    | `op`    |
| `disenchantment.gui.all`                | Access all panels within the GUI.              | `op`    |
| `disenchantment.gui.status`             | View and toggle the plugin status panel.       | `op`    |
| `disenchantment.gui.worlds`             | Manage world restrictions in the GUI.          | `op`    |
| `disenchantment.gui.enchantments`       | Manage per-enchantment settings in the GUI.    | `op`    |
| `disenchantment.gui.materials`          | Manage material restrictions in the GUI.       | `op`    |
| `disenchantment.gui.disenchant.repair`  | Manage disenchant repair settings in the GUI.  | `op`    |
| `disenchantment.gui.disenchant.sound`   | Manage disenchant sound settings in the GUI.   | `op`    |
| `disenchantment.gui.disenchant.economy` | Manage disenchant economy settings in the GUI. | `op`    |
| `disenchantment.gui.shatter.repair`     | Manage shatter repair settings in the GUI.     | `op`    |
| `disenchantment.gui.shatter.sound`      | Manage shatter sound settings in the GUI.      | `op`    |
| `disenchantment.gui.shatter.economy`    | Manage shatter economy settings in the GUI.    | `op`    |

---

## Bypasses and Discounts

| Permission                          | Description                                                                                   | Default |
|-------------------------------------|-----------------------------------------------------------------------------------------------|---------|
| `disenchantment.bypass.world`       | Ignore the `worlds` restriction (either mode).                                                | `op`    |
| `disenchantment.bypass.material`    | Ignore the `materials` restriction (either mode).                                             | `op`    |
| `disenchantment.cooldown.bypass`    | Ignore the operation cooldown.                                                                | `op`    |
| `disenchantment.maintenance.bypass` | Use the plugin while maintenance mode is on.                                                  | `op`    |
| `disenchantment.discount.N`         | `N` percent off the XP cost (N = 5, 10, ..., 95; the highest granted node counts). Used when `cost-multiplier.luckperms` is off or LuckPerms has no `disenchantment_multiplier` meta. | `false` |

---

## Wildcard Permission

| Permission           | Description                                     | Default |
|----------------------|-------------------------------------------------|---------|
| `disenchantment.all` | Grants every Disenchantment permission at once (except the `disenchantment.discount.N` cost discounts). | `op`    |

Use this node in LuckPerms or another permission plugin to give an admin group full access without listing individual
permissions.
