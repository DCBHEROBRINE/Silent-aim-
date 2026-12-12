# Brineland Wild West — development build

**Incomplete development build. Not production-ready.** The code compiles against Paper API 26.3 build 245, matching the reported Arclight API; a few MockBukkit and pure unit tests pass, but world generation, bandits and combat have not been tested on Arclight. Back up your server and use a separate test server/world. Do not replace an existing production plugin.

## GitHub Actions download
1. On GitHub open the **Actions** tab and select **Build Wild West development plugin**.
2. Choose the latest successful run on branch `wild-west-rework`.
3. Download the `Brineland-Wild-West-DEVELOPMENT` artifact. It contains `BrinelandWildWest.jar`, the experimental gun-art resource-pack ZIP and this README.
4. Only on a test server: stop the server, put the JAR in `plugins/`, then start the server. Do not use it alongside the old Brineland plugin: commands and other behavior may conflict. No player mod is required.

The resource pack contains gun and bullet reference art. It is not yet automatically hosted or distributed, nor verified in Minecraft 26.3. The other requested resource-pack content is not included.

## Current features and commands

### Guns and ammunition
Seven marked stick guns: AK47, MP5, SHOTGUN, SNIPER, REVOLVER, ASSAULT_RIFLE and MINIGUN. Their separate marked stone-button ammunition is consumed from inventory on reload. Ordinary sticks and buttons are unaffected and cannot be used as guns or ammo.

- Right-click to fire once. Sneak + right-click to instantly reload with matching ammo.
- `/guns`: opens a normal chest-style catalog. Players can view; operators (or `brineland.guns.give`) can click to take guns and ammunition. Other players use crafting.
- `/westgive <online-player> <gun|ammo> <type> [amount]`: give an item from an operator account or console.
- `brineland.guns.view`, `brineland.guns.fire` default to all; `brineland.guns.give` defaults to operators.

Firing is single-shot per click for all weapons. Automatic fire, shotgun spread, timed reloading, weapon-condition settings and damage-protection compatibility are not yet implemented. Stats currently require code changes. Recipes have only been checked in a simulated server, not a live game.

#### Crafting recipes
Gun: `I` iron ingot; `S` stick; `D` weapon dye.
```
 I 
DSI
 I 
```
Ammo makes 8 rounds: `G` gunpowder; `B` stone button; `I` iron nugget; `D` matching dye.
```
 G 
DBI
```
| Gun/ammo | Dye |
|---|---|
| AK47 | Red |
| MP5 | Blue |
| SHOTGUN | Green |
| SNIPER | White |
| REVOLVER | Yellow |
| ASSAULT_RIFLE | Orange |
| MINIGUN | Black |

### Four-biome world and bandits
- `/westworld create <new-name> [seed]`: create a **new**, normal-terrain world with only Desert, Savanna, Badlands and Wooded Badlands selected by this plugin. Existing world folders are refused. This command does not pre-generate the whole map. World list is saved in `plugins/BrinelandWildWest/worlds.yml` and reloaded on startup.
- `/westworld tp <name>`: visit a registered Wild West world. Both commands require `brineland.world.manage`, default operator.
- Naturally spawned zombies in registered worlds are converted to named bandits/outlaws up to a configurable loaded cap. The code attempts to mount each on a horse and makes it shoot players with unlimited simulated ammo. Configuration lives under `bandits` in `plugins/BrinelandWildWest/config.yml`. Bandit behavior is not yet live-tested, and this does not currently replace zombies outside registered worlds or when the cap is reached.

### Essentials
`/spawn`, `/setspawn`, `/home`, `/sethome`, `/delhome`, `/homes`, `/warp`, `/setwarp`, `/delwarp`, `/warps`, `/back`, `/tpa`, `/tpaccept` and `/tpdeny`. Home names default to `home`; limit defaults to three, configurable in `config.yml`. Spawn, homes and warps are saved in `essentials-data.yml`. Teleport requests expire; `/back` is saved when a player quits or the plugin disables. `setspawn`, `setwarp` and `delwarp` default to operators; other commands default to everyone. Each has a corresponding `brineland.essentials.<command>` permission. Commands currently require an in-game player.

### Experimental minigun turret (disabled by default)
To test, set `turrets.enabled: true` in `config.yml` and restart. Operators can use `/turret give <player>` to give the marked turret item. With `brineland.turret.place` (operator by default), right-click a block to place it. The owner can right-click it to load tagged minigun ammunition from their inventory, or sneak + right-click to remove it (loaded ammunition is discarded). It consumes ammunition while targeting hostile monsters; players are not targeted. Turret data is stored on its armor stand, and its normal entity health can be depleted. The loaded-turret cap, range, firing interval, damage and capacity are configurable.

This is a prototype: placement does **not** integrate with region/land-claim plugins, and spawn, firing, owner protection and persistence have not been tested on a real server. Keep it disabled on a public server. The included pack's turret artwork is an experimental item texture, not a full 3D model.

### Experimental Vault bounties (disabled by default)
Requires both Vault **and** a separately installed compatible economy provider. To try only on a test server, set `bounties.enabled: true` in `config.yml` and restart. Do not enable on a live server without testing and backing up both the economy and `plugins/BrinelandWildWest/bounties.db` (including its SQLite `-wal` and `-shm` files, if present). Never copy a live SQLite database without its WAL; stop the server before backup.

- `/bounty` opens a chest GUI listing active totals; `/bounty set <player> <amount>` withdraws funds via Vault and adds to that player's total. The target must be online or have joined before. Multiple people may contribute.
- A player's killer is paid the total on death when a provider is available. A configurable per-killer/target cooldown reduces repeat claims; it cannot prevent all kill trading. No separate economy is implemented.
- Transfers are journaled in SQLite. Vault and SQLite do not support an atomic shared transaction. If a transfer's result is uncertain, **all bounty operations pause** instead of automatically repeating it. Operators can run `/bounty audit` and consult the economy provider's logs. Only after verifying whether the money actually moved, an operator can run `/bounty resolve <transaction-uuid> applied` or `not-applied`. An incorrect resolution can lose or duplicate money; this is a manual recovery tool, not an automated guarantee. `brineland.bounty.admin` defaults to operators.
- Limits and cooldown are in `config.yml`. The GUI currently only lists active totals. Search, history and contribution views are not implemented. The system has mock tests but has **not** been tested with a real Vault economy or on Arclight.

## Build and tests
Java 25 and Maven are required. From this directory run `mvn clean verify`. The result is `target/BrinelandWildWest.jar`. GitHub Actions checks that this JAR contains the main class referenced in `plugin.yml`. The legacy root project is separate and must not be used for this build. Sixteen automated tests cover definitions, biome-selection determinism, simulated recipe/menu creation, ammunition reload, and saving/deleting homes, pooled bounty contributions simulated payouts, and turret-item permissions. They do **not** replace live Paper/Arclight, Minecraft client, resource-pack, combat, world, restart or multiplayer tests.

## Not implemented
Large towns and structures, advanced turret features, advanced bounty GUI, automatic resource-pack distribution, admin panel, NPC system, authentication, anti-cheat, many requested management commands, custom TAB, advanced configuration, databases, and a full test suite are **not included**. Do not rely on this build for a real public server or describe it as finished.
