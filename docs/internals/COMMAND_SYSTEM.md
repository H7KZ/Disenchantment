# Command System

`core/src/main/java/com/jankominek/disenchantment/commands/`

The plugin uses a single root command `disenchantment` (alias `disenchant`) that routes to subcommand handlers via
`CommandRegister`. Each subcommand is declared as a `CommandBuilder` record in its own class inside `impl/`.

---

## Key Classes

### `CommandRegister`

`commands/CommandRegister.java` - implements `CommandExecutor`.

Holds a static `Map<String, CommandBuilder> commands` keyed by `CommandBuilder.name()`. `onCommand()`:

1. Takes `args[0]` lower-cased, or `"help"` when there are no arguments.
2. Checks the base permission `disenchantment.command.use` (`PermissionType.COMMAND_USE`) for every subcommand except
   `anvil`, which Bedrock players without op must be able to run. plugin.yml has no command-level permission for this
   reason.
3. Looks the name up in the map; an unknown name falls back to `help`.
4. Calls `command.execute(sender, args)`; any exception goes to `DiagnosticUtils.throwReport(e)`.

Registered subcommands. Names of the per-feature commands use a colon (`disenchant:worlds`), not a hyphen.

| Name                      | Class                    | Permission group                  |
|---------------------------|--------------------------|-----------------------------------|
| `help`                    | `Help`                   | `COMMAND_HELP`                    |
| `gui`                     | `GUI`                    | `COMMAND_GUI`                     |
| `status`                  | `Status`                 | `COMMAND_STATUS`                  |
| `toggle`                  | `Toggle`                 | `COMMAND_TOGGLE`                  |
| `reload`                  | `Reload`                 | `COMMAND_RELOAD`                  |
| `diagnostic`              | `Diagnostic`             | `COMMAND_DIAGNOSTIC`              |
| `debug`                   | `Debug`                  | `COMMAND_DEBUG`                   |
| `stats`                   | `Stats`                  | `COMMAND_STATS`                   |
| `maintenance`             | `Maintenance`            | `COMMAND_MAINTENANCE`             |
| `give`                    | `Give`                   | `COMMAND_GIVE`                    |
| `anvil`                   | `Anvil`                  | `COMMAND_ANVIL` (default `true`)  |
| `disenchant:enchantments` | `DisenchantEnchantments` | `COMMAND_DISENCHANT_ENCHANTMENTS` |
| `disenchant:chances`      | `DisenchantChances`      | `COMMAND_DISENCHANT_ENCHANTMENTS` |
| `disenchant:worlds`       | `DisenchantWorlds`       | `COMMAND_DISENCHANT_WORLDS`       |
| `disenchant:materials`    | `DisenchantMaterials`    | `COMMAND_DISENCHANT_MATERIALS`    |
| `disenchant:repair`       | `DisenchantRepair`       | `COMMAND_DISENCHANT_REPAIR`       |
| `disenchant:economy`      | `DisenchantEconomy`      | `COMMAND_DISENCHANT_ECONOMY`      |
| `disenchant:sound`        | `DisenchantSound`        | `COMMAND_DISENCHANT_SOUND`        |
| `shatter:enchantments`    | `ShatterEnchantments`    | `COMMAND_SHATTER_ENCHANTMENTS`    |
| `shatter:chances`         | `ShatterChances`         | `COMMAND_SHATTER_ENCHANTMENTS`    |
| `shatter:worlds`          | `ShatterWorlds`          | `COMMAND_SHATTER_WORLDS`          |
| `shatter:repair`          | `ShatterRepair`          | `COMMAND_SHATTER_REPAIR`          |
| `shatter:economy`         | `ShatterEconomy`         | `COMMAND_SHATTER_ECONOMY`         |
| `shatter:sound`           | `ShatterSound`           | `COMMAND_SHATTER_SOUND`           |

There is no `shatter:materials`; `disenchant:materials` covers both. User-facing syntax: [user/COMMANDS.md](../user/COMMANDS.md).

---

### `CommandBuilder`

`commands/CommandBuilder.java` - a Java `record`.

```java
public record CommandBuilder(
    String name,
    PermissionGroupType permission,
    String[] args,
    boolean requireArgs,
    ICommandExecutor executor,
    ICommandCompleter completer
)
```

Fields:

- `name` - the subcommand key used in the `CommandRegister` map.
- `permission` - the `PermissionGroupType` checked before execution. If the sender lacks it, they receive
  `I18n.Messages.requiresPermission()`.
- `args` - valid second arguments (e.g. `["enable", "disable"]`). Used for validation when `requireArgs = true`.
- `requireArgs` - if `true`, the second argument must be one of `args`; otherwise `args` is informational only (for tab
  completion).
- `executor` - lambda implementing `ICommandExecutor.execute(CommandSender, String[])`.
- `completer` - lambda implementing `ICommandCompleter.onTabComplete(CommandSender, String[])`.

`execute(CommandSender sender, String[] args)` logic:

1. Checks `permission.hasPermission(sender, false)` - on denial sends one prefixed `requiresPermission()` message and
   returns. (The `feedback=false` overload avoids a duplicate unprefixed message.)
2. If `this.args` is empty or `requireArgs` is false, calls `executor.execute(sender, args)`.
3. If `requireArgs` and `args.length < 2` (no argument given, e.g. `/disenchantment maintenance`), sends
   `invalidArgument()` followed by the accepted values (`[on/off]`) and returns - it never reads `args[1]` out of bounds.
4. Otherwise validates that `args[1]` matches one of `this.args`. Sends `invalidArgument()` if not.
5. Always returns `true`.

---

### `CommandCompleter`

`commands/CommandCompleter.java` - implements `TabCompleter`.

Looks up the entered subcommand in `CommandRegister.commands`, then calls `command.onTabComplete(sender, args)` on it.
Returns subcommand name suggestions when `args.length == 1`, delegating to each `CommandBuilder`'s completer for deeper
arguments. Suggestions are **permission-filtered**: a subcommand is only offered (and its completer only consulted) if
`cmd.permission().hasPermission(sender, false)` is true, so senders never see commands they cannot run and no denial
message is sent while merely completing.

---

### Numeric argument validation (`utils/InputUtils`)

`Double.parseDouble` accepts `"NaN"` and `"Infinity"`, which would be written straight to `config.yml`. Commands that
take a decimal therefore go through:

- `InputUtils.parseFinite(String)` -> `Double` or `null` (unparseable / `NaN` / `±Infinity`).
- `InputUtils.parseOrReport(sender, raw, nonNegative)` -> parses and, on failure, sends `specifyValidDouble()` (not a
  finite number) or `specifyNonNegativeDouble()` (negative where `nonNegative` is true) and returns `null`.

Used by the `base`/`multiply` (repair), `cost` (economy), `volume`/`pitch` (sound) settings with `nonNegative = true`.
The `chances` commands use `parseFinite` and then keep their own `0.0 <= chance <= 1.0` range check (the range check
alone let `NaN` through because every comparison with `NaN` is false).

---

### `ICommandExecutor` / `ICommandCompleter`

Functional interfaces:

```java
@FunctionalInterface
public interface ICommandExecutor {
    void execute(CommandSender sender, String[] args);
}

@FunctionalInterface
public interface ICommandCompleter {
    List<String> onTabComplete(CommandSender sender, String[] args);
}
```

Both are implemented inline as lambdas when constructing `CommandBuilder` instances in each `impl/` class.

---

## Individual Command Implementations (`impl/`)

One class per subcommand; the table above maps names to classes. Notes that are not obvious from the code:

- `Toggle` writes `enabled:` in config (`Config.setPluginEnabled`) and calls `Disenchantment.onToggle`.
- `Maintenance` sets the session-only `Disenchantment.maintenanceEnabled`; it is never persisted.
- `Reload` validates the YAML first (`ConfigUtils.validateConfigFile()`); on a syntax error it reports the error and keeps
  the running config, otherwise it calls `Disenchantment.reload()` and prints the config problem count.
- `Give` (`give anvil <player> [amount]`) hands out `SpecialAnvilItem` (1-64); overflow drops at the receiver's feet.
- `Anvil` opens the Bedrock chest menu (`BedrockAnvilGUI`); see the class Javadoc for the gating rules.
- `*Chances` validate `0.0 <= chance <= 1.0` after `InputUtils.parseFinite`.

---

## How to Add a New Command

See [engineering/RECIPES.md](../engineering/RECIPES.md#add-a-subcommand) for the full checklist (permission node,
permission group, plugin.yml, register, locale keys, user docs, tests). The declaration itself:

```java
public static final CommandBuilder command = new CommandBuilder(
        "my-subcommand",                       // map key; per-feature commands use "feature:thing"
        PermissionGroupType.COMMAND_MY_THING,  // new group, see RECIPES.md
        new String[]{"on", "off"},             // accepted args[1], or an empty array
        true,                                  // requireArgs: args[1] must be one of the above
        MyCommand::execute,
        MyCommand::complete
);
```

---

## Permissions

- `PermissionType` (`types/`) is one permission node string, e.g. `disenchantment.command.maintenance`. Every node is
  also declared in `plugin.yml` with its default (`op` for admin commands, `true` for anvil use and `anvil`).
- `PermissionGroupType` groups nodes for one action and grants it when the sender holds **any** node of the group:
  the specific node, a wildcard such as `disenchantment.command.all`, and deprecated nodes kept for compatibility.
- `CommandBuilder` checks `permission().hasPermission(sender, false)`; the GUI uses the overload that sends the denial
  message.
