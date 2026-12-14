# Shooting-game foundation (experimental)

This branch starts the requested transition from Wild West survival to a PvP shooting game. It stops registering automatic bandit/outlaw conversion and automatic or manual structure placement, and removes the old admin controls and first-run migration that enabled them. The legacy implementation remains in the repository for now; this does not undo structures, remove previously spawned mobs, delete worlds, or edit existing plugin configuration. Back up the server and test a copy.

**Not ready for use:** This is only the first change. The resource pack still includes old mob textures; new guns, durability, skins, shop/NPCs, matchmaking, rounds, and the eight-map world are not yet implemented here. The current build still targets Paper API 26.3; compatibility with Paper 26.4 is not verified. Existing documentation below describes the old main branch and does not apply fully to this experimental branch.

