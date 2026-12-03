# Disenchantment Documentation

Disenchantment is a Spigot/Paper/Folia plugin that extends the vanilla anvil with two mechanics: **disenchanting**
(strip enchantments from gear onto books) and **shattering** (split multi-enchantment books into individual ones), plus
opt-in erase and grindstone modes. It supports Minecraft 1.18 through 26.x and integrates with custom enchantment plugins, Vault, and PlaceholderAPI.

This page is the index of every current document. Type follows [Diataxis](https://diataxis.fr/): tutorial (learn by
doing), how-to (solve one task), reference (look up facts), explanation (understand why). All listed documents are
current; nothing is archived.

---

## For Server Admins and Players

| Document                                           | Type      | Description                                                     |
|----------------------------------------------------|-----------|-----------------------------------------------------------------|
| [user/README.md](user/README.md)                   | index     | Overview of the user guides                                     |
| [user/GETTING_STARTED.md](user/GETTING_STARTED.md) | tutorial  | First disenchant and shatter on a fresh server                  |
| [user/INSTALLATION.md](user/INSTALLATION.md)       | how-to    | Requirements, download locations, and step-by-step server setup |
| [user/HOW_TO.md](user/HOW_TO.md)                   | how-to    | Recipes for common configuration tasks                          |
| [user/COMMANDS.md](user/COMMANDS.md)               | reference | `/disenchantment` and all subcommands                           |
| [user/CONFIG.md](user/CONFIG.md)                   | reference | Every option in `plugins/Disenchantment/config.yml`             |
| [user/PERMISSIONS.md](user/PERMISSIONS.md)         | reference | Permission nodes, their defaults, and what they control         |
| [user/FAQ.md](user/FAQ.md)                         | how-to    | Common questions and troubleshooting                            |

## For Plugin Developers (API)

| Document                                   | Type      | Description                                                         |
|--------------------------------------------|-----------|---------------------------------------------------------------------|
| [api/README.md](api/README.md)             | how-to    | Adding the dependency, declaring soft-depend, and getting started   |
| [api/EVENTS.md](api/EVENTS.md)             | reference | The Pre/Post events for disenchant, shatter, erase and grindstone   |
| [api/PLACEHOLDERS.md](api/PLACEHOLDERS.md) | reference | PlaceholderAPI placeholders registered under `%disenchantment_*%`   |

## For Contributors and Engineers

| Document                                                               | Type        | Description                                                 |
|------------------------------------------------------------------------|-------------|-------------------------------------------------------------|
| [engineering/README.md](engineering/README.md)                         | index       | Engineering docs index and repository layout                |
| [engineering/SETUP.md](engineering/SETUP.md)                           | how-to      | Developer environment: JDK, Maven, Spigot BuildTools, IDE   |
| [engineering/CONTRIBUTING.md](engineering/CONTRIBUTING.md)             | how-to      | Issues, code style, and PR process                          |
| [engineering/CONVENTIONS.md](engineering/CONVENTIONS.md)               | reference   | Comment, Javadoc, typography, naming and docs rules         |
| [engineering/TESTING.md](engineering/TESTING.md)                       | how-to      | Test structure, running tests, writing new ones             |
| [engineering/E2E.md](engineering/E2E.md)                               | reference   | Real-server e2e suite on Proofstone (`e2e/`)                |
| [engineering/ADDING_NEW_VERSION.md](engineering/ADDING_NEW_VERSION.md) | how-to      | Adding support for a new Minecraft version                  |
| [engineering/ARCHITECTURE.md](engineering/ARCHITECTURE.md)             | explanation | System design, module structure, NMS abstraction, event flow |
| [engineering/RECIPES.md](engineering/RECIPES.md)                       | how-to      | Checklists: subcommand, config option, locale message, event |
| [engineering/GLOSSARY.md](engineering/GLOSSARY.md)                     | reference   | Domain terms (shatterment, catalyst, states, cells, ...)     |

## Internals Reference

Per-subsystem detail for contributors and agents.

| Document                                                     | Type        | Description                                                         |
|--------------------------------------------------------------|-------------|---------------------------------------------------------------------|
| [internals/README.md](internals/README.md)                   | index       | Internals index and orientation                                     |
| [internals/CORE.md](internals/CORE.md)                       | reference   | Main plugin class, lifecycle, static globals, stats system          |
| [internals/COMMAND_SYSTEM.md](internals/COMMAND_SYSTEM.md)   | reference   | `CommandBuilder`, registration, and completer                       |
| [internals/CONFIG_SYSTEM.md](internals/CONFIG_SYSTEM.md)     | reference   | Config loading, `Config` class, i18n, and migrations                |
| [internals/EVENTS.md](internals/EVENTS.md)                   | explanation | How the anvil, erase, grindstone and GUI events are handled         |
| [internals/GUI_SYSTEM.md](internals/GUI_SYSTEM.md)           | reference   | `InventoryBuilder`, `ItemBuilder`, and GUI screens                  |
| [internals/NMS.md](internals/NMS.md)                         | reference   | `NMS` interface, `NMSMapper`, and `MinecraftVersion`                |
| [internals/PLUGIN_ADAPTERS.md](internals/PLUGIN_ADAPTERS.md) | reference   | Custom enchantment plugin adapters and `ISupportedPlugin`           |
| [internals/UTILS.md](internals/UTILS.md)                     | reference   | `AnvilCostUtils`, `EnchantmentUtils`, `SchedulerUtils`, and more    |

Agents start at [`../AGENTS.md`](../AGENTS.md): commands, invariants, traps and pointers into these docs.

## Store Pages and Media

Marketplace descriptions (SpigotMC, Modrinth, CurseForge, Hangar), summaries, gallery captions and an announcement
template are in [`../store/`](../store/README.md). Banner, GIFs and screenshots are in [`../assets/`](../assets).

## External Links

- [GitHub](https://github.com/H7KZ/Disenchantment)
- [SpigotMC](https://www.spigotmc.org/resources/110741)
- [Modrinth](https://modrinth.com/plugin/disenchantment)
- [bStats](https://bstats.org/plugin/bukkit/Disenchantment/19058)
