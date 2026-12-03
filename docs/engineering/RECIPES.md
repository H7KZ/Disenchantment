# Recipes

Checklists for the common changes. Each step names the file to touch; the linked doc explains the design. A change is
done when every step is done, `mvn clean verify -B --offline` passes and `python .github/scripts/check-conventions.py`
and `python .github/scripts/check-javadoc.py --strict` report nothing. Paths below are relative to `core/src/main/java/com/jankominek/disenchantment/` unless they start at
the repository root.

## Add a subcommand

Commands are subcommands of `/disenchantment` named with colons (`disenchant:worlds`). Model: `commands/impl/Maintenance.java`.
Design: [COMMAND_SYSTEM.md](../internals/COMMAND_SYSTEM.md).

1. `types/PermissionType.java`: add the node, e.g. `COMMAND_MY_THING("disenchantment.command.my-thing")`.
2. `types/PermissionGroupType.java`: add a group holding `PermissionType.COMMAND_ALL` and the new node. A sender needs
   any one node of the group.
3. `core/src/main/resources/plugin.yml`: declare the node under `permissions` (`description`, `default: op`).
4. `commands/impl/MyThing.java`: a `public static final CommandBuilder command = new CommandBuilder(name, group, args,
   requireArgs, MyThing::execute, MyThing::complete)` plus the static `execute` and `complete` methods.
5. `commands/CommandRegister.java`: `put(MyThing.command.name(), MyThing.command);`. `CommandRegister` also checks
   `disenchantment.command.use` for every subcommand except `anvil`.
6. Messages: follow [Add a locale message](#add-a-locale-message) for every string the command prints, and add the
   command to the help pages (`commands.help.pages`) in both locales.
7. User docs: `docs/user/COMMANDS.md` and `docs/user/PERMISSIONS.md`.
8. Tests: a `*CommandTest` in the test `commands/` package (see `StatsCommandTest`, `ReloadCommandTest`); cover the
   permission denial, bad arguments and the effect.

## Add a config option

Design: [CONFIG_SYSTEM.md](../internals/CONFIG_SYSTEM.md#how-to-add-a-new-config-key).

1. `types/ConfigKeys.java`: constant with the YAML dot-path.
2. `config/ConfigSpec.java`: register it with kind, default and range (scalars). Structured values get a parser in
   `config/ConfigValues.java`.
3. `config/Config.java`: getter in the matching inner class that reads through `ConfigValues` (never
   `config.getInt` and friends). Add a setter only if a command or GUI edits it; a cached value needs its cache nulled in
   `invalidateCaches()` and in the setter.
4. `core/src/main/resources/config.yml`: the key with its default and a comment for server owners.
5. Migration: migration 13 has shipped, so a new key needs step 14 (`config/migration/steps/Migration14.java`,
   `core/src/main/resources/migrations/14.yml`, registered in `ConfigMigrations`, `migration: 14` in `config.yml`).
   Keys added before the same release share one step. Missing config keys are not merged automatically.
6. `config/ConfigValidator.java`: a check if the value can be wrong in a way the spec cannot express.
7. User docs: `docs/user/CONFIG.md`.
8. Tests: `ConfigTotalityTest` picks up specs; add a validator case and a `Migration14Test`.

## Add a locale message

1. `types/I18nKeys.java`: constant with the locale dot-path.
2. `config/I18n.java`: accessor in the matching inner class, with the English text as the fallback default.
3. `core/src/main/resources/locales/en.yml` and `cs.yml`: the same key in both. `LocaleMergeTest` fails when the key
   sets differ. Existing servers receive the new key through the locale merge on startup.
4. Use `&` colour codes; `I18n` translates them.

## Add a public API event

Events live in `events/api/` and are public API: changing an existing signature breaks other plugins.

1. `Pre*Event` extends `Event`, implements `Cancellable`, carries the player, a clone of the source item and the mutable
   enchantment list. `Post*Event` is not cancellable and carries the delivered items, `xpCost` and `economyCost`.
2. Both need the static `HandlerList` (`getHandlers()` and `getHandlerList()`).
3. Fire them from the operation's settlement in `events/AnvilOperations.java` (or the grindstone code): `Pre` after every
   check and before payment, `Post` after delivery. See the settlement order in
   [ARCHITECTURE.md](ARCHITECTURE.md).
4. Docs: `docs/api/EVENTS.md`. Tests: a cancel test (nothing charged, anvil untouched) and a `Post` enrichment test (see
   `PostDisenchantEventEnrichmentTest`).

## Add an event listener

Anvil and grindstone listeners use the `EventExecutor` pattern at a configurable `EventPriority`; other listeners use
`registerEvents`. Model: `listeners/DisenchantListener.java`. Design: [EVENTS.md](../internals/EVENTS.md).

1. Listener class in `listeners/` that calls `registerEvent(...)` with the configured priority in its constructor and
   delegates to a handler in `events/`.
2. The handler body catches everything and reports through `DiagnosticUtils.throwReport(e)`.
3. Register it in **both** `Disenchantment.enable()` and `Disenchantment.reload()`; `reload()` unregisters all listeners
   first. State that the listener keeps must be cleared in `reload()` and `disable()`.
4. A new priority needs a config option (see above) under `event-priorities`.
5. Schedule through `SchedulerUtils` (Folia). Never charge the player before every abortable check has passed.

## Add a GUI screen

Follow [GUI_SYSTEM.md](../internals/GUI_SYSTEM.md#how-to-add-a-new-gui-screen): an `InventoryHolder` in `guis/impl/`,
listed in `GUIClickEvent.isPluginGui` and routed in `GUIClickEvent.handler`, a `NavigationGUI` slot with its permission
group, locale keys in both files.

## Add a plugin adapter

Follow [PLUGIN_ADAPTERS.md](../internals/PLUGIN_ADAPTERS.md#how-to-implement-a-new-plugin-adapter).

## Add a Minecraft version

Follow [ADDING_NEW_VERSION.md](ADDING_NEW_VERSION.md). Check first whether the version already resolves to the right
module; often nothing is needed.

## Any behaviour change

- Update the doc that owns the topic ([docs index](../README.md)); user-visible changes go to `docs/user/`.
- Keep `enable()`, `reload()` and `disable()` in step ([CORE.md](../internals/CORE.md)).
- If an e2e scenario covers the area, update it ([E2E.md](E2E.md)).
