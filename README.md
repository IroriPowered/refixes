# Refixes

Refixes is a Hytale server mod with bug fixes and optional optimizations. It continues the patches of Hyfixes and Hyzen Kernel.

Each JAR targets the Hytale release and pre-release recorded in its manifest. See [Compatibility](https://wiki.hytalemodding.dev/mod/refixes/installing-refixes#compatibility) for other versions.

Refixes requires [Hyinit](https://github.com/IroriPowered/hyinit/releases/tag/0.6.0) 0.6.0 or newer.

[Documentation](https://wiki.hytalemodding.dev/mod/refixes) · [Releases](https://github.com/IroriPowered/refixes/releases) · [Downloads](https://www.curseforge.com/hytale/mods/refixes) · [Support Discord](https://discord.gg/y5kTgtQtgX)

## Installation

1. Set up Hyinit to launch your server with `--accept-early-plugins`.
2. Put `refixes-X.X.X.jar` in the `earlyplugins` folder and start the server.
3. Change settings in `mods/IroriPowered_Refixes/`.

See the [installation guide](https://wiki.hytalemodding.dev/mod/refixes/installing-refixes) for details.

## Building

`bash scripts/fetch-hyinit.sh Hyinit.jar` fetches the verifier pinned in `gradle.properties` and checks its SHA-256. With JDKs 25 and 27 installed, `./gradlew singleJar -PhyinitJar=Hyinit.jar` builds `build/bundle/refixes-X.X.X.jar`. Gradle resolves the latest release and pre-release from Hytale Maven and records both in `META-INF/MANIFEST.MF` (`Hytale-Release` and `Hytale-Pre-Release`). To reproduce a build, pass `-PhytaleVersion=<release> -PhytalePreVersion=<pre-release>`. For local server JARs, use `-PhytaleServerJar=<path> -PhytaleServerJarPre=<path>` instead. Hyinit writes fingerprints for these exact server JARs. Building does not verify that the patches still behave correctly.

[scripts/README.md](scripts/README.md) describes the porting worksheet and the live checks of `scripts/verify.py`.
