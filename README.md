# CreativeDimension

A **Paper** plugin that gives players a separate creative-mode dimension with **zero item leak** into survival worlds.

## The core invariant

> A player inside the dimension is **always** creative, with an empty inventory, empty cursor and zero XP.
> A player outside the dimension is **never** creative (unless exempt) and always carries their real survival state.

Everything else is enforcement of that invariant. There is exactly one normalization point (`DimensionService.normalize`), triggered by world change, join and respawn, so it does not matter how a player enters or leaves (command, portal, Multiverse, another plugin, respawn, logout): the state machine self-corrects.

## Leak vectors and how they are closed

| Leak vector | Countermeasure |
|---|---|
| Items kept in the inventory on exit | Storage, armor, offhand and cursor slots are all wiped; the saved survival inventory is restored |
| Ender chests (per-player, shared across worlds) | Opening ender chests is cancelled inside the dimension |
| Item drops | `PlayerDropItemEvent` cancelled inside the dimension |
| Death drops | `PlayerDeathEvent` drops and XP cleared inside the dimension |
| Creative mode used in a survival world | `restrict-creative-to-dimension` cancels gamemode changes to creative outside |
| Survival mode inside the dimension | `enforce-creative-inside` cancels gamemode changes away from creative inside |
| `/give`, `/kit` and similar commands | Configurable command blacklist while inside |
| Portals or plugins teleporting players out | Leaving by any path triggers the restore; portal use and creation are additionally cancelled |
| Server crash / logout while inside | The survival state is written to disk before the inventory is cleared, and restored on the next join even after a restart |
| XP gained in the dimension | XP is zeroed inside and the saved level/progress restored on exit |
| Potion effects gained inside | All effects are cleared when leaving (configurable) |

## Requirements

- Paper 1.21.x (written against `paper-api 1.21.4`)
- Java 21
- Gradle 8+ (to build)

## Building

```bash
gradle build
```

The jar is produced in `build/libs/CreativeDimension-1.0.0.jar`.

## Installation

1. Drop the jar into your server's `plugins/` folder and restart.
2. Players toggle in and out with `/creativedim` (alias `/cd`); leaving returns them exactly where they entered.
3. The plugin auto-creates a superflat world named `creative_world` (configurable). Do **not** use it as your server's default world.

## Commands and permissions

| Command | Permission | Default |
|---|---|---|
| `/creativedim` (`/cd`) | `creativedimension.use` | everyone |
| | `creativedimension.bypass` | op |

`creativedimension.bypass` disables gamemode enforcement and the command blacklist for that player; give it only to fully trusted staff.

## Configuration

Everything lives in `config.yml`: world name and auto-creation, `fallback-return-world`, the safety toggles (`enforce-creative-inside`, `restrict-creative-to-dimension`, `block-item-drops`, `block-ender-chest`, `block-portals`, `clear-death-drops`, `clear-potion-effects-on-exit`, `blocked-commands`) and all player-facing messages.

## Notes and limitations

- Items can still leak if granted from outside the gate: a console `/give` to a survival player, or plugins with cross-world shared stashes (player vaults, mailboxes, auctions). Add those commands to `blocked-commands` if players can run them from inside the dimension.
- Advancements and statistics earned inside the dimension are not rolled back.
- Do not link the creative world to a nether/end world (portals inside it are cancelled anyway).
