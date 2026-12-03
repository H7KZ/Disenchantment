# PlaceholderAPI Integration

Disenchantment registers a PlaceholderAPI expansion under the `disenchantment` identifier. These placeholders can be
used in any plugin that supports PlaceholderAPI (scoreboards, chat formats, holograms, etc.).

## Requirements

- [PlaceholderAPI](https://www.spigotmc.org/resources/6245/) must be installed on the server.

No additional setup is required. The expansion is registered automatically when Disenchantment loads and PlaceholderAPI
is detected.

## Available Placeholders

| Placeholder                           | Returns                        | Description                                                       |
|---------------------------------------|--------------------------------|-------------------------------------------------------------------|
| `%disenchantment_enabled%`            | `true` / `false`               | Whether the Disenchantment plugin as a whole is enabled           |
| `%disenchantment_disenchant_enabled%` | `true` / `false`               | Whether the disenchant feature is currently enabled               |
| `%disenchantment_shatter_enabled%`    | `true` / `false`               | Whether the shatter (book-splitting) feature is currently enabled |
| `%disenchantment_version%`            | version string (e.g. `6.5.12`) | The currently running version of Disenchantment                   |

### Stats placeholders

Read from the in-memory stats cache. They need `logging.operations: true`; otherwise they return `0` / `none`.

| Placeholder                               | Returns           | Description                                                   |
|-------------------------------------------|-------------------|---------------------------------------------------------------|
| `%disenchantment_player_disenchants%`     | number            | Disenchants by this player                                    |
| `%disenchantment_player_shatters%`        | number            | Shatters by this player                                       |
| `%disenchantment_player_grindstones%`     | number            | Grindstone extracts and transfers by this player              |
| `%disenchantment_player_xp_spent%`        | number            | XP levels this player spent                                   |
| `%disenchantment_player_last_operation%`  | ISO date-time     | Time of this player's last operation (server time zone)       |
| `%disenchantment_total_operations%`       | number            | Disenchants plus shatters, all players                        |
| `%disenchantment_total_grindstones%`      | number            | Grindstone extracts plus transfers, all players               |
| `%disenchantment_top_enchantment%`        | enchantment key   | Most-processed enchantment, all players                       |

All values are returned as plain strings. Boolean values are the lowercase strings `true` or `false`.

## Example Usage

### Scoreboard (using a scoreboard plugin)

```yaml
lines:
  - "Disenchant: %disenchantment_disenchant_enabled%"
  - "Shatter: %disenchantment_shatter_enabled%"
```

### Chat Format (using a chat plugin)

```
Plugin version: %disenchantment_version%
```

### Conditional Display (using a plugin that supports PlaceholderAPI conditions)

```yaml
# Show a line only when disenchanting is active
condition: "%disenchantment_disenchant_enabled% == true"
value: "Disenchanting is available!"
```

## Expansion Details

The expansion is registered with the identifier `disenchantment` and persists across PlaceholderAPI reloads (
`persist: true`). The `player_*` placeholders are per player (offline players included); all others return the same value
for everyone.
