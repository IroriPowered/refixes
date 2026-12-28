---
title: "Installing Refixes"
order: 1
published: true
---

## Installation

1. Install [Hyinit](https://github.com/IroriPowered/hyinit/releases/tag/0.6.0) 0.6.0 or newer.
2. Put `refixes-X.X.X.jar` in `earlyplugins`.
3. Start your dedicated server through Hyinit with `--accept-early-plugins`. Add the flag to your host's command or run `java -jar Hyinit-X.X.X.jar --accept-early-plugins --assets=../Assets.zip`.

This applies when your host starts `HytaleServer.jar` with Hyinit in `earlyplugins`. Without `--accept-early-plugins` the server waits at `Press ENTER to accept and continue...` only when both its input and its output are a terminal, and in every other start, such as a service, a container, a panel, `> server.log` or `| tee`, it stops with exit code 1 after `[Hyinit] This server has no console to confirm early plugins. Add --accept-early-plugins to the start command to accept them.` and `java.lang.NullPointerException: Cannot invoke "java.io.Console.isTerminal()" because "console" is null`. A server started with `java -jar Hyinit-X.X.X.jar` asks nothing unless another early plugin brings its own class transformer. [Installing Hyinit](/mod/hyinit/installing-hyinit) lists the other ways to start Hyinit.

Before upgrading, read the [release notes](https://github.com/IroriPowered/refixes/releases).

### Without Hyinit

A Refixes JAR in `mods` without Hyinit runs only these runtime features:

- `Runtime.Correctness.CraftingManager`, `Runtime.Tuning.EntityDespawnTimer`, the watchdog, `Runtime.Features.ChunkLoader` and Flight Recorder events.
- `Runtime.Compatibility.ExistingSharedInstances`, which keeps only the folders of removed shared worlds while `ResetOnEmpty` is off.
- `Runtime.Recovery.UnknownBlockCleaner` and `Runtime.Compatibility.TickThrottledCleanup`, only on a Hytale version this JAR was built for.
- `PerPlayerHotRadius`, `IdlePlayerHandler` and `IdleWorldPause`. Without Hyinit they notice a change by another plugin only when the new value differs from the one Refixes set. See [Configuration](/mod/refixes/configuration#per-player-hot-radius).

Refixes does not read `Refixes.json` or the `Early` settings. The log shows what is off:

- `[Refixes] Early patches are off because Refixes was not loaded as an early plugin. Put the Refixes JAR in earlyplugins and start the server with Hyinit to apply them.`
- `[Refixes] AI tick throttler is inactive without its early mixins` when the throttler is enabled. It stays off.
- `[Refixes] Shared instance storage is inactive without its early mixins` and `[Refixes] Mixins.Features.SharedInstanceStorage is not applied on this start<...>` while `Runtime.Compatibility.ExistingSharedInstances` is on.
- `[Refixes] <service> runs in value-check mode because its Hyinit patches are not loaded` for each enabled radius or pause service.

## Compatibility

Refixes 0.10.10 is built for Hytale 0.8.3 and 0.9.0-pre.2. At startup it compares a server older than 0.9 with 0.8.3, and 0.9 or newer with 0.9.0-pre.2. [Other server versions](#other-server-versions) changes what runs on a version it was not built for.

| Hytale version | Early patches by default |
| --- | --- |
| 0.8.3, 0.9.0-pre.2 or a hotfix of it such as 0.9.0-pre.2.1 | All enabled switches available for that Hytale version whose requirements are met. |
| Newer in the same minor version, such as 0.8.4, 0.9.0-pre.3, 0.9.0 or 0.9.1 | Enabled switches whose Hytale code is unchanged, except [exact-version switches](#exact-version-switches). |
| Older, such as 0.8.2 or 0.9.0-pre.1.1 | None. |
| Newer minor version, such as 0.10.0-pre.1, or an unreadable version | None. |
| Pre-release of a 0.8 patch, such as 0.8.4-pre.1 | None, even with an override. |
| Four-number release, such as 0.8.3.1 | None, even with an override. |

What the log shows on other versions:

| Message | What to do |
| --- | --- |
| `[Refixes] Hytale <version> is newer than <target>, the version this Refixes build was made for. Applied <n> patches whose Hytale code is unchanged, skipped <m>.` followed by one line per skipped switch and its reason | Startup continues. Update Refixes when a build for your Hytale version is out. Skipped switches keep their values in `Refixes.json`. |
| `[Refixes] Early mixins disabled for Hytale <version>. Refixes supports Hytale 0.8.3 and 0.9.0-pre.2.<...>` after a line that gives the reason | No early patch runs. Use Hytale 0.8.3 or 0.9.0-pre.2, or a Refixes build for your version. |
| `One or more plugins are targeting a different server version.<...>` or `One or more asset packs are targeting an older server version.<...>` from Hytale | Refixes declares only 0.8.3 and 0.9.0-pre.2, so even a hotfix can trigger these warnings. Other mods can trigger them too. Unless `hytale.allow_outdated_mods` is set, Hytale logs the applicable warnings and notifies players with the outdated-mods permission when they enter a world. Refixes decides separately which patches run. |

Where the first or second message appears, `Mixins.Features.SharedInstanceStorage` does not run. With `Runtime.Compatibility.ExistingSharedInstances` on, which is the default, Refixes keeps the folders of removed `instance-shared-` worlds and logs `[Refixes] Mixins.Features.SharedInstanceStorage is not applied on this start<...>`. If you use shared instance worlds, back them up and read [Compatibility](/mod/refixes/configuration#compatibility) before you change the Hytale version.

## Exact-version switches

These run only on Hytale 0.8.3, 0.9.0-pre.2 or a hotfix of 0.9.0-pre.2, unless `OtherServerVersions` is `"AllPatches"`. On other versions they stay off. When other patches run, the log names each enabled one with its reason:

- All `Mixins.Recovery` switches, with the reason `Recovery switches change how Hytale handles failures<...>`.
- `Mixins.Optimizations.FlockSensorGate`, with the reason `flock search filtering depends on Hytale <target>`.
- `Mixins.Optimizations.GeneratorBufferCapacity`, with the reason `generator buffer sizing depends on Hytale <target>`.
- Runtime features that rewrite saves: `Runtime.Recovery.UnknownBlockCleaner` and `Runtime.Compatibility.TickThrottledCleanup`, with `[Refixes] <feature> is off on this start. It <effect>, so it runs only on Hytale 0.8.3 and 0.9.0-pre.2<...>`.
- Patches that delete, move or rewrite data: `Mixins.Correctness.StorageOrdering`, `RemovalSystem`, `WorldTransfer`, `Mixins.Optimizations.CodecMetadata`, `SectionSerializationScratch`, `Mixins.Features.SharedInstanceStorage`, `SharedInstances`, `Mixins.Compatibility.AiTickThrottler` and `UnknownBlockCleaner`, with the reason `<...> switches that delete, move or rewrite world data apply only on Hytale <target>`.

Even with `"AllPatches"`, [`GeneratorBufferCapacity`](/mod/refixes/patches#optimizations) needs a compatible generator capacity API, and `SectionSerializationScratch` stays off on any version other than these. An unreadable Hytale version never allows early patches.

These world-data switches run on a newer version of the same minor version when their Hytale code is unchanged: `Mixins.Correctness.ChunkSaveQueueOrder`, `ChunkSaveConcurrency`, `BlockChangeSaving`, `ChunkStoreSectionBackoffDeadlock`, `WorldOwnership`, `Mixins.Features.OriginRetention`, `Mixins.Tuning.WorldMapExistingTerrain` and `WorldMapLookahead`. On a newer minor version with `"AllNewerVersions"` they stay off with the reason `<...> switches that write, load or order world data apply only on Hytale <minor> versions`.

## Other server versions

Set `OtherServerVersions` at the top of `Refixes.json`. The default is `"SameMinorVersion"`. Case does not matter.

| Value | Early patches outside the built-for and checked versions |
| --- | --- |
| `"Never"` | None. |
| `"SameMinorVersion"` | Patches for unchanged code on newer builds of the same minor version. |
| `"AllNewerVersions"` | Patches for unchanged code on newer minor versions too, except world-data switches. |
| `"AllPatches"` | Tries every enabled switch from the first Hytale 0.8.0 pre-release onward, even on changed code. |

**`"AllPatches"` is unsupported.** It applies every enabled patch without comparing the Hytale code. A patch that does not fit can stop the server at startup or later, when the patched code first loads. It lets enabled exact-version switches and runtime features that rewrite saves run on other versions the gate can override. When Refixes uses the override, it logs `[Refixes] Version gate overridden for Hytale <version> by OtherServerVersions=AllPatches. Applying configured mixins.` Hotfixes of 0.9.0-pre.2 need no override and do not produce this message.

On a newer version, Hyinit compares the Hytale code of each patch with the code Refixes was built for. If that comparison fails, all early patches stay off and the log shows `[Refixes] Could not compare the Hytale <version> code with the code Refixes was built for (<error>).` with a stack trace. Report it.

## Settings files

Edit these files in `mods/IroriPowered_Refixes/`, then restart the server. Missing settings use their defaults.

| File | Contents |
| --- | --- |
| `config.json` | [Runtime services and patch values](/mod/refixes/configuration). |
| `Refixes.json` | [Early patch switches](/mod/refixes/patches) you change. |

At startup Refixes writes every `config.json` key, so new settings appear with their defaults. If the file has a key Refixes does not know, it writes nothing and logs `[Refixes] config.json: Ignored unknown setting that stays in the file: <key>`. Fix or delete that key.

When early patches apply, Refixes tidies `Refixes.json` and first copies it to `Refixes.json.bak`. Refixes lists obsolete switches left at their old defaults together as `[Refixes] Refixes.json: Removed retired settings: <names>. They do nothing in this Refixes`. For a retired switch with a changed or invalid value, it logs `[Refixes] Refixes.json: Removed retired setting <name>=<value> (<reason>)`. In a file that has `OtherServerVersions` and all eight sections, it also removes switches set to their default and logs `[Refixes] Refixes.json: Removed <n> settings that equal their defaults<...>`. Unknown keys stay in the file and are logged as `[Refixes] Refixes.json: Ignored unknown settings that stay in the file: <keys>`. Which patches run does not change.
