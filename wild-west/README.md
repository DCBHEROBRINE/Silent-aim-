# Brineland Wild West — gun module (development)

This is an **incomplete, experimental first stage**, not the finished server plugin. It has compiled against the Paper 26.3 API, but has not been run or tested on Arclight. Test only on a backup/test server; do not replace an existing production plugin with this.

## Implemented in this stage
- Seven separately identified, unstackable stick guns: AK47, MP5, SHOTGUN, SNIPER, REVOLVER, ASSAULT_RIFLE and MINIGUN.
- Matching named, tagged stone-button ammunition. Ordinary sticks and buttons are unaffected and ordinary buttons cannot reload guns.
- Right-click fires one shot; sneak + right-click immediately reloads from matching ammunition in the player's main inventory. There is no timed reload yet.
- `/guns` opens a chest catalog for players. Players with `brineland.guns.give` (operators by default) can click entries to get items; other players can craft them.
- `/westgive <online-player> <gun|ammo> <type> [amount]` gives items, including from console. Type is one of the seven names above. Amount 1–64. Permission `brineland.guns.give` is required.
- `brineland.guns.view` and `brineland.guns.fire` default to everyone. Definitions currently use hard-coded stats; configuration is not yet implemented.
- Model IDs match the existing experimental Brineland gun-art resource pack, but pack delivery and visual compatibility have not been tested.

Firing is currently single-shot per right-click for every gun; automatic fire, shotgun spread, proper weapon animations, weapon-condition mechanics and any damage-protection integration require additional work. Reloads are instant, and cannot draw ammunition from the offhand. Server protection, PvP and interaction compatibility need live testing.

## Crafting
In a crafting table, each gun uses this layout (`I` = iron ingot, `S` = a stick, `D` = the dye for that gun):

```
 I 
DSI
 I 
```

Each ammunition recipe makes 8 compatible rounds (`G` = gunpowder, `B` = stone button, `I` = iron nugget):

```
 G 
DBI
```

| Weapon and ammo | Dye |
|---|---|
| AK47 | Red |
| MP5 | Blue |
| SHOTGUN | Green |
| SNIPER | White |
| REVOLVER | Yellow |
| ASSAULT_RIFLE | Orange |
| MINIGUN | Black |

Recipes are registered and discovered for players on join. They have not yet been tested in a running server.

## Build
Requires Java 25 and Maven. From this directory run `mvn clean test package`. The result is `target/BrinelandWildWest.jar`. Two basic unit tests check gun definitions; they are not server or gameplay tests. Do not install alongside an older Brineland plugin without first checking for command and recipe conflicts.

## Not implemented
World generation, towns, enemies, turrets, bounties, Vault integration, the resource-pack host/distribution, admin and essentials systems, NPCs, authentication, anti-cheat, config files and databases are **not included in this stage**. No claim of readiness for production or Arclight compatibility is made.
