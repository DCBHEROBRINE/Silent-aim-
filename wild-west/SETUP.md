# Brineland Wild West — setup blueprint

This is an experimental plugin, not the finished server suite. **No client mod is required.** The separate resource pack changes visuals. Test with your exact Arclight build and clients before opening your server. Minecraft server software and third-party plugins may differ in behavior; compatibility with Arclight 26.3 is not verified here.

## 1. Back up and install

1. Stop the server. Make a full backup of the world, `plugins/` data and configurations. Automatic structures change terrain; no claim plugin is checked.
2. GitHub → Actions → latest successful **Build Wild West development plugin** run on `main` → `Brineland-Wild-West-DEVELOPMENT`. Extract its ZIP and upload **only** `BrinelandWildWest.jar` into `plugins/`. Do not install it together with the older Brineland JAR. Preserve data folders and your world.
3. Install your chosen world separately as your server's normal main world. Remove any old Brineland `generator:` entry in `bukkit.yml`; do not delete or regenerate the world. This plugin adds small structures as chunks load, not a biome generator.
4. First launch **enables scattering on old as well as new chunks**, even if old config said false. Chunks are considered progressively; not all are changed immediately. Each attempt requires a clear natural surface and is kept 256 blocks from spawn by default, but player claims are **not** respected. Keep a backup. After first startup, stop it or run `/westbuild scatter off` to stop further placement, or toggle it in `/admin`. Existing structures remain. You can edit `plugins/BrinelandWildWest/config.yml` after first startup and restart.
5. Rehost the provided resource-pack ZIP at a direct HTTPS URL and configure distribution via the server's resource-pack settings. Update the pack SHA-1 after replacing it. Test Java and Bedrock clients separately: a Java resource pack is not automatically a Bedrock pack. Without the pack, items work but look like ordinary sticks/buttons. Skin textures apply to every zombie, husk, skeleton, piglin and zombified piglin viewed with the pack, including unconverted mobs and other worlds.

## 2. Gameplay and conservative starting values

| Setting in `plugins/BrinelandWildWest/config.yml` | Starting value | Behavior |
|---|---:|---|
| `bandits.spawn-chance` | `1.0` | Eligible new mobs are converted, subject to cap |
| `bandits.max-loaded` | `50` | Loaded converted mobs cap |
| `bandits.groups.min-size` / `max-size` | `3` / `5` | Total includes leader; safe space and cap can reduce size |
| `bandits.groups.rare-chance` / `rare-max-size` | `0.10` / `7` | Occasional total of 6–7 with default range |
| `bandits.horse-chance` | `0.35` | Chance each converted mob gets a horse |
| `bandits.range` / `damage` / `shot-interval-ticks` | `24` / `5` / `40` | Approximate shooting range, damage, interval |
| `structures.auto-scatter` / `existing-chunks` | `true` / `true` | Automatically attempts on loaded chunks; backup and test first |
| `structures.one-in-chunks` / `minimum-spawn-distance` | `40` / `256` | Candidate frequency / minimum spawn distance; many attempts fail terrain checks |
| `essentials.max-homes` / `tpa-expiry-seconds` | `3` / `60` | Home count / request expiry |
| `bounties.enabled` / `turrets.enabled` | `false` / `false` | Experimental: leave disabled on production |

`/quests` provides five UTC-reset daily kill quests with separate item rewards and persistent SQLite progress. The reward is recorded as claimed before item delivery; a crash in that window can require an admin to replace the reward. `/guns` is a chest catalog; operators can click to give weapons/ammo. Players craft marked guns and matching bullets; `/westgive` gives them. Right-click shoots; sneak + right-click reloads. `/scope` toggles approximate FOV zoom on sniper, AK-47 and assault rifle by reducing walk speed; client FOV settings can disable the visible effect. Only tagged sticks and buttons work as guns or ammunition. See README for recipes. `bounties.enabled` needs **both Vault and a separate compatible economy provider**; Vault is a bridge, not the currency provider. The pooled bounty system remains experimental, has a manual reconciliation process, and cannot guarantee protection against kill trading. Back up economy and bounty data before testing it.

## 3. Utilities and navigation

Included: `/spawn`, `/setspawn`, `/sethome`, `/home`, `/delhome`, `/homes`, `/warp [name]` (no name opens a chest menu), `/setwarp`, `/delwarp`, `/warps`, `/tpa`, `/tpaccept`, `/tpdeny`, `/back`, `/msg`, `/reply`, `/rules`, `/craft`, `/enderchest`. Set spawn and warps as an operator. Home limit defaults to 3; TPA expires after 60 seconds. Portable crafting and ender chest permissions default to operators. Rules are configured in `config.yml` and require a restart. Permissions are listed in `plugin.yml`.

**Not included:** `/rtp`, kits/cooldowns, nicknames, AFK detection and a border management GUI. For those choose a compatible established essentials plugin after testing on Arclight. Avoid duplicate command ownership: decide which plugin supplies each command and configure aliases/permissions accordingly. Suggested *goals*, not implemented settings: 5-minute AFK threshold; starter kit every 24 hours; RTP 500–5000 blocks with a 5-minute cooldown and safe/claim-aware landing. The vanilla world border can be configured by an operator (a size of 10000 is roughly a 5000-block radius around its center); test world and coordinate assumptions first.

## 4. Moderation and security

`/admin` is operator-only (`brineland.admin`) and currently controls only time, weather, outlaw spawning and structure scattering. Ban/tempban, mute, kick, jail, freeze, vanish, live inventory inspection, plugin-management, detection and punishment panels are **not implemented** by Brineland. Use established, version-compatible moderation/permissions plugins, grant staff only needed permissions, and test each command on a separate test server.

Anti-cheat and anti-xray are not provided by this plugin. Consider [Grim](https://github.com/GrimAnticheat/Grim) for Java detection and use alerts/review without automatic punishment initially. Verify support for this exact hybrid and Bedrock clients; Geyser players may be exempt. Paper's [anti-xray documentation](https://docs.papermc.io/paper/anti-xray/) describes `config/paper-world-defaults.yml`, `anticheat.anti-xray.enabled: true` and engine modes; test whether your Arclight build implements it before relying on it. Start with mode 1 to assess overhead. Back up settings and restart.

Use [CoreProtect](https://docs.coreprotect.net/) or a compatible alternative for block-change logging and rollback; check that plugin-placed structures are recorded, preview rollbacks, and back up first. The plugin does not perform grief logging or rollback itself.

Prefer `online-mode=true`. Offline mode allows name impersonation; this plugin has **no login/register protection**. If an offline-mode setup is unavoidable, use a maintained authentication solution proven compatible with the exact version, protected proxy/network and hashed passwords; changing authentication mode may change player identities and data, so back up and plan migration first. Never put credentials in chat or public files.

## 5. NPCs, events and engagement

Citizens, Shopkeepers and Sentinel are separate projects; this plugin does not create traders, sheriff wanted levels, NPC quest interactions or hostile Sentinel NPCs. Test exact compatibility before installation. Sentinel is not automatically able to use Brineland's marked-stick guns. Holograms, leaderboard displays and multiplayer sleep are not included; use compatible plugins or vanilla settings after validating your version. The `/rules` chest and `/warp` chest are included.

## 6. Cross-play and Discord

- Test [ViaVersion](https://github.com/ViaVersion/ViaVersion/wiki/Installation) for version bridging; check the exact supported versions and avoid promising every client works on a hybrid server.
- For Bedrock, install a compatible [Geyser](https://geysermc.org/wiki/geyser/setup/?host=self&platform=paper), allocate the required UDP port through your host, and use [Floodgate](https://geysermc.org/wiki/floodgate/setup/) if Bedrock players need to connect without a Java account. Do not disable online mode just to use Floodgate. Verify UUID/account continuity and resource-pack compatibility before inviting players.
- For two-way chat use [DiscordSRV](https://docs.discordsrv.com/installation/initial-setup/) or another compatible bridge, configure its bot and linked channel, and test both directions. Keep the bot token secret and rotate it if exposed. Do not send it in this chat.

## 7. Test before launch

On a test copy: confirm plugin enabled in the startup log; test permissions, `/guns`, all recipes and reload, player combat/claims, `/warp`, `/rules`, `/admin`, TPA and homes. Spawn zombies/husks/skeletons at night in Survival, watch size/range/horse behavior, then visit suitable flat land beyond spawn and inspect structures. Restart to check persistence. Verify pack from first and third person; test memory, TPS and player counts. Confirm behavior with Citizens, economy, region protection, Geyser and anti-cheat before production. Automated mock tests are not a live Arclight, multiplayer, security or financial audit.

## Schematic limitation
The user-provided demo schematic is a 151×80×73 asset showcase containing 535 block entities, including signs and other stateful blocks. This release does **not** import or paste it. The procedural four-building frontier village is not the full requested collection of furnished houses and variants. Splitting, licensing, preserving block-entity data, claim-safe placement and live compatibility tests are still needed.
