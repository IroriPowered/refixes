---
title: "Troubleshooting"
order: 3
published: true
---

`[Refixes]` marks plugin and startup messages. `[Refixes-Early]` marks early patch messages during play. Some messages have neither prefix. `<...>` stands for changing text.

## Startup errors

These stop startup. With early patches off, only an invalid `Refixes.json` fails the early checks. Invalid `config.json` stops startup when the plugin loads.

| Message | What to do |
| --- | --- |
| `[Refixes] Malformed Refixes config at <path>: <details>` | Restore a backup or fix the JSON object in `Refixes.json` or `config.json`. |
| `[Refixes] <path>: Invalid Refixes config: Early must be a JSON object` | Make [`Early`](/mod/refixes/configuration#early-patches) an object in `config.json`. |
| `[Refixes] <path>: Invalid Refixes config: Early.<key> must be 0 (<meaning>) or a positive integer not greater than <maximum>` | Set the [queue value](/mod/refixes/configuration#outgoing-packet-queues) to a whole number from `0` to `<maximum>`. |
| `[Refixes] Refixes requires Fabric Mixin 0.17.5 or newer` | If the version is unreadable or too low, [update Hyinit](/mod/refixes/installing-refixes#installation) and remove extra Mixin JARs. |
| `Shared early classes do not match. Update Hyinit and Refixes together.` | For missing shared instance storage patches, also remove duplicate Refixes JARs from `earlyplugins` and `mods`. |

## Startup warnings

Startup continues. Early patch warnings appear first in the console, then at the top of the plugin log. The console marks selected patches `[x]`. The log groups them under `[Refixes] Selected Mixin classes: <names>`. Other messages appear once.

**Versions and missing patches**

Runtime features can run without early patches. Follow [Installation](/mod/refixes/installing-refixes#installation) for launcher and JAR requirements.

| Message | What to do |
| --- | --- |
| `[Refixes] Early patches are off because Hyinit <version> is older than 0.6.0. Update Hyinit to 0.6.0 or newer.` | `this Hyinit` means the version was unreadable. |
| `[Refixes] Early patches are off because Refixes was not loaded as an early plugin. Put the Refixes JAR in earlyplugins and start the server with Hyinit to apply them.` | Check that your host starts Hyinit, not the server directly. |
| `[Refixes] Early mixins disabled for Hytale <version>. Refixes supports Hytale <supported version>. Update Refixes for this server version.` | Check the previous line for the reason and see [Compatibility](/mod/refixes/installing-refixes#compatibility). |
| `[Refixes] Could not compare the Hytale <version> code with the code Refixes was built for (<error>).` | Download Refixes again after `Cannot compare the fingerprints`, otherwise report the stack trace. |
| `[Refixes] Early.OutgoingQueueMaxBytes=<value> is below one asset part, so 2621453 is used. A smaller limit would disconnect every joining player.` | Replace `1` to `2621452` with at least `2621453` or `0` for unlimited. |
| `[Refixes] Hytale <version> is newer than <supported version>, the version this Refixes build was made for. Applied <n> patches whose Hytale code is unchanged, skipped <m>.` | Check the reasons beside skipped switches and update Refixes when available. |
| `[Refixes] Version gate overridden for Hytale <version> by OtherServerVersions=AllPatches. Applying configured mixins.` | Use a supported [version policy](/mod/refixes/installing-refixes#other-server-versions) to avoid startup failures. |
| `[Refixes] <switch> is off on this start because it needs <dependency>, which is off. Turn on <dependency> in mods/IroriPowered_Refixes/Refixes.json to use it.` | Enable the dependency or disable the switch. |
| `[Refixes] <switch> is on, but its patch does not exist for Hytale <version>, so it does nothing on this start.` | Turn off the optional switch to silence the warning. |
| `[Refixes] WARNING: could not update <path> (<error>). The selected patches are applied; the file keeps its previous content.` | Make `mods/IroriPowered_Refixes/` writable for both settings files. |
| `[Refixes-Early] Refixes Main Plugin is not installed or enabled! Some runtime fixes will not be applied.` | [Install and enable the runtime plugin](/mod/refixes/installing-refixes#installation) to resolve this `Mixins.Diagnostics.HytaleServer` warning. |
| `[Refixes] <feature> is off on this start. It <effect>, so it runs only on Hytale <versions>, the versions this Refixes build was made for. This server runs Hytale <version>.` | Update Refixes for your Hytale version before using features that rewrite saves. |
| `[Refixes] <feature> is inactive without its early mixins` | Enable the required [runtime support](/mod/refixes/patches#runtime-support-hooks) or [feature](/mod/refixes/patches#features) switch. |
| `[Refixes] Early patches are off because Hyinit's diagnostics <call> failed: <error>. Report this with the stack trace that follows, and remove other JARs that bundle Hyinit or Mixin classes from earlyplugins.` | Upgrading Hyinit alone does not fix a failed diagnostics call. |
| `[Refixes] Failed to apply fix: <feature>` | Fix the error in the stack trace and restart, or disable the feature. |

- `Early mixins disabled` follows a failed comparison and its stack trace. For unsupported earlier servers, the message ends with `Update Hytale to a supported version.` If you see `Early patches are off`, fix that first.
- Skipped switches keep their configured values. Missing dependencies appear under `Skipped switches` and in JFR as `<switch>=false (needs <dependency>, which is off)`.
- For `Runtime.Compatibility.TickThrottledCleanup`, look for `OtherServerVersions set to AllPatches turns it on.` Setting `OtherServerVersions` to `"AllPatches"` is unsupported and risks saved data.

**Settings files**

Unknown keys do nothing and warn every start. No `config.json` changes are saved while any key is unknown. Duplicate keys in one object use the last value and warn until fixed.

| Message | What to do |
| --- | --- |
| `[Refixes] Refixes.json: Replaced invalid value <path>=<value> with the default` | Use `true` or `false` for switches. |
| `[Refixes] Refixes.json: Removed retired settings: <paths>. They do nothing in this Refixes, see Removed settings in the docs for what replaces them` | No action for retired switches at their defaults. |
| `[Refixes] Refixes.json: Removed retired setting <path>=<value> (<reason>)` | Check [Removed settings](/mod/refixes/configuration#removed-settings) for replacements for changed switches. |
| `[Refixes] Refixes.json: Removed setting Mixins.Correctness.SetupPacing=false and set Mixins.Correctness.OutgoingQueueLimits=false (setup pacing is now part of Mixins.Correctness.OutgoingQueueLimits, which was off without it)` | Set `Mixins.Correctness.OutgoingQueueLimits` to `true` to enable limits with setup pacing. |
| `[Refixes] Refixes.json: Ignored unknown settings that stay in the file: <paths>` | Check [Patches](/mod/refixes/patches) and correct or delete unknown switches. |
| `[Refixes] Refixes.json: Used the last value of settings set more than once: <paths>` | Keep one entry per key. |
| `[Refixes] config.json: Ignored unknown setting that stays in the file: <path>` | Check [Configuration](/mod/refixes/configuration) and correct or delete unknown keys. |
| `[Refixes] Refreshed tokens are no longer written to <path>. Set Early.ExternalAuthFile in mods/IroriPowered_Refixes/config.json to that path if your launcher reads it.` | Delete `../.hytale-auth.json` only if your launcher does not need it. |
| `[Refixes] config.json: Removed retired settings: <paths>. They do nothing in this Refixes, see Removed settings in the docs for what replaces them` | No action for retired settings at their defaults. |
| `[Refixes] config.json: Removed retired setting <path> (<reason>)` | Check [Removed settings](/mod/refixes/configuration#removed-settings) for replacements for changed values. |
| `[Refixes] config.json: Runtime.Diagnostics.Watchdog.StallWorlds is now <worlds> from AutoRestartingWorldFilter, so the watchdog keeps logging stalls and thread dumps of those worlds` | Change the watched worlds or set `StallWorlds` to `[]` to stop these reports. |

When early patches are off or `Refixes.json` is unwritable, invalid values log `Used the default for invalid value <path>=<value>. The file is unchanged on this start`. Retired settings in either unsaved file repeat with `Ignored` instead of `Removed`. Grouped messages end with `The file is unchanged on this start`.

- `SetupPacing` set to `true` appears in the grouped warning. At `false` with queue limits on, the separate warning preserves the effective off state. Without pacing, limits would disconnect joining players.
- The token warning appears once per start when `Mixins.Compatibility.ServerAuthManager` refreshes tokens with `Early.ExternalAuthFile` empty and `../.hytale-auth.json` present.
- `StallWorlds` migrates only if empty and `AutoRestartWorlds` was on. See [Removed settings](/mod/refixes/configuration#removed-settings) for the empty filter and crash recovery rules. The migration repeats until saved.

| Message | What to do |
| --- | --- |
| `[Refixes] config.json: Runtime.Recovery.Watchdog.AutoRestartWorlds was on, but Refixes no longer restarts crashed worlds. Hytale's crash recovery handles a crashed world by the CrashRecovery block in that world's config.json in universe/worlds, and the default world without one by Defaults.CrashRecovery in the server config. These worlds now stay down after a crash: <worlds>. These worlds now shut down the whole server after a crash, at once or when their reloads run out: <worlds>. These worlds from AutoRestartingWorldFilter are not loaded, so their crash recovery was not checked: <worlds>. To keep what AutoRestartWorlds did, up to 5 reloads and then only that world stays down, add "CrashRecovery": {"Mode": "Reload", "MaxAttempts": 5, "Fallback": "None"} to the config.json of each of them. A CrashRecovery block without Fallback shuts down the server after 3 failed reloads` | Check each named world, including those not loaded, before the next crash. |
| `[Refixes] Refixes.json: This file is from a Refixes older than 0.6.0. Switches under their old names are not read and use their defaults. Start the server once with Refixes 0.6.1 to convert the file, or delete it` | Back up `mods/IroriPowered_Refixes/` before converting or deleting both settings files. |

The crash report checks `AutoRestartingWorldFilter` or all non-instance worlds for an empty filter. It checks the default world only with `ShutdownOnDefaultWorldCrash` off. A `CrashRecovery` mode of `None` leaves a world down. `Shutdown` as mode or `Fallback` stops the server. Empty lists are omitted. If every checked world reloads with fallback `None`, the report says so.

The notice waits in `mods/IroriPowered_Refixes/crash-recovery-notice.json` until worlds load, even after a failed start. It logs once, including after a plugin reload.

`Mixins.Crashfixes` and `Mixins.Helpers` trigger the conversion warning instead of unknown-key warnings for their contents. Convert both files through Hyinit on the matching server build or delete both and reapply your settings. Otherwise switches use defaults.

**Shared instances and runtime settings**

| Message | What to do |
| --- | --- |
| `[Refixes] Mixins.Features.SharedInstanceStorage is not applied on this start, so Hytale would delete removed instance-shared- worlds.` | Enable [storage protection](/mod/refixes/configuration#compatibility) on a matching build or only removed world folders are kept. |
| `[Refixes] Mixins.Features.SharedInstanceStorage is not applied on this start and Runtime.Features.SharedInstances.ResetOnEmpty is on` | Disable `ResetOnEmpty` to keep folders or Hytale can delete shared worlds. |
| `[Refixes] Mixins.Features.SharedInstances is inactive because Runtime.Compatibility.ExistingSharedInstances is off.` | Enable `Runtime.Compatibility.ExistingSharedInstances` or disable `SharedInstances`. |
| `[Refixes] Shared instance reset is inactive without Mixins.Features.SharedInstances` | Enable `Mixins.Features.SharedInstances` or disable `Runtime.Features.SharedInstances.ResetOnEmpty`. |
| `[Refixes] Shared instance prefix "<entry>" is in both IncludedPrefixes and ExcludedPrefixes, so it shares nothing` | Remove the prefix from one list. |
| `[Refixes] IncludedPrefixes entry "<entry>" matches no installed instance asset` | Match the case and `/` separators in `Shared instance assets`. |
| `[Refixes] Memory view-radius guard is inactive without Mixins.Compatibility.ServerViewRadius` | Enable `Mixins.Compatibility.ServerViewRadius` for `Runtime.Tuning.PerPlayerHotRadius.MemoryGuardEnabled`. |
| `[Refixes] Failed to pass config values to the early mixins, they will use their default values.` | Check `Early` and `Runtime.Features.SharedInstances` against [Configuration](/mod/refixes/configuration), then restart. |
| `[Refixes] Failed to load chunk loaders from <path>` | Fix or remove the unreadable file, restart and re-add missing loaders with `/chunkloader add`. |

## Runtime messages

**Watchdog**

| Message | What to do |
| --- | --- |
| `[Refixes] ========== WATCHDOG ALERT ==========` followed by `[Refixes] Reason: <reason>` | Check the reason and [thread dump](/mod/refixes/configuration#watchdog-diagnostics) for the default world crash or stall. |
| `[Refixes] World <world> did not respond for <n> seconds. The watchdog only reports it, neither Refixes nor Hytale restarts a stalled world.` | Check the repeating dump for the blocked world in `Runtime.Diagnostics.Watchdog.StallWorlds`. |
| `[Refixes] Shutting down the server after watchdog alert` | Check the alert for a stall or unrecovered crash with `ShutdownOnDefaultWorldCrash` on. |
| `[Refixes] Hytale's crash recovery reloads the default world, so the watchdog does not shut down the server` | Check [Watchdog Recovery](/mod/refixes/configuration#watchdog-recovery) for the wait before shutdown and how to change reloads. |
| `[Refixes] Shutdown cannot proceed. Forcing exit.` | Find what blocked shutdown before raising `ShutdownTimeoutMs` or disabling `HaltOnShutdownTimeout`. |

Forced exit uses code 1 without waiting for saves. Unsaved data can be lost.

**Connections**

| Message | What to do |
| --- | --- |
| `[Refixes-Early] Outgoing packet queue <limit> limit exceeded: pendingBytes=<n>, pendingPackets=<n>, requestedBytes=<n>, requestedPackets=<n>, maxBytes=<n>, maxPackets=<n> for <address>` | Check Netty QUIC counts for the disconnect, including exempt asset broadcasts. |
| `Outgoing packet queue limit exceeded for <connection id>` | Check the same limits for Quiche disconnects without counts. |
| `IPv6 is not available on this host, so the server listens on IPv4 only` | Enable IPv6 on the host if you need it. |

Raise `Early.OutgoingQueueMaxBytes` or `Early.OutgoingQueueMaxPackets`, or use `0` to disable a limit. For asset reloads keep `Early.OutgoingQueueBroadcastWaitMs` positive. An unknown packet size logs `Invalid outgoing packet size for <packet class>` instead. See [Outgoing packet queues](/mod/refixes/configuration#outgoing-packet-queues).

**Runtime features**

| Message | What to do |
| --- | --- |
| `Task took <time> ns: cc.irori.refixes.service.AiTickThrottlerService$$Lambda...` | If scans often take longer than a tick, disable `Runtime.Tuning.AiTickThrottler.Enabled`. |
| `[Refixes] <feature> failed and keeps running. Repeated failures are logged at most every 10 minutes` | Report the stack trace or disable the feature. |
| `[Refixes] Runtime.Compatibility.TickThrottledCleanup.LegacyCleanup is on. It unfreezes every loading NPC that has a freeze without a Refixes marker, including NPCs frozen with /npc freeze or by another mod. Turn it off once a save from Refixes 0.2.0 has loaded and saved.` | Logged on every start while `LegacyCleanup` is on. Turn it off once old saves have loaded and saved. |
| `[Refixes] <feature> stopped and stays off until the server restarts. This Hytale version lacks code it needs. Update Refixes for this Hytale version or turn the feature off` | Look for `(STOPPED)` in the refreshed patch list after Refixes undoes the changes. |
| `[Refixes] Failed to apply crafting manager fix. Repeated failures are logged at most every 10 minutes` | Report the stack trace from the bench check or disable `Runtime.Correctness.CraftingManager`. |
| `[Refixes] Could not queue the hot radius of <n> players in world <world>` or `[Refixes] Could not queue the hot radius restore of player <name> in world <world>, retrying every second` | Report the stack trace unless the world was stopping. |

Slow throttler scans need no action if TPS holds. Many freezes and steps can overrun a busy tick. If you suspect a mod of causing lag, a [Hybox](/mod/hybox) report ranks mods by CPU time.

`Per-player hot radius`, `Idle player handler`, `AI tick throttler` and `Idle world pause` retry failed periodic work on schedule. Look for `<feature> failed <n> more times since the last report, <total> in total`. Missing Hytale code stops the feature, not the world. `Runtime.Tuning.PerPlayerHotRadius` logs queue failures at most every 10 minutes.

**Recovery and entities**

| Message | What to do |
| --- | --- |
| `[Refixes-Early] BlockSection#deserialize(): Quarantine failed. Corrupt section was not reset` | Make `mods/IroriPowered_Refixes/quarantine/block-sections/` writable or the section cannot load. |
| `[Refixes-Early] Corrupt block section of world '<world>' at chunk <x>,<z> section <y> was reset to empty and will be saved empty. Its original data was quarantined at <path>` | Restore a backup if you need the blocks lost to `Mixins.Recovery.CorruptSectionReset`. |
| `Refixes TickSurvival: system <system> threw; aborted this system's tick after partial execution; commands it queued before the failure were applied and no rollback was performed.` | Fix or remove the failing plugin or disable `Mixins.Recovery.TickSurvival` for Hytale crash recovery. |
| `Refixes TickSurvival: persistence system <system> failed to save; keeping the world alive and retrying next save interval.` | Check the stack trace for a full disk or faulty plugin component. |
| `[Refixes-Early] An NPC with role <role> in world <world> tried to move by an invalid amount of <move>. It stays in place this tick.` | Check the NPC role and movement mods. |
| `[Refixes-Early] A client skipped ahead in interaction <type> (chain <id>): it sent step <n> while the server expected step <m>.` | Frequent gaps suggest a faulty client or mod rather than occasional lag. |
| `[Refixes-Early] Skipped a block collision check in world <world> for something with an invalid position <position> or movement <movement>` | For repeats, find the entity or mod sending invalid positions. |
| `[Refixes-Early] Ignored a queued entity removal (<reason>) for an entity that was already removed` or `... that belongs to a different world or store` | If other errors appear, report them with the mod list. |
| `[Refixes-Early] Dropped a <type> update for an entity this player cannot see` or `Dropped a <type> removal ...` | Check mods for updates sent to players who cannot see the entity. |
| `[Refixes-Early] An entity in world <world> is marked to despawn but has no despawn time, so it will not despawn.` | Check the saved entity and its mod for a missing despawn time. |

- `CorruptSectionReset` saves the section empty once and keeps one quarantine copy per set of bytes.
- `TickSurvival` can save partial changes. It names the likely plugin at most once per system every five minutes. Three save failures within five minutes crash the world.
- `Mixins.Recovery.MotionControllerBase`, `Mixins.Recovery.InteractionChain`, `Mixins.Recovery.InvalidCollisionData`, `Mixins.Correctness.EntityViewer` and `Mixins.Correctness.DespawnSystem` warn at most once a minute each. `EntityViewer` avoids `Entity is not visible!`. `Mixins.Correctness.CommandBuffer` warns once per removal reason.

**Chunk loaders and view radius**

| Message | What to do |
| --- | --- |
| `[Refixes] Failed to load retained column <x>, <z> in <world>. Retrying with backoff up to 5 minutes without logging each failure.` or `[Refixes] Failed to load retained section <y> of column <x>, <z> in <world>. Retrying with backoff up to 5 minutes without logging each failure.` | Check the stack trace, repair or restore the chunk, or drop the loader with `/chunkloader remove`. |
| `[Refixes] Failed to save chunk loaders for world <world>` | Make `mods/IroriPowered_Refixes/` writable. |
| `[Refixes] Chunk loader registrations were not saved within 30 seconds, continuing without waiting: <details>` | Check the disk and re-add missing loaders after restart with `/chunkloader add`. |
| `[Refixes] Failed to save max view radius <radius>, so it cannot be restored after an unclean shutdown` | Allow writes to `mods/IroriPowered_Refixes/viewradius-restore`. |
| `[Refixes] Failed to delete the saved max view radius, so it is applied again at the next start` | Delete `mods/IroriPowered_Refixes/viewradius-restore` before restart or reset `MaxViewRadius` afterwards. |

Each failed `/chunkloader` load retries independently after 1 second, doubling to 5 minutes. Success logs `Loaded retained column <x>, <z> in <world> after <n> failures` or `Loaded retained section <y> of column <x>, <z> in <world> after <n> failures`.

After a shutdown timeout, the loader save continues in the background. Worlds in `<details>` may keep previous registrations. Disabling or reloading the plugin waits without a timeout.

**Flight Recorder**

Other gauges keep recording if one fails.

| Message | What to do |
| --- | --- |
| `[Refixes] Gauge <name> failed, its refixes.Metric events are skipped while it fails` | Report the stack trace for this once-per-gauge warning. |
| `[Refixes] Early patch counters failed, their refixes.Metric events are skipped while they fail` | Report the stack trace from this one-time warning. |
| `[Refixes] This Java runtime has no JDK Flight Recorder module (jdk.jfr), so Refixes records no JFR events` | Use a runtime with `jdk.jfr` for [recordings](/mod/refixes/configuration#flight-recorder-events) or disable `Runtime.Diagnostics.JfrEvents`. |

**Assets and storage**

| Message | What to do |
| --- | --- |
| `Failed to decode asset: <category>, <path>, Failed to validate asset!` with `Key: Children` or `Key: SubCategories` | Remove `null` entries and give each child and subcategory a unique `Id`. |
| `Cannot restore the original role '<role>' of NPC mount` | Restore the missing or renamed role asset. |
| `The Migration chunk storage cannot load from cubic chunk storage (RocksDb). To use those chunks, set ChunkStorage to that provider.` or `The Migration chunk storage cannot save to cubic chunk storage (RocksDb). Set ChunkStorage to a single provider instead.` | Set `ChunkStorage` to the single provider holding the chunks, such as `{"Type": "RocksDb"}`. |
| `Could not migrate the chunk storage of world <world> from <old> to <new>. The world keeps its unchanged <old> chunk storage. <advice>` | Repair unreadable columns with `--verify-worlds` and `--recovery-mode` or restore a backup. |

- Creative categories in `Server/Item/Category/CreativeLibrary` fail to load for missing IDs marked `Can't be null!` or duplicates marked `...which must be unique!`.
- On dismount or load, NPCs keep the mount role if the original fails. Hytale retries each load.
- A world cannot start with `Migration` and `RocksDb` under `Loaders` or as `Saver`. To migrate, set `ChunkStorage` to the new provider and start the world.
- A failed migration restores the previous provider in `config.json` and opens the old storage. Singleplayer exits with code 12. Look in the backup directory's `migration` folder. For failed writes or backups, free disk space. After repair, change `ChunkStorage` again.
