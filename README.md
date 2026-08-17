# SeasonVault

Personal, permanent item vaults that survive **season resets**. Wipe the world, the economy or player data - the vault contents stay untouched because SeasonVault only ever reads and writes its own files (`config.yml`, `messages.yml`, `vault-blocks.yml`, the database and `logs/`).

Players open their vault with `/vault` or by right-clicking a bound vault block (vanilla, ItemsAdder or Oraxen), decorated with animated particles and a hologram.

## Features

- **Season-proof storage** - SQLite or MySQL (HikariCP connection pool), 100% async database access
- **Full item fidelity** - enchantments, custom model data, PDC and NBT data preserved, including ItemsAdder / Oraxen custom items
- **Custom GUI** - MiniMessage title, decorative filler, locked-slot indicators, paging beyond 53 slots
- **Permission-based slot system** - base slots + additive, dynamically defined bonus permissions (`seasonvault.slots.<n>`) - ready for a web store
- **Item blacklist** - managed in-game with `/vault blacklist add|remove` (custom items matched by their plugin id)
- **Vault blocks** - bind any block (vanilla, ItemsAdder or Oraxen), looping animated particles, built-in holograms (or DecentHolograms)
- **13 particle presets** - editable YAML files in `plugins/SeasonVault/particles/`, selectable per block via GUI
- **Anti-spam cooldown** - hardcoded 1s base cooldown + optional extra cooldown
- **Economy (Vault)** - optional cost to open the vault and/or deposit items
- **Logging** - every deposit/withdrawal written to daily rotating log files
- **PlaceholderAPI** - `%seasonvault_slots_used%`, `%seasonvault_slots_total%`, `%seasonvault_slots_bonus%`, `%seasonvault_slots_base%`, `%seasonvault_cooldown%`
- **All messages in English, fully translatable** - centralized in `messages.yml` with MiniMessage support

## Requirements

- Paper **1.20.1** or newer (tested up to 1.26.x)
- Java 17+
- Optional soft dependencies: Vault, ItemsAdder, Oraxen, PlaceholderAPI, DecentHolograms (the plugin fully works without them)

## Installation

1. Drop `SeasonVault-1.0.0.jar` into your `plugins/` folder
2. Restart the server
3. *(Optional)* Edit `plugins/SeasonVault/config.yml` to switch to MySQL or customize the plugin

## Commands

| Command | Description | Permission |
| --- | --- | --- |
| `/vault` | Open your vault | `seasonvault.use` |
| `/vault admin <player>` | Inspect another player's vault (read-only) | `seasonvault.admin` |
| `/vault setblock` | Bind the block you are looking at | `seasonvault.admin` |
| `/vault unsetblock` | Unbind the block you are looking at | `seasonvault.admin` |
| `/vault blocks list` | List bound vault blocks | `seasonvault.admin` |
| `/vault blocks particle [preset]` | Set/choose the particle preset of the targeted block | `seasonvault.admin` |
| `/vault blacklist add\|remove` | (Un)blacklist the item in your hand | `seasonvault.blacklist` |
| `/vault blacklist list` | List blacklisted items | `seasonvault.blacklist` |
| `/vault clear <player>` | Clear a player's vault | `seasonvault.admin` |
| `/vault slots [player]` | Show slot breakdown | `seasonvault.use` / `seasonvault.admin` |
| `/vault reload` | Reload configuration | `seasonvault.admin` |

## Permissions

| Permission | Description | Default |
| --- | --- | --- |
| `seasonvault.use` | Open your own vault | everyone |
| `seasonvault.admin` | All admin commands | op |
| `seasonvault.blacklist` | Manage the blacklist | op |
| `seasonvault.slots.<n>` | Grants `+n` vault slots (nodes are defined dynamically in `config.yml`) | nobody |

## Particle presets

Presets live in `plugins/SeasonVault/particles/` - edit them or add your own YAML files, then run `/vault reload`.

`flame` · `orbit` · `double-orbit` · `spiral` · `dragon` · `heart` · `shield` · `dna` · `vortex` · `galaxy` · `pulse` · `crown` · `aura`

Each preset file documents every option (shapes, particle names, colors, per-tick budgets).

## Building

```
mvn clean package
```

The shaded jar is written to `target/SeasonVault-1.0.0.jar`.

## License

MIT
