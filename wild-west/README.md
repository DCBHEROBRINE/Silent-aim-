# Brineland Wild West — development build

**Incomplete development build. Not production-ready.** The code compiles against Paper API 26.3 build 245, matching the reported Arclight API; a few MockBukkit and pure unit tests pass, but bandits, structure placement and combat have not been tested on Arclight. Back up your server and use a separate test server/world. Do not replace an existing production plugin.

## GitHub Actions download
1. On GitHub open the **Actions** tab and select **Build Wild West development plugin**.
2. Choose the latest successful run on branch `main`.
3. Download the `Brineland-Wild-West-DEVELOPMENT` artifact. It contains `BrinelandWildWest.jar`, the resource-pack ZIP, README and `SETUP.md`.
4. Only on a test server: stop the server, put the JAR in `plugins/`, then start the server. Do not use it alongside the old Brineland plugin: commands and other behavior may conflict. No player mod is required.

The resource pack contains new 3D gun models, bullet art, and custom textures for zombies, husks, skeletons, piglins and zombified piglins. Vanilla resource packs cannot identify plugin-tagged entities, so **all zombies, husks, skeletons, piglins and zombified piglins** use the new textures for players using this pack, including outside the main world. The pack is not automatically hosted or distributed; update your hosted pack and its SHA-1 after installing a new build. Client hand positions and visuals still need testing in Minecraft 26.3.

## Current features and commands

### Guns and ammunition
Seven marked stick guns: AK47, MP5, SHOTGUN, SNIPER, REVOLVER, ASSAULT_RIFLE and MINIGUN. Their separate marked stone-button ammunition is consumed from inventory on reload. Ordinary sticks and buttons are unaffected and cannot be used as guns or ammo.

- Right-click to fire once. Sneak + right-click to instantly reload with matching ammo. `/scope` toggles a movement-speed-based FOV approximation for the sniper, assault rifle and AK-47. It slows walking and may not zoom with every client/FOV setting; it is not a true optical scope or overlay. Toggle off, change slots, die, or quit to restore your prior walking speed where another plugin has not changed it.
- `/guns`: opens a normal chest-style catalog. Players can view; operators (or `brineland.guns.give`) can click to take guns and ammunition. Other players use crafting.
- `/westgive <online-player> <gun|ammo> <type> [amount]`: give an item from an operator account or console.
- `brineland.guns.view`, `brineland.guns.fire` default to all; `brineland.guns.give` defaults to operators.

Firing is single-shot per click for all weapons. Automatic fire, shotgun spread, timed reloading, weapon-condition settings and damage-protection compatibility are not yet implemented. Damage can be changed at `guns.damage` in `config.yml`; values are health points (2 per heart before armor). Config defaults are AK-47 14, MP5 11, shotgun 24, sniper 36, revolver 18, assault rifle 16 and minigun 11. Tagged ammunition cannot be placed as a button, and tagged guns cannot act as melee sticks, crafting ingredients or furnace fuel; ordinary sticks and buttons stay normal. Recipes have only been checked in a simulated server, not a live game.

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

In the main overworld, zombies and husks become Bandits, and skeletons, piglins and zombified piglins become Outlaws. Piglins are included as possible companions in new groups and are kept from converting in the overworld. Natural, spawn-egg and command spawns attempt groups of 3–5 total, with a 10% chance of 6–7. Some ride horses (35% default), wear brown-dyed leather and shoot players with unlimited simulated revolver ammo. Safe space, caps and other plugins can result in smaller groups; existing and spawner mobs convert individually. Creative and Spectator players and Citizens NPCs are excluded. These features need live Arclight testing. The resource pack changes textures for **all** zombies, husks, skeletons, piglins and zombified piglins seen by pack users, including unconverted mobs and other worlds. The pack's hat-like skin is constrained by vanilla models and may be hidden by armor.

**Back up your downloaded world before updating.** This version switches automatic structures on for existing main-world chunks on its first startup (even if a prior configuration had it disabled); after the one-time migration, your chosen settings are retained. Set `structures.auto-scatter: false` after the first startup and restart to stop future placement, or use `/westbuild scatter off`. There is no land-claim integration: even empty-looking claimed land may be affected. Test on a copy, not a public world.

As players load chunks, the plugin sometimes attempts a small camp, ruined shack, ranch, trading post with chai-style seating, or a compact four-building frontier village with simple interiors and lanterns. It checks for nearly level natural ground and open space; most chunks do not qualify. `structures.one-in-chunks: 40` and `minimum-spawn-distance: 256` are defaults, not guarantees. Structures appear gradually, not all at once; this does **not** create or regenerate the world. The village is a basic procedural four-building layout (sheriff office, saloon, store and house), not the 20 individual building designs or full-size villages requested. The uploaded schematic is a 151×80×73 asset showcase with 535 block entities, not imported by this build; signs/interiors cannot safely be preserved by a blind paste. Designs are compact, not large ghost towns or fully functional merchants. Use `/westbuild scatter off` to disable. Only simulated placement tests have run.

### Citizens, Shopkeepers, Sentinel (not integrated)
Install compatible versions separately if you want to experiment on a test server. Compatibility with Arclight 26.3 is not verified. This plugin does not create or configure merchants or Sentinel NPCs, and has no wanted-level system. Sentinel's documented supported weapons do not include these marked-stick guns, so do not assume Sentinel NPCs can shoot them. See https://wiki.citizensnpcs.co/API, https://github.com/Shopkeepers/Shopkeepers-Wiki/wiki/Citizens-Shopkeepers and https://github.com/mcmonkeyprojects/Sentinel. Never allow this plugin to convert Citizens entities; they are skipped using Citizens' NPC metadata.

### Essentials
`/spawn`, `/setspawn`, `/home`, `/sethome`, `/delhome`, `/homes`, `/warp`, `/setwarp`, `/delwarp`, `/warps`, `/back`, `/tpa`, `/tpaccept` and `/tpdeny`. Home names default to `home`; limit defaults to three, configurable in `config.yml`. Spawn, homes and warps are saved in `essentials-data.yml`. Teleport requests expire; `/back` is saved when a player quits or the plugin disables. `setspawn`, `setwarp` and `delwarp` default to operators; other commands default to everyone. Each has a corresponding `brineland.essentials.<command>` permission. Commands currently require an in-game player. `/warp` opens a chest menu; `/warp <name>` teleports directly. `/msg <player> <message>`, `/reply <message>`, and `/rules` are available to players. `/craft` and `/enderchest` default to operators; see their `brineland.craft` and `brineland.enderchest` permissions. Rules can be changed in `config.yml` and require restart to reload.

`/admin` (permission `brineland.admin`, operators by default) has working controls for setting day, clearing weather, and toggling outlaws and automatic structures. It does **not** include the other requested admin controls.

### Daily quests
`/quests` (alias `/quest`) opens five daily kill quests. Each has its own item reward: zombies/husks (12 bread), skeletons (5 iron ingots), tagged bandits/outlaws (6 gold ingots), hostile monsters (4 emeralds), and piglins/zombified piglins (2 diamonds). A kill can count for multiple objectives. Click a completed quest to claim it once. Quests reset at **00:00 UTC**, not server-local midnight; progress is saved in `plugins/BrinelandWildWest/daily-quests.db`. Back up the database while the server is stopped. The claim is recorded before giving the item to prevent duplication; if the server crashes between those steps, an admin may need to manually replace the lost reward. Test kills and rewards on Arclight before production.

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
The requested full collection of detailed schematic houses and 12 complete themed village variants, large ghost towns, canyons, automatic merchants, horse trading and upgrades, Sentinel gun integration, wanted-level sheriffs, advanced turret features, advanced bounty GUI, automatic resource-pack distribution, full admin panel, NPC system, authentication, anti-cheat, many requested management commands, custom TAB, advanced configuration, MySQL support, and a full test suite are **not included**. Do not rely on this build for a real public server or describe it as finished.
