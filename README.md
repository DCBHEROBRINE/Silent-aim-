# Brineland Wild West — development build

**The old `Brineland.jar` was invalid:** it contained a `plugin.yml` referring to `me.brineland.Brineland`, but the class was absent. Do not use artifacts from earlier runs named `Brineland`. The active source is in [`wild-west/`](wild-west/); the older root `src/main/resources/plugin.yml` is retained for history and is not packaged into the new plugin.

## Download the correct test JAR
1. Open this repository's **Actions** tab.
2. Choose the latest successful **Build Wild West development plugin** run on **main**.
3. Under Artifacts, download **Brineland-Wild-West-DEVELOPMENT** and extract the ZIP.
4. Use the included `BrinelandWildWest.jar` on a **test server**. Stop the server first and move the old `Brineland.jar` out of `plugins/`; do not remove worlds or plugin data. Do not run both plugin versions together.
5. Start the server and check `/plugins`. If it fails, collect the new `logs/latest.log`, including the first error and `Caused by` lines.

This is **unfinished** and not production-ready. It has not been verified on a live Arclight server. See [`wild-west/README.md`](wild-west/README.md) for implemented features, disabled experimental systems, limitations, permissions, recipes, build instructions and safe testing information. Vault bounties require Vault and a separate compatible economy provider; they are disabled by default.

From the repository root, `mvn clean verify` builds the `wild-west` module rather than producing the broken old root JAR. GitHub Actions checks the plugin descriptor's main class exists before uploading an artifact.
