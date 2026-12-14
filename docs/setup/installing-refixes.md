---
title: "Installing Refixes"
order: 1
published: true
---

## Installation

1. Install [Hyinit](https://github.com/IroriPowered/hyinit/releases/tag/0.6.0) 0.6.0 or newer.
2. Put `refixes-X.X.X.jar` in `earlyplugins`.
3. Start your dedicated server through Hyinit with `--accept-early-plugins`. Add the flag to your host's command or run `java -jar Hyinit-X.X.X.jar --accept-early-plugins --assets=../Assets.zip`.

Without the flag, Hytale asks for console confirmation and exits with code 1 when no console is attached. [Installing Hyinit](https://github.com/IroriPowered/hyinit/blob/main/docs/server-owners/installing-hyinit.md) covers launchers.

Before upgrading, read the [release notes](https://github.com/IroriPowered/refixes/releases).

### Without Hyinit

A Refixes JAR in `mods` without Hyinit runs only these runtime features:

- `Runtime.Correctness.CraftingManager`, `Runtime.Tuning.EntityDespawnTimer`, the watchdog, `Runtime.Features.ChunkLoader` and Flight Recorder events.
- `Runtime.Compatibility.ExistingSharedInstances`, which keeps only the folders of removed shared worlds while `ResetOnEmpty` is off.
- `Runtime.Recovery.UnknownBlockCleaner` and `Runtime.Compatibility.TickThrottledCleanup`, only on a Hytale version this JAR was built for.
- `PerPlayerHotRadius`, `IdlePlayerHandler` and `IdleWorldPause`, which notice changes by other sources by value only. See [Configuration](../reference/configuration.md#per-player-hot-radius).

`Refixes.json`, the `Early` settings, `AiTickThrottler` and shared instance storage stay off. Each enabled service and shared instance storage logs a warning.

## Compatibility

One JAR covers the Hytale release and pre-release listed in its `manifest.json`. Refixes picks the closest build at startup. [Other server versions](#other-server-versions) can override this.

| Hytale version | Early patches by default |
| --- | --- |
| Either version the JAR was built for | All enabled switches. |
| Newer in the same minor version | Only patches for unchanged code, except [exact-version switches](#exact-version-switches). |
| Earlier, newer minor or unreadable version | None. |
| Pre-release of a 0.8 patch, such as 0.8.1-pre.1 | None, even with an override. |
| Four-number release, such as 0.8.0.1 | None, even with an override. |

Pre-release hotfixes such as 0.9.0-pre.1.2 count with their build. From 0.9, a pre-release counts just before its release, so 0.9.0 and 0.9.1 are in the same minor version as 0.9.0-pre.1.1. A 0.10 pre-release counts as a newer minor version.

On newer servers the log lists skipped switches and reasons. Check [shared world storage](/mod/refixes/configuration#compatibility) before switching versions.

## Exact-version switches

These require a built-for version or its pre-release hotfix:

- All `Mixins.Recovery` switches.
- Runtime features that rewrite saves: `Runtime.Recovery.UnknownBlockCleaner` and `Runtime.Compatibility.TickThrottledCleanup`. Refixes logs when it skips them.
- Patches that delete, move or rewrite data: `Mixins.Correctness.StorageOrdering`, `RemovalSystem`, `WorldTransfer`, `Mixins.Optimizations.CodecMetadata`, `Mixins.Features.SharedInstanceStorage`, `SharedInstances`, `Mixins.Compatibility.AiTickThrottler` and `UnknownBlockCleaner`.

Other world-data switches can run on newer builds of the same minor version if the code matches: `Mixins.Correctness.ChunkSaveQueueOrder`, `ChunkSaveConcurrency`, `BlockChangeSaving`, `ChunkStoreSectionBackoffDeadlock`, `WorldOwnership`, `Mixins.Features.OriginRetention` and `Mixins.Tuning.WorldMapExistingTerrain`.

## Other server versions

Set `OtherServerVersions` at the top of `Refixes.json`. The default is `"SameMinorVersion"`. Case does not matter.

| Value | Early patches outside the built-for and checked versions |
| --- | --- |
| `"Never"` | None. |
| `"SameMinorVersion"` | Patches for unchanged code on newer builds of the same minor version. |
| `"AllNewerVersions"` | Extends the check to newer minor versions, except for world-data switches. |
| `"AllPatches"` | Tries every enabled switch from the first Hytale 0.8.0 pre-release onward, even on changed code. |

**`"AllPatches"` is unsupported and can prevent startup.** It overrides exact-version limits wherever early patches apply, including for runtime features that rewrite saves.

Hyinit checks that each patch's target code matches the build and its dependencies exist. If the check fails to run, all early patches stay off and the log says why.

## Settings files

Edit these files in `mods/IroriPowered_Refixes/`, then restart the server. Missing settings use their defaults.

| File | Contents |
| --- | --- |
| `config.json` | [Runtime services and patch values](/mod/refixes/configuration). |
| `Refixes.json` | [Early patch switches](/mod/refixes/patches) you change. |

Refixes saves all `config.json` keys at startup unless it finds unknown keys.

Refixes keeps unknown `Refixes.json` keys. When early patches apply, it removes entries it does not use and redundant defaults, after copying the original to `Refixes.json.bak`. This does not change which patches run.
