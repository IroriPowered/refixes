---
title: "Troubleshooting"
order: 3
published: true
---

`[Refixes]` marks plugin and startup messages. `[Refixes-Early]` marks early patch messages during play. Some messages have neither prefix. `<...>` stands for changing or omitted text.

## Startup errors

These stop startup. Invalid `config.json` stops startup when the plugin loads.

| Message | What to do |
| --- | --- |
| `[Refixes] Malformed Refixes config at <path>: <details>` | Restore a backup or fix the JSON object in `Refixes.json` or `config.json`. |
| `[Refixes] <path>: Invalid Refixes config: Early must be a JSON object` | Make [`Early`](/mod/refixes/configuration#early-patches) an object in `config.json`. |
| `[Refixes] <path>: Invalid Refixes config: Early.<key> must be 0 (<meaning>) or a positive integer not greater than <maximum>` | Set the [queue value](/mod/refixes/configuration#outgoing-packet-queues) to a whole number from `0` to `<maximum>`. |
| `[Refixes] Refixes requires Fabric Mixin 0.17.5 or newer<...>` | [Update Hyinit](/mod/refixes/installing-refixes#installation) and remove extra Mixin JARs. |
| `Shared early classes do not match. Update Hyinit and Refixes together.` | Also remove duplicate Refixes JARs from `earlyplugins` and `mods`. |

## Startup warnings

Startup continues. Early patch warnings appear first in the console, then at the top of the plugin log. Other messages appear once.

**Versions and missing patches**

[Without Hyinit](/mod/refixes/installing-refixes#without-hyinit) lists the runtime features that run without early patches.

| Message | What to do |
| --- | --- |
| `[Refixes] Early patches are off because Hyinit <version> is older than 0.6.0.<...>` | Update Hyinit. `this Hyinit` means the version was unreadable. |
| `[Refixes] Early patches are off because Refixes was not loaded as an early plugin.<...>` | Check that your host starts Hyinit, not the server directly. |
| `[Refixes] Early patches are off because Hyinit's diagnostics call <method> failed: <error>.<...>` or `[Refixes] Early patches are off because Hyinit's diagnostics API cannot be loaded: <error>.<...>` | Report the stack trace and remove other JARs that bundle Hyinit or Mixin classes from `earlyplugins`. |
| `[Refixes] Early mixins disabled for Hytale <version>.<...>` | Check the previous line for the reason and the [compatibility table](/mod/refixes/installing-refixes#compatibility). |
| `[Refixes] Could not compare the Hytale <version> code with the code Refixes was built for (<error>).` | Download Refixes again after `Cannot compare the fingerprints`, otherwise report the stack trace. |
| `[Refixes] Hytale <version> is newer than <version>, the version this Refixes build was made for. Applied <n> patches<...>` | Update Refixes when available. |
| `[Refixes] Version gate overridden for Hytale <version> by OtherServerVersions=AllPatches. Applying configured mixins.` | Use a supported [version policy](/mod/refixes/installing-refixes#other-server-versions) to avoid startup failures. |
| `[Refixes-Early] Refixes Main Plugin is not installed or enabled! Some runtime fixes will not be applied.` | [Install](/mod/refixes/installing-refixes#installation) and enable the plugin. `Mixins.Diagnostics.HytaleServer` logs this. |
| `[Refixes] <feature> is off on this start. It <effect>, so it runs only on Hytale <versions><...>` | Update Refixes for your Hytale version. |
| `[Refixes] <feature> is inactive without its early mixins` | Enable the required [runtime support](/mod/refixes/patches#runtime-support-hooks) or [feature](/mod/refixes/patches#features) switch. |
| `[Refixes] Failed to apply fix: <feature>` | Fix the error in the stack trace or disable the feature. |

Skipped switches keep their configured values. JFR records them as `<switch>=false (needs <dependency>, which is off)`.

**Settings files**

Unknown keys do nothing and warn every start. Correct or delete them. No `config.json` changes are saved while any key is unknown. Duplicate keys use the last value.

| Message | What to do |
| --- | --- |
| `[Refixes] Refixes.json: Replaced invalid value <path>=<value> with the default` | Use `true` or `false` for switches. |

When early patches are off or `Refixes.json` is unwritable, invalid values log `Used the default for invalid value <path>=<value>. The file is unchanged on this start`.

**Shared instances and runtime settings**

| Message | What to do |
| --- | --- |
| `[Refixes] Mixins.Features.SharedInstanceStorage is not applied on this start, so Hytale would delete removed instance-shared- worlds.<...>` | Enable [storage protection](/mod/refixes/configuration#compatibility) on a matching build. Until then only removed world folders are kept. |
| `[Refixes] Mixins.Features.SharedInstanceStorage is not applied on this start and Runtime.Features.SharedInstances.ResetOnEmpty is on<...>` | Disable `ResetOnEmpty` to keep folders. Otherwise Hytale's removal rules can delete shared worlds. |
| `[Refixes] Mixins.Features.SharedInstances is inactive because Runtime.Compatibility.ExistingSharedInstances is off.<...>` | Enable `Runtime.Compatibility.ExistingSharedInstances` or disable `SharedInstances`. |
| `[Refixes] IncludedPrefixes entry "<entry>" matches no installed instance asset` | Match the case and `/` separators in `Shared instance assets`. |
| `[Refixes] Failed to pass config values to the early mixins, they will use their default values.` | Check `Early` and `Runtime.Features.SharedInstances`, then restart. |

## Runtime messages

**Watchdog**

| Message | What to do |
| --- | --- |
| `[Refixes] ========== WATCHDOG ALERT ==========` followed by `[Refixes] Reason: <reason>` | Check the reason and [thread dump](/mod/refixes/configuration#watchdog-diagnostics). |
| `[Refixes] World <world> did not respond for <n> seconds.<...>` | Check the repeating dump for the blocked world. |
| `[Refixes] Hytale's crash recovery reloads the default world, so the watchdog does not shut down the server` | [Watchdog Recovery](/mod/refixes/configuration#watchdog-recovery) gives the wait before shutdown. |
| `[Refixes] Shutdown cannot proceed. Forcing exit.` | Find what blocked shutdown before raising `ShutdownTimeoutMs`. Forced exit skips saves. |

**Connections**

| Message | What to do |
| --- | --- |
| `[Refixes-Early] Outgoing packet queue <limit> limit exceeded: pendingBytes=<n><...>` | A Netty QUIC player was disconnected. Raise [the queue limits](/mod/refixes/configuration#outgoing-packet-queues) or use `0` to disable one. |
| `Outgoing packet queue limit exceeded for <connection id>` | The same for Quiche, without counts. |

**Runtime features**

| Message | What to do |
| --- | --- |
| `Task took <time> ns: Refixes <feature> (queue <n> us, execution <n> us)` | Queue time is the delay before the world ran the task. Execution time includes waits during the task. If the warning repeats, check the named feature and compare a Flight Recorder capture for lock or GC pauses. |
| `[Refixes] <feature> failed and keeps running. Repeated failures are logged at most every 10 minutes` | Report the stack trace or disable the feature. |
| `[Refixes] Runtime.Compatibility.TickThrottledCleanup.LegacyCleanup is on.<...>` | Turn `LegacyCleanup` off once old saves have loaded and saved. |
| `[Refixes] <feature> stopped and stays off until the server restarts.<...>` | Update Refixes for this Hytale version or turn the feature off. |

A [Hybox](/mod/hybox) report ranks mods by CPU time if you suspect one of causing lag.

**Recovery and entities**

| Message | What to do |
| --- | --- |
| `[Refixes-Early] BlockSection#deserialize(): Quarantine failed. Corrupt section was not reset` | Make `mods/IroriPowered_Refixes/quarantine/block-sections/` writable or the section cannot load. |
| `[Refixes-Early] Corrupt block section of world '<world>' at chunk <x>,<z> section <y> was reset to empty<...>` | Restore a backup if you need the blocks. |
| `[Refixes-Early] Refixes TickSurvival: system <system> threw<...>` | Fix or remove the failing plugin, or disable `Mixins.Recovery.TickSurvival`. |
| `[Refixes-Early] Refixes TickSurvival: persistence system <system> failed to save<...>` | Check the stack trace for a full disk or faulty plugin component. |
| `[Refixes-Early] Refixes TickSurvival: persistence system <system> failed 3 times; letting the world crash<...>` | Fix the save failure before the world restarts. |
| `[Refixes-Early] An NPC with role <role> in world <world> tried to move by an invalid amount<...>` | Check the NPC role and movement mods. |
| `[Refixes-Early] A client skipped ahead in interaction <type><...>` | Frequent gaps suggest a faulty client or mod. |
| `[Refixes-Early] Skipped a block collision check in world <world><...>` or `[Refixes-Early] Skipped collision for empty/inverted collider box<...>` | For repeats, find the entity or mod sending invalid positions or hitboxes. |
| `[Refixes-Early] Ignored a queued entity removal (<reason>)<...>` | If other errors appear, report them with the mod list. |
| `[Refixes-Early] Dropped a <type> update for an entity this player cannot see<...>` or `Dropped a <type> removal<...>` | Check mods for updates sent to players who cannot see the entity. |
| `[Refixes-Early] An entity in world <world> is marked to despawn but has no despawn time<...>` | Check the saved entity and its mod. |

**Chunk loaders and view radius**

| Message | What to do |
| --- | --- |
| `[Refixes] Failed to load retained column <x>, <z> in <world>.<...>` or `[Refixes] Failed to load retained section <y><...>` | Repair or restore the chunk, or drop the loader with `/chunkloader remove`. |
| `[Refixes] Failed to load chunk loaders from <path>` | Fix or remove the file, restart and re-add missing loaders. |
| `[Refixes] Chunk loader registrations were not saved within 30 seconds, continuing without waiting: <details>` | Check the disk. Worlds in `<details>` may keep previous registrations. |

Failed loader loads retry after 1 second, doubling to 5 minutes. `viewradius-restore` failures need write access to `mods/IroriPowered_Refixes/`.

**Flight Recorder**

| Message | What to do |
| --- | --- |
| `[Refixes] Gauge <name> failed, its refixes.Metric events are skipped while it fails` or `[Refixes] Early patch counters failed<...>` | Report the stack trace. Other metrics keep recording. |
| `[Refixes] This Java runtime has no JDK Flight Recorder module (jdk.jfr), so Refixes records no JFR events` | Use a runtime with `jdk.jfr` or disable `Runtime.Diagnostics.JfrEvents`. |
