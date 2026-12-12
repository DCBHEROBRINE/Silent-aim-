# Brineland Wild West — development build

**Incomplete development build. Not production-ready.** The code compiles against Paper API 26.3 build 245, matching the reported Arclight API; a few MockBukkit and pure unit tests pass, but bandits, structure placement and combat have not been tested on Arclight. Back up your server and use a separate test server/world. Do not replace an existing production plugin.

## GitHub Actions download
1. On GitHub open the **Actions** tab and select **Build Wild West development plugin**.
2. Choose the latest successful run on branch `main`.
3. Download the `Brineland-Wild-West-DEVELOPMENT` artifact. It contains `BrinelandWildWest.jar`, the experimental gun-art resource-pack ZIP and this README.
4. Only on a test server: stop the server, put the JAR in `plugins/`, then start the server. Do not use it alongside the old Brineland plugin: commands and other behavior may conflict. No player mod is required.

The resource pack contains new 3D gun models, bullet art, and custom textures for zombies, husks and skeletons. Vanilla resource packs cannot identify plugin-tagged entities, so **all mobs of these three types** use the new textures for players using this pack, including outside the main world. The pack is not automatically hosted or distributed; update your hosted pack and its SHA-1 after installing a new build. Client hand positions and visuals still need testing in Minecraft 26.3.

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

### Existing main world, bandits and small structures
The previous biome generator and `/westworld` command are no longer active. Back up the server and remove only the `generator: BrinelandWildWest` entry for your main world from `bukkit.yml` before starting this version. Do not delete any world or world data. Install a compatible world separately as your server's main world following its provider's instructions.

Normal zombies, husks and skeletons in the main overworld can become revolver-equipped outlaws. Natural, spawn-egg and command spawns create nearby armed groups (default 2–4 total), if safe space and the loaded cap allow. Existing mobs and spawner mobs convert individually; the cap can leave other mobs unchanged. Citizens NPCs are excluded. They shoot nearby Survival/Adventure players with unlimited simulated ammunition and attempt to ride horses. Group size, range, damage and interval are configurable in `bandits`. These features need a real Arclight test; terrain, other plugins and mob caps can prevent companions from spawning. Creative and Spectator players are not targeted. The resource pack changes all zombies, husks and skeletons for pack users, even unconverted ones.

Small camps, shacks and ranches can be scattered automatically in the main world. For a **new configuration**, auto-scatter is enabled for newly generated chunks away from spawn. Previous `config.yml` files keep their existing settings: as an operator, use `/westbuild scatter new` to enable new chunks, or `/westbuild scatter off` to stop it.

A downloaded world often consists of already-generated chunks. To opt into scattering on those chunks, **back up the world first**, then use `/westbuild scatter existing`. Structures are attempted as chunks load (walk away and return or restart); they won't appear all at once. This modifies existing terrain, checks only for clear natural ground, and **does not check land claims**. Do not enable it near player builds or on a public server without protection integration. The plugin does not replace the world generator. `structures.one-in-chunks` controls how many chunks are considered (default 40 for a fresh configuration, lower is more frequent, minimum 20); `minimum-spawn-distance` defaults to 256 blocks. A chosen area must be nearly level with space above, so some attempts are skipped. Tested with mocks only.

Operators can also look at suitable ground and use `/westbuild camp`, `/westbuild shack`, or `/westbuild ranch`. These are **small, simple structures**, not full ghost towns, canyons, or merchant NPCs. Camp and shack include basic loot; the ranch has a pasture and simple stable, not a horse-trading or upgrade system. The protection check does not replace a claim plugin. Back up the world and test away from player builds.

### Citizens, Shopkeepers, Sentinel (not integrated)
Install compatible versions separately if you want to experiment on a test server. Compatibility with Arclight 26.3 is not verified. This plugin does not create or configure merchants or Sentinel NPCs, and has no wanted-level system. Sentinel's documented supported weapons do not include these marked-stick guns, so do not assume Sentinel NPCs can shoot them. See https://wiki.citizensnpcs.co/API, https://github.com/Shopkeepers/Shopkeepers-Wiki/wiki/Citizens-Shopkeepers and https://github.com/mcmonkeyprojects/Sentinel. Never allow this plugin to convert Citizens entities; they are skipped using Citizens' NPC metadata.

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
Java 25 and Maven are required. From this directory run `mvn clean verify`. The result is `target/BrinelandWildWest.jar`. GitHub Actions checks that this JAR contains the main class referenced in `plugin.yml`. The root Maven project now delegates to this module. Automated tests cover definitions, biome-selection determinism, simulated recipe/menu creation, ammunition reload, and saving/deleting homes, pooled bounty contributions simulated payouts, and turret-item permissions. They do **not** replace live Paper/Arclight, Minecraft client, resource-pack, combat, world, restart or multiplayer tests.

## Not implemented
Large ghost towns, canyons, automatic merchants, horse trading and upgrades, Sentinel gun integration, wanted-level sheriffs, advanced turret features, advanced bounty GUI, automatic resource-pack distribution, admin panel, NPC system, authentication, anti-cheat, many requested management commands, custom TAB, advanced configuration, databases, and a full test suite are **not included**. Do not rely on this build for a real public server or describe it as finished.
