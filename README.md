# SHADOW LAUNCHER for Android

**SHADOW LAUNCHER** is a red-and-black branded Android launcher for Minecraft: Java Edition.

## Actual Minecraft Java engine

The APK build in this repository uses the branded Amethyst Android engine maintained in
[shadowboss092-design/Amethyst-Android](https://github.com/shadowboss092-design/Amethyst-Android),
branch `shadow-launcher-red-black`. That engine supplies the native JVM, Java runtimes integration,
renderers, input handling, audio, version installation, and mod-loader support required to run
Minecraft Java on Android.

This repository keeps the original custom Kotlin/Compose launcher implementation under `app/`
as project source/reference. The GitHub Actions APK workflow checks out the branded engine source
into a temporary `engine/` folder and builds the real Minecraft Java launcher from it. The engine
repository itself is not modified by this workflow.

## Build an APK

1. Open the **Actions** tab.
2. Select **Build SHADOW LAUNCHER (Minecraft Java)**.
3. Choose **Run workflow** (or push a change to `main`).
4. When the run succeeds, open that run and download the `SHADOW-LAUNCHER-APK` artifact.
5. Extract the ZIP and install the debug APK on a compatible Android device.

The workflow builds a debug APK only. A separate private signing key is required for a distributable
release build; never use a keystore committed to a public repository.

## Important notes

- A successful CI build confirms compilation, not that every phone can run every Minecraft version.
  Test on the target phone; performance depends on its CPU, GPU, Android version, and available RAM.
- Minecraft Java Edition requires a valid Microsoft/Minecraft account. This project does not provide
  Minecraft game files or accounts.
- Amethyst is licensed under LGPL-3.0. Its license notices and source attribution must be preserved.
  See the engine repository's `LICENSE` and credits for third-party components.
- This is an unofficial community project and is not affiliated with Mojang or Microsoft.
