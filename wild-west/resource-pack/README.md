# Experimental gun-art pack

`frontier-arsenal.zip.base64` is the existing reference pack encoded as text for repository storage. To reconstruct the pack use:

```
base64 --decode frontier-arsenal.zip.base64 > Brineland-Frontier-Arsenal.zip
```

The GitHub Actions build does this and bundles the ZIP alongside the development JAR. This pack contains reference gun and bullet textures and item definitions; it has not been verified on an Arclight 26.3 client and does not provide the requested towns, entities, GUI, or turret art. It must be hosted and configured separately; the plugin does not distribute it automatically yet.
