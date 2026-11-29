# SHADOW LAUNCHER (Android)

Kotlin + Jetpack Compose Minecraft: Java Edition launcher. Red/black theme (#080808 / #E50914 / #8B0000),
background derived from your key art with a dark scrim behind all UI.

## Status — read this first
**Implemented and wired to real services (no fake progress):**
- Mojang version manifest (≥ 1.8.9; snapshots toggle), real downloads of version JSON, client jar, libraries,
  asset index and every asset object — parallel, SHA-1/size verified, retried, true byte progress + speed, cancel.
- PLAY = verify/repair all files → refresh Microsoft token → compatibility checks → build the exact launch command → start game process.
- Fabric (official meta API, no Java needed). Forge & NeoForge (official installers, run through the engine).
- Separate profiles (own saves/mods/resourcepacks/screenshots dirs), recent versions, version selector.
- Microsoft → Xbox → XSTS → Minecraft login via OAuth **device code** (no passwords ever touch the app).
  Accounts in Keystore-backed EncryptedSharedPreferences. Ownership check; no offline/cracked mode.
- Library: screenshot gallery, resource-pack & mod import (Storage Access Framework, no storage permission), crash/log viewer.
- Settings: accent themes, language (en/es per-app locale), RAM slider capped to device, low-end profile, render scale,
  Java runtime import (tar.xz/tar.gz), storage location/usage/cleanup, notifications, Discord, About.
- Device/version compatibility gating with clear messages (RAM, arm64, GLES 3.0, Java major).

**NOT included — and I could not fake it:** the **game engine** `libshadowjvm.so`: a JVM host + OpenGL ES→GL bridge +
LWJGL/GLFW input layer. This is what lets Minecraft Java render on Android (the part PojavLauncher/ZalithLauncher spend years on).
Without it, PLAY downloads/verifies everything and then reports "Game engine not bundled". See "Game engine".

**Build verification:** this source archive has not been compiled or run in this environment because Android SDK / Android build-tools are not installed. The Compose extended icon dependency has been included. No APK is included in this archive. A successful Gradle build still needs to be run in Android Studio.

## Build
1. Open the `ShadowLauncher` folder in Android Studio (Koala+), let Gradle sync. This archive includes the Gradle wrapper properties but not the wrapper JAR/scripts; if Android Studio does not generate them automatically, use an installed Gradle 8.7+ and run `gradle wrapper --gradle-version 8.7`.
2. Microsoft sign-in needs *your* Azure app: portal.azure.com → App registrations → New → "Personal Microsoft accounts only";
   Authentication → enable **Allow public client flows**; copy the Application (client) ID into `gradle.properties` → `MS_CLIENT_ID=`.
   Mojang also requires new apps to be approved for Minecraft services (https://aka.ms/AppRegInfo); until approved, login_with_xbox returns 403.
3. Set `DISCORD_URL` in `gradle.properties`.
4. `gradle assembleDebug` (or `./gradlew assembleDebug` after generating the wrapper) → `app/build/outputs/apk/debug/app-debug.apk`. This APK is only the launcher shell unless the native game engine is supplied.

## Game engine
Drop an arm64 `libshadowjvm.so` in `app/src/main/jniLibs/arm64-v8a/` exporting the two JNI functions listed in that folder's README
(`useLegacyPackaging` is on so it lands in `nativeLibraryDir`). Options: build one from the LGPL-3.0 PojavLauncher / ZalithLauncher
sources (respect LGPL: keep their notices and offer their source), or write your own. Then import Java 8/17/21 arm64 runtimes in Settings.
The game runs in its own `:game` process (a JVM can't be created twice in one process).

## Layout
`data/` network, downloader, versions, auth, profiles · `game/` runtimes, checks, launch args, JNI bridge, GameActivity ·
`ui/` theme, ViewModel, screens · `res/drawable-nodpi/shadow_bg.jpg` = your artwork.

## Licensing
Unofficial; not affiliated with Mojang/Microsoft. Requires a purchased Java Edition account. Don't redistribute Minecraft files.
