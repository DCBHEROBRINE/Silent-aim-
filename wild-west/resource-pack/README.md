# Brineland Wild West resource pack

The GitHub Actions artifact contains `Brineland-Frontier-Arsenal.zip`. It contains 3D models and hand transforms for seven marked stick guns, bullet visuals, and replacement zombie, husk and skeleton textures. The mob replacements affect **all zombies, husks and skeletons** for pack users; vanilla packs cannot filter textures based on a plugin entity tag. Ordinary sticks and stone buttons retain their normal appearance.

Pack visuals and hand positioning still require a real Minecraft 26.3 client test. This pack is not automatically hosted or distributed; replace your hosted ZIP and update the SHA-1 in `server.properties` when changing the pack. It does not provide custom towns or full turret visuals.

The stored ZIP is base64-encoded as `frontier-arsenal.zip.base64`; the build decodes it. To rebuild the 3D models and zombie skin, install Python Pillow, then run `python3 tools/build_visuals.py` from this folder.
