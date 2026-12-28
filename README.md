# Refixes

Refixes is a Hytale server mod with bug fixes and optional optimizations. It continues the patches of Hyfixes and Hyzen Kernel.

Refixes 0.10.10 is built for Hytale 0.8.3 and 0.9.0-pre.2. [Compatibility](https://wiki.hytalemodding.dev/mod/refixes/installing-refixes#compatibility) says which patches run on other versions.

Early patches need [Hyinit](https://github.com/IroriPowered/hyinit/releases/tag/0.6.0) 0.6.0 or newer. [Without Hyinit](https://wiki.hytalemodding.dev/mod/refixes/installing-refixes#without-hyinit), a JAR in `mods` runs only the runtime features that need no early patches.

[Documentation](https://wiki.hytalemodding.dev/mod/refixes) · [Releases](https://github.com/IroriPowered/refixes/releases) · [Downloads](https://www.curseforge.com/hytale/mods/refixes) · [Support Discord](https://discord.gg/y5kTgtQtgX)

## Installation

1. Set up Hyinit to launch your server with `--accept-early-plugins`.
2. Put `refixes-X.X.X.jar` in the `earlyplugins` folder and start the server.
3. Change settings in `mods/IroriPowered_Refixes/`.

The [installation guide](https://wiki.hytalemodding.dev/mod/refixes/installing-refixes) has the details.

## Building

`bash scripts/fetch-hyinit.sh Hyinit.jar` fetches the pinned Hyinit and checks its SHA-256. With JDKs 25 and 27 installed, `./gradlew singleJar -PhyinitJar=Hyinit.jar` builds `build/bundle/refixes-X.X.X.jar` against the latest Hytale release and pre-release. To pin them, pass `-PhytaleVersion=<release> -PhytalePreVersion=<pre-release>`. For local server JARs, use `-PhytaleServerJar=<path> -PhytaleServerJarPre=<path>` instead. Building does not test the patches. [scripts/README.md](scripts/README.md) describes the porting worksheet and the checks of `scripts/verify.py`.

Before each release, search `README.md`, `docs/setup/installing-refixes.md` and `docs/reference/patches.md` for the old Hytale versions and the old Refixes version. Move the example versions 0.8.4 and 0.9.0-pre.3 of the Compatibility table to the next numbers. Nothing checks these examples.
