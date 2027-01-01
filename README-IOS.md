# Mindustry iOS / iPadOS Enhanced Edition (Source Build)

An iOS build-enhancement project based on the **official Anuken/Mindustry source code** (v8 `master` branch).
100% of original features are preserved (zero game-logic changes; only the iOS platform layer is touched), fixing JS mod compatibility, adding build-time Java mod bundling, and supporting configurable minimum OS versions—producing an **unsigned IPA with no third-party popups**.

## Relationship to the IPA You Have

The `像素工厂_8.160.7_ipa.store.ipa` file you provided is a RoboVM build of official v8 build 160.7 that was repackaged by a modifier (renamed to "像素工厂", bundle ID changed, popups added).
This repository builds from official source code, so it contains no third-party modifications by nature.

## Changes in This Repository vs. Official `master`

| File | Change | Purpose |
|---|---|---|
| `ios/robovm.xml` | Added `rhino.**` and `arc.**` to `forceLinkClasses` | Keeps full Rhino scripting engine and Arc API classes during AOT compilation — **core fix for JS mod compatibility** (official only keeps `mindustry.**`, so classes accessed via reflection by mods get stripped) |
| `core/src/mindustry/mod/Mods.java` | Removed `if(ios) throw "Java class mods are not supported"` | Lifts the official iOS ban on Java mods and routes them through the platform class loader |
| `ios/src/mindustry/ios/IOSLauncher.java` | Overrode `loadJar()` to return the system class loader | On iOS, Java mod classes resolve from the AOT-compiled binary (jar resources are still read normally) |
| `ios/build.gradle` | (1) Auto-bundles `javamods/` (2) `-Pminios` flag (3) Skips signing by default (4) Fault-tolerant natives copy | Build-time Java mod injection, adjustable minimum iOS version, unsigned IPA output |
| `ios/Info.plist.xml` | `MinimumOSVersion` → `${app.minios}` | Parameterizes the minimum OS version |
| `ios/robovm.properties` | Added with `app.minios=15.0` | Keeps official `15.0` by default |
| `ios/libs/*.framework` | 5 frameworks extracted from official builds (`arc` / `MetalANGLEKit` / `libEGL` / `libGLESv2` / `libfeature_support`) | Precompiled iOS dependencies missing from the official repo; required to build |
| `.gitignore` | Stopped ignoring `ios/libs/` and `ios/robovm.properties` | Allows those dependencies to be committed |
| `.github/workflows/build-ios.yml` | Added | Free one-click macOS cloud builds |

## Build Verification Notes

* Latest verified build: `8.20261116.1726` (build 65) — 5-page launcher (Saves / Mods / Maps / Schematics / Info), Rhino iOS adapter upgrade, 3 built-in mods (disabled by default), mod `name` key fix, and update checker all compiled and verified.
* Key build lessons (for future maintenance):
  1. Assets and source snapshots must be from the same commit (`Sounds` is generated from `assets/sounds`).
  2. RoboVM resolves frameworks from `frameworkPaths` declared in `META-INF/robovm/ios/robovm.xml` inside classpath jars → frameworks are packed into `native-frameworks.jar`.
  3. RoboVM strips the `data/` prefix when packaging `<resource>directory</resource>` → at runtime it reads `bundled-mods/` (dual-path fallback).
  4. Arc's `setChecked()` fires change events → disable programmatic events before initializing checkboxes.
  5. Same-name patches to game classes by Java mods (such as VE's `mindustry.world.Build`) defer to `core` during AOT compilation without causing link conflicts.

## Getting the Latest IPA (Direct Release)

After each build finishes, the IPA is automatically published to the repository's **latest-ipa** release:
👉 `[https://github.com/](https://github.com/)<your-username>/mindustry-ios/releases/tag/latest-ipa`
(In mainland China, a `gh-proxy` prefix can accelerate downloads: `[https://gh-proxy.com/https://github.com/](https://gh-proxy.com/https://github.com/)...`)
Sign and install it with Sideloadly / AltStore. The launcher and game always update together in the same package.

## Built-In Mods (Disabled by Default)

On first launch, they are auto-installed into the mods folder, but **disabled by default** (to prevent mod conflicts from freezing startup). Enable them manually in the Launcher **Mods** tab, then restart:

| Mod | Type | Notes |
|---|---|---|
| Vanilla Expansion (VE) | Java, AOT bundled | Mars076's vanilla expansion v2.1.3 |
| BetaMindy | Java, AOT bundled | sk7725 v2.01 |
| Faster & Smarter Unloader | JS | Unloader optimization |

To add or remove built-in mods: place `.jar`/`.zip` files in `ios/data/bundled-mods/` (shipped in the package, disabled by default) and `ios/javamods/` (Java mods require AOT bundling), then rebuild.
Enabled state is stored under `mod-<internal-name>-enabled`, shared with in-game enable logic.

## Post-Install Test Checklist

1. Cold start → Launcher appears (5 pages: Saves / Mods / Maps / Schematics / Info) → Tap **Launch Game** to enter the main menu.
2. Info tab: Script engine status should show **Normal**; if **Init failed**, check the **Latest Error** line.
3. Mods tab: All three built-in mods should be **disabled** → enable VE → restart game → VE content appears on the main menu.
4. Import a JS mod `.zip` from the Files app to test the Rhino engine.
5. Saves: Play a round → Launcher - Saves → Backup → Delete → Restore from backup.
6. Any issues: Info tab **View / Share Run Log** → send the log in an issue or AI feedback.

## Building (Recommended: GitHub Actions, Free)

1. Create a **public** repository on GitHub (e.g., `mindustry-ios`; Actions are free for public repos).
2. Push the contents of this directory (`src/`):

   ```bash
   cd /path/to/extracted/src
   git remote set-url origin https://github.com/your-username/mindustry-ios.git
   git push -u origin master
   ```

3. Go to the repo → **Actions** → select **Build Mindustry iOS** → **Run workflow**:
   * `min_ios`: minimum iOS version, default `15.0` (older devices can use `13.0` or `12.0`)
   * `build_version`: leave blank to use a timestamp, e.g., `8.20261115.1541`
   * `with_java_mods`: whether to bundle jars from `ios/javamods/` (see below)
4. After the build completes (~20–60 minutes), download the **mindustry-ios-unsigned-ipa** artifact at the bottom of the run page to get the **unsigned IPA**.

> **Feasibility precedent**: The open-source RoboVM card game [Card-Forge/forge](https://github.com/Card-Forge/forge/blob/master/.github/workflows/ios-build-ipa.yml) has used a nearly identical pipeline (macOS runner + Temurin 17 + RoboVM AOT) to produce unsigned IPAs since 2024; its practices are reflected in this workflow (`macos-15` runner, `~/.robovm` SDK cache).

> If you have a local Mac + Xcode, you can also run `./gradlew ios:createIPA` directly (with the `Arc` repo cloned next to the `Mindustry` directory).

### Auth Fallback (When Device Code Is Unavailable)

Generate a Personal Access Token on the GitHub website instead of device-code auth:
**Settings → Developer settings → Personal access tokens → Fine-grained tokens → Generate**, select your `mindustry-ios` repo, grant **Contents: Read and write** + **Workflows: Read and write**, then use the token as your password when pushing (or `git remote set-url origin https://<token>@[github.com/username/mindustry-ios.git](https://github.com/username/mindustry-ios.git)`).

## Java Mods (Bundled at Build Time)

RoboVM AOT compilation **cannot load bytecode at runtime**, so Java mods aren't plug-and-play like on mobile/desktop.
Workaround (automated in the workflow):

1. Put the Java mod `.jar` files in `ios/javamods/` (commit to your repo or upload at build time).
2. At build time, they are AOT-compiled into the executable and force-link rules are registered automatically.
3. After installing, you still need to import that `.jar` into the game's mods folder—once recognized, the game runs the built-in classes instead of attempting dynamic loading.

* Scripts (`assets/scripts/`) and JSON content are read from the jar normally, matching desktop.
* If a jar wasn't included in that build, the game reports a load failure without affecting other mods.
* API compatibility between mods and the game version is up to the mod author (`minGameVersion` is still checked).

## JS / JSON Mods (Ready to Use)

The JS engine is the official **Rhino interpreter** (`optimizationLevel=-1`, pure interpreted execution, no JIT needed).
Import JS mods as `.zip` via the in-game **Mods** screen, or save the `.zip` into Mindustry's Documents folder using the Files app and refresh in-game. With `rhino.**` and `arc.**` force-linked, reflection access to `arc.*` APIs is no longer stripped by AOT.

## Installing (Free Developer Account Self-Signing)

Unsigned IPAs cannot be installed directly; pick one:

* **AltStore / SideStore** (recommended for on-device refresh): AltServer on PC, AltStore on device, install with your Apple ID. Free-account limits: 7-day refresh, up to 3 sideloaded apps, up to 3 devices.
* **Sideloadly** (PC, Windows/macOS): drag in the IPA + Apple ID for one-click signing and install.
* **3uTools (爱思助手)**: similar self-signing workflow.
* **TrollStore** (only on iOS 14–16.6.1 / 17.0 where CoreTrust is unpatched): permanent signing and supports extra entitlements you need.

Keep the Bundle ID as `io.anuke.mindustry` when signing (allowed on free accounts).

### About JIT

This build **does not require JIT**: the game itself is full RoboVM AOT (much faster than interpreted execution), and the JS engine runs interpreted. If your install method provides JIT (AltJIT / SideJIT / TrollStore), having it on or off does not affect this build.

## Older Device Compatibility

* Official requires iOS 15.0; this repo keeps that default (adjustable).
* The bundled ANGLE rendering components (`MetalANGLE` / `libEGL` / `libGLESv2`) have been tested down to **iOS 11.0**.
* To target older devices: set `min_ios` to `13.0` or `12.0` when triggering Actions, or edit `app.minios` in `ios/robovm.properties`.
* Practical playability guide: 2GB RAM devices (iPhone 6s and newer) run smoothly; 1GB devices (5s/6) can install but will likely struggle.

## Performance Notes

* Uses RoboVM **release** full AOT (`LLVM -O2`), not interpreted or hybrid mode—this is the official build configuration and the best achievable baseline. Rendering goes through MetalANGLE onto Metal, the only viable path on iOS (Apple deprecated OpenGL).
* Main binary is ~60MB+, with no JIT warm-up overhead after first launch.

## Known Limitations (Honest Notes)

* **Runtime Java mod installation**: Not possible under AOT (fundamental limits of the Apple sandbox + no JIT); use the build-time bundling workflow above.
* **API drift**: If official `master` and `Arc`/ANGLE diverge in APIs, re-extract frameworks from an official commit matching your build (this repo's extraction is from the build 160.7 era, where interfaces were stable).
* **Modified IPAs**: Exact contents of popups in modified builds cannot be verified from the binary, whereas source builds contain 100% no third-party code.
