---
title: "Installing Refixes"
order: 1
published: true
---

## Installation

1. Install [Hyinit](https://github.com/IroriPowered/hyinit/releases/tag/0.6.0) 0.6.0 or newer with Fabric Mixin 0.17.5 or newer.
2. Put `refixes-X.X.X.jar` in `earlyplugins`.
3. Start your dedicated server through Hyinit with `--accept-early-plugins`. Add the flag to your host's command or run `java -jar Hyinit-X.X.X.jar --accept-early-plugins --assets=../Assets.zip`.

Without the flag, Hytale asks for console confirmation and exits with code 1 if there's no console. See [Installing Hyinit](https://github.com/IroriPowered/hyinit/blob/main/docs/server-owners/installing-hyinit.md).

Before upgrading, read the [release notes](https://github.com/IroriPowered/refixes/releases).

Without Hyinit, a Refixes JAR in `mods` runs only the runtime features in `config.json`. Features that rewrite saves require an [exact version](#exact-version-switches).

## Compatibility

One JAR covers both Hytale versions. Refixes picks the closest build at startup. See [Other server versions](#other-server-versions) for overrides.

| Hytale version | Early patches by default |
| --- | --- |
| Built for 0.8.0 and 0.9.0-pre.1 | All enabled switches. |
| Checked against 0.8.1 and 0.9.0-pre.1.1 | All enabled switches. |
| Newer in the same minor version, such as 0.8.2 or 0.9.0-pre.2 | Only patches for unchanged code, except [exact-version switches](#exact-version-switches). |
| Earlier, newer minor or unreadable version | None. |
| Pre-release of a 0.8 patch, such as 0.8.1-pre.1 | None, even with an override. |
| Four-number release, such as 0.8.0.1 | None, even with an override. |

Hotfixes count with their build, including pre-release hotfixes. From 0.9, a pre-release counts just before its release. For example, 0.9.0 and 0.9.1 are in the same minor version as 0.9.0-pre.1. A 0.10 pre-release counts as a newer minor version.

On newer servers the log lists skipped switches and reasons. `Early mixins disabled` means none apply. Update Refixes when a build for your server is available. Check [shared world storage](/mod/refixes/configuration#compatibility) before switching versions.

## Exact-version switches

These require a built-for or checked version or its hotfix:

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

**`"AllPatches"` is unsupported and can prevent startup.** It overrides exact-version limits, including for runtime features that rewrite saves, wherever early patches apply. It cannot enable patches on earlier builds, four-number releases or 0.8 patch pre-releases.

Hyinit checks that each patch's target code matches the build and its dependencies exist. If the check fails to run, all early patches stay off and the log says why.

## Settings files

Edit these files in `mods/IroriPowered_Refixes/`, then restart the server. Missing settings use their defaults.

| File | Contents |
| --- | --- |
| `config.json` | [Runtime services and patch values](/mod/refixes/configuration). |
| `Refixes.json` | [Early patch switches](/mod/refixes/patches) you change. |

Refixes saves all `config.json` keys at startup unless it finds unknown keys. It warns for each and leaves the file untouched.

Refixes lists unknown `Refixes.json` keys on every start and keeps them. It removes retired, merged or invalid entries only when early patches apply. It also removes redundant defaults from full switch lists once and logs the count. This does not change which patches run. It rewrites the file only for cleanup, first copying the original to `Refixes.json.bak`. It follows symlinks and preserves permissions.
