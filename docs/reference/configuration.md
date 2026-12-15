---
title: "Configuration"
order: 1
published: true
---

Edit `mods/IroriPowered_Refixes/config.json`, then [restart the server](/mod/refixes/installing-refixes#settings-files). Cleaner, throttler and idle settings require `Enabled` in their section.

## Early Patches

`Early`

| Settings | Required switch in [Patches](/mod/refixes/patches) |
| --- | --- |
| `MaxSections*`, `UnloadDistanceOffset` | `Mixins.Tuning.ChunkStreaming` |
| `VanillaKeepSpawnLoaded` | `Mixins.Features.OriginRetention` |
| `CubicVerticalRadius` | `Mixins.Tuning.CubicVerticalRadius` |
| Per-search limits | `Mixins.Tuning.PathfindingLimits` |
| Per-tick limits | `Mixins.Experimental.PathfindingBudget` |
| `ShutdownSaveTimeoutSeconds` | `Mixins.Recovery.ShutdownSaveTimeout` |
| `BackgroundSaveWaitSeconds` | `Mixins.Correctness.ChunkSaveConcurrency` |
| `ExternalAuthFile` | `Mixins.Compatibility.ServerAuthManager` |

| Key | Default | Description |
|-----|---------|-------------|
| `MaxSectionsPerSecond` | `360` | Chunk sections per second for a remote player. |
| `MaxSectionsPerSecondLan` | `1280` | Sections per second for a LAN player. |
| `MaxSectionsPerSecondLocal` | `2560` | Sections per second for a local player. |
| `MaxSectionsPerTick` | `40` | Sections per player per tick for column storage. |
| `MaxSectionsPerTickCubic` | `120` | Sections per player per tick in worlds whose storage loads each section on its own, such as RocksDB. |
| `VanillaKeepSpawnLoaded` | `true` | Keeps column X 0, Z 0 and sections 0 to 9 loaded. |
| `UnloadDistanceOffset` | `4` | Extra chunks beyond view radius for pending generation, not unloading. |
| `CubicVerticalRadius` | `4` | Sections kept above and below the player in worlds that load single sections. A small part of the next layer is loaded ahead of movement. `0` or at least the view radius keeps the full sphere. |
| `PathfindingMaxPathLength` | `200` | Nodes per NPC path. |
| `PathfindingOpenNodesLimit` | `200` | Open nodes per search. |
| `PathfindingTotalNodesLimit` | `900` | Discovered nodes per search. |
| `PathfindingMaxNewSearchesPerTick` | `8` | New searches per world tick. |
| `PathfindingMaxNodeExpansionsPerTick` | `600` | A* expansions per world tick. |
| `ShutdownSaveTimeoutSeconds` | `10` | Shutdown save timeout in seconds. |
| `BackgroundSaveWaitSeconds` | `5` | Minimum time between save starts for lighting, block tick and random tick changes to the same section. |
| `ExternalAuthFile` | `""` | Existing JSON file for refreshed external session tokens, relative to the server folder. |

**Upgrading `ChunkStreaming`.** If `MaxSectionsPerTickCubic` is missing, a `MaxSectionsPerTick` value other than the old default `40` also applies to cubic storage, including `0`. Set both limits explicitly to use different values. To keep a cap of `40` everywhere, set the cubic limit to `40` too.

**`BackgroundSaveWaitSeconds`** trades crash recovery for fewer writes. Raising it from `5` to `15` reduced disk writes by 12% in three-minute flights at view radius 12 on Hytale 0.8.1 and 0.9.0-pre.1.1. It also left more recent grass spread unsaved after a crash. Player and plugin edits marked for a normal save bypass this delay. It is not a deadline for writes to reach disk.

**`ExternalAuthFile`** is plain text with owner-only permissions and is not encrypted. Leave empty to write nothing.

**At `0` or below:**

- `MaxSections*` stops new sections.
- Per-search limits use the NPC role's limits.
- `PathfindingMaxNewSearchesPerTick` stops new searches except for exempt NPCs.
- `PathfindingMaxNodeExpansionsPerTick` and `ShutdownSaveTimeoutSeconds` have no limit.
- `BackgroundSaveWaitSeconds` removes the extra delay for background changes.

**Pathfinding.** Per-search limits can only lower role limits. Defaults match Hytale's `MaxPathLength`, `MaxOpenNodes` and `MaxTotalNodes`.

Per-tick limits are soft. Searches cost the role's requested expansion limit each tick, not actual expansions. The first search in a tick can exceed the remaining budget. Attacking NPCs and those with a marked target do not count.

**Shutdown.** The timeout covers store resource saves, not chunk saves. With `Mixins.Correctness.StorageOrdering` it also covers world config saves and indexed storage close.

### Outgoing packet queues

`Early` requires `Mixins.Correctness.OutgoingQueueLimits` for these settings. Limits apply per connection. Exceeding one disconnects the player. Raising limits uses more memory without increasing speed.

| Key | Default | Description |
|-----|---------|-------------|
| `OutgoingQueueMaxBytes` | `67108864` | Estimated queued bytes, 64 MiB by default, minimum `2621453` when enabled. |
| `OutgoingQueueMaxPackets` | `65536` | Queued packets. |
| `OutgoingQueueBroadcastWaitMs` | `120000` | Milliseconds an asset broadcast waits per asset for a player's queue to drain. |
| `OutgoingQueueBroadcastStallMs` | `30000` | Milliseconds a broadcast waits for a player who reads nothing. |

Smaller positive byte limits rise to one asset part with a startup warning. Invalid values stop startup whenever early patches apply, even with this switch off.

`0` disables the corresponding limit or check. A zero wait makes asset pack broadcasts count against limits. A player who stops reading can delay reloads for others by about the stall time.

### QUIC congestion window

`Early.QuicInitialCongestionWindowPackets` requires `Mixins.Tuning.QuicInitialCongestionWindow`. It sets quiche's initial congestion window, in packets, for every new QUIC connection. The default `0` keeps quiche's own value. The JVM option `-Drefixes.quic.initialCwndPackets=N` overrides the setting. An invalid value stops startup whenever early patches apply.

When enabled, the server logs `QuicInitialCongestionWindowPackets=N` on first use. A larger window can speed up setup on high-latency links but sends a larger initial burst. Leave it at `0` unless you have tested your network.

## Unknown Block Cleaner

`Runtime.Recovery.UnknownBlockCleaner`

**Removal is permanent.** Back up the world and check `Exclude` first. Only sections loaded while enabled are scanned. It has [exact-version limits](/mod/refixes/installing-refixes#exact-version-switches).

| Key | Default | Description |
|-----|---------|-------------|
| `Enabled` | `false` | Removes unknown blocks from loading chunk sections. |
| `ScanFluids` | `false` | Also removes unknown fluids. |
| `ScanContainers` | `false` | Also removes unknown container items. |
| `ScanPlayerInventories` | `false` | Also removes unknown items from players entering a world. |
| `Exclude` | `[]` | Case-sensitive ID prefixes to keep, such as `dynamicseasons:`. |
| `BudgetMs` | `10` | Milliseconds per pass, minimum 1, checked between sections. |
| `IntervalMs` | `50` | Milliseconds between passes, minimum 20. |

## Correctness

`Runtime.Correctness`

| Key | Default | Description |
|-----|---------|-------------|
| `CraftingManager` | `true` | Clears stale crafting bench bindings. |

## Tuning

### Entity Despawn Timer

`Runtime.Tuning.EntityDespawnTimer`

Enable either timer switch to affect new spawns. Items that cannot be picked up are skipped. `0` means permanent.

| Key | Default | Description |
|-----|---------|-------------|
| `ItemDespawnSeconds` | `300` | Dropped item lifetime in seconds. |
| `BlockEntityDespawnSeconds` | `300` | Loose block entity lifetime in seconds. |
| `ProjectileDespawnSeconds` | `60` | Projectile lifetime in seconds. |
| `AddTimerWhenMissing` | `false` | Adds timers to entities without one, which are normally permanent. |
| `OverrideExistingTimers` | `false` | Replaces existing timers. |

### AI Tick Throttler

`Runtime.Tuning.AiTickThrottler` requires `Mixins.Compatibility.AiTickThrottler`. Distant NPCs tick less often unless in or just after combat, changing AI state or targeting players. A chunk is 32 blocks. Throttle freezes are not saved. **Another plugin's freeze during throttling is saved.**

| Key | Default | Description |
|-----|---------|-------------|
| `Enabled` | `false` | Turns the throttler on. |
| `UpdateIntervalMs` | `150` | Milliseconds between scans, minimum 20 and preferably at most the longest tick interval. |
| `MaxCycleMs` | `30` | Milliseconds per scan for new freezes, `0` for unlimited. |
| `ScanShards` | `1` | Scans that new freezes are spread across, minimum 1. |
| `NearChunks` | `2` | Full tick rate within this many chunks, minimum 0. |
| `MidChunks` | `4` | Mid tick rate within this many chunks, at least `NearChunks`. |
| `FarChunks` | `6` | Far tick rate within this many chunks, at least `MidChunks`. |
| `MidTickSeconds` | `0.2` | Seconds between mid band ticks. |
| `FarTickSeconds` | `0.5` | Seconds between far band ticks. |
| `VeryFarTickSeconds` | `1.0` | Seconds between ticks beyond the far band. |
| `MinTickSeconds` | `0.05` | Minimum seconds between throttled ticks, never below the scan interval. |
| `MaxStepSeconds` | `1.0` | Maximum simulated step in seconds, `0` for uncapped. |
| `ActivationHysteresisChunks` | `0` | Extra chunks past a band before an NPC is first throttled. |
| `MaxUnfreezesPerTick` | `10` | NPCs resumed per scan, excluding newly exempt NPCs, minimum 1. |
| `MaxFreezesPerTick` | `20` | New freezes per scan, minimum 1. |
| `ThrottleExcludedNpcTypes` | `[]` | NPC types never throttled. |
| `ThrottleExcludeMounts` | `true` | Exempts ridden entities. |
| `ThrottleExcludeFlying` | `true` | Exempts flying NPCs. |
| `ThrottleExcludeAirborneOrDead` | `true` | Exempts airborne, falling or dead NPCs. |
| `StepWithoutPlayers` | `false` | Keeps NPCs active in empty worlds. |

With `StepWithoutPlayers` off, NPCs in empty worlds freeze immediately regardless of scan limits.

### Per Player Hot Radius

Falling TPS shrinks the ticking radius from `MaxRadius` toward `MinRadius`. Distant blocks and NPCs stop ticking until TPS recovers. A hot radius set by another plugin becomes the new upper limit.

With `MemoryGuardEnabled`, memory pressure lowers `MaxViewRadius` and lifts it back after recovery. Entity tracking and the clients follow each change, as with `/maxviewradius`. A value set by `/maxviewradius` or another plugin becomes the new baseline. After a restart, `mods/IroriPowered_Refixes/viewradius-restore` restores the baseline only if the saved server radius still matches a reduction made by the guard. If you see a warning about an older restore file, check `MaxViewRadius` in the server config.

Both work without Hyinit. With `Mixins.Compatibility.PlayerRadius` and `Mixins.Compatibility.ServerViewRadius`, Refixes sees every write by another source. Without them, it compares the current value with the value it last set. A write that sets that same value goes unnoticed, so Refixes may change it later.

| Key | Default | Description |
|-----|---------|-------------|
| `Enabled` | `true` | Turns the service on. |
| `CheckIntervalMs` | `5000` | Milliseconds between adjustments, minimum 1000. |
| `MinRadius` | `2` | Smallest hot chunk radius. |
| `MaxRadius` | `8` | Largest hot chunk radius. |
| `TPSLowFraction` | `0.75` | TPS fraction that gives the smallest radius. |
| `TPSHighFraction` | `0.90` | TPS fraction that gives the largest radius. |
| `MemoryGuardEnabled` | `false` | Lowers `MaxViewRadius` until memory pressure subsides. |
| `MemoryHeapThreshold` | `0.85` | Heap usage after GC that counts as pressure. |
| `MemoryMinViewRadius` | `2` | Lowest view radius the guard sets, minimum 1. |
| `MemoryViewDecreaseFactor` | `0.75` | View radius multiplier per step down. |
| `MemoryRecoveryWaitSeconds` | `60` | Seconds without pressure per step back up, minimum 1. |

### Idle Player Handler

Walking or turning the camera resets the timer. An idle player tracks entities only within the idle view radius. On wake, Refixes restores only the radii nobody else changed while the player was idle. A view radius set by `/player viewradius set` or the client stays.

It works without Hyinit. With `Mixins.Compatibility.PlayerRadius`, Refixes sees every write by another source. Without it, Refixes compares the current value with the idle value it set. A write that sets that same value goes unnoticed, so Refixes restores over it on wake.

| Key | Default | Description |
|-----|---------|-------------|
| `Enabled` | `false` | Turns the handler on. |
| `IdleTimeoutSeconds` | `90` | Seconds until idle, minimum 30. |
| `CheckIntervalSeconds` | `10` | Seconds between checks, minimum 5. |
| `ReduceViewRadius` | `true` | Lowers the view radius. |
| `IdleViewRadius` | `4` | Idle view radius, minimum 2. |
| `ReduceHotRadius` | `true` | Lowers the hot radius. |
| `IdleHotRadius` | `3` | Idle hot radius, minimum 2. |
| `ReduceMinLoadedRadius` | `true` | Reduces the radius for pending generation, not chunk unloading. |
| `IdleMinLoadedRadius` | `2` | Idle minimum loaded radius, minimum 2. |
| `MovementThreshold` | `0.5` | Blocks moved that reset the timer. |

### Idle World Pause

Worlds with loaders stay active when `Runtime.Features.ChunkLoader.Enabled` is `true`. Stopping this service undoes only its own pauses.

It works without Hyinit. Without `Mixins.Compatibility.IdleWorldPause`, Refixes remembers which worlds it paused. If another plugin pauses a world that Refixes already paused, a new chunk loader in that world or stopping this service unpauses it.

| Key | Default | Description |
|-----|---------|-------------|
| `Enabled` | `false` | Pauses empty worlds, including the default world and instances. |
| `CheckIntervalMs` | `10000` | Milliseconds between checks, minimum 1000. |
| `ExcludedWorlds` | `[]` | Exempt worlds, case-insensitive. |

## Chunk Loader

`Runtime.Features.ChunkLoader`

Loaders keep their column, sections 0 to 9 and sections registered with `/chunkloader add` loaded and ticking. Remove and re-add a loader to clear extra saved Y values.

| Key | Default | Description |
|-----|---------|-------------|
| `Enabled` | `true` | Enables `/chunkloader` and saved chunk loaders. |

| Command | Permission | Use |
|---------|------------|-----|
| `/chunkloader add` | `hytale.command.refixes.chunkloader.add` | Adds at your position or `x` and `z`, optionally with `y`, `label` and `world`. |
| `/chunkloader remove` | `hytale.command.refixes.chunkloader.remove` | Removes by position, `x` and `z` or `label`, optionally in `world`. |
| `/chunkloader list` | `hytale.command.refixes.chunkloader.list` | Lists loaders in your world or `world`. |

`--here` adds or removes loaders across your `/pos1` and `/pos2` selection.

## Shared Instance Worlds

`Runtime.Features.SharedInstances` requires `Mixins.Features.SharedInstances`, `Mixins.Features.SharedInstanceStorage` and `Runtime.Compatibility.ExistingSharedInstances`. Explicit names and instance keys take priority.

**Sharing changes consumable dungeons.** A shared breach reopens the same world with spent loot and enemies. If `ExcludedPrefixes` is `[]`, add `"Portals/"` for fresh breaches.

| Key | Default | Description |
|-----|---------|-------------|
| `IncludedPrefixes` | `[]` | Asset prefixes to share, or `[]` for all except exclusions. |
| `ExcludedPrefixes` | `["Portals/"]` | Asset prefixes to exclude from sharing. |
| `ResetOnEmpty` | `false` | Permanently deletes shared world data on removal for emptiness. |

**Back up before enabling `ResetOnEmpty`.** It deletes only `instance-shared-...` worlds that had players this run, are empty and have a `WorldEmptyCondition` removal rule. Crashes and shutdowns do not count. Without `Mixins.Features.SharedInstanceStorage`, Hytale's removal rules decide instead.

Use case-sensitive prefixes under `Server/Instances`, such as `Portals/Portals_Goblins`, with `/` as separator. `""` matches every asset. The longest prefix wins and ties exclude.

| `IncludedPrefixes` | `ExcludedPrefixes` | Shared |
|--------------------|--------------------|--------|
| `[]` | `["Portals/"]` | Every asset except portal and breach worlds |
| `["Portals/Portals_Goblins"]` | `["Portals/"]` | Only the goblin breach |
| `["Portals/"]` | `["Portals/"]` | Nothing, the tie excludes |

- The temple portal opens `Forgotten_Temple_Goblins`, which has its own `InstanceKey`, so Hytale already reuses one temple world and these lists do not affect it.
- `Regions/` affects `/instances spawn` and instance blocks, not the `Zone3_Taiga1` hub.

Saved shared worlds outside the rules load briefly at startup but get no new spawns. They stay on disk until you delete them.

## Compatibility

`Runtime.Compatibility`

| Key | Default | Description |
|-----|---------|-------------|
| `ExistingSharedInstances` | `true` | Preserves existing shared worlds that Hytale can delete when set to `false`. |

Without `Mixins.Features.SharedInstanceStorage` and with `ResetOnEmpty` off, Refixes warns and keeps only the folders on removal. **Hytale can then delete worlds marked `DeleteOnUniverseStart`.**

### Saved Throttler Cleanup

`Runtime.Compatibility.TickThrottledCleanup` works on entity load even without early patches, within [exact-version limits](/mod/refixes/installing-refixes#exact-version-switches). **Removing Refixes too soon leaves saved NPCs frozen.** Keep it installed with `CleanupFrozenEntities` on until affected chunks load and save once.

| Key | Default | Description |
|-----|---------|-------------|
| `CleanupFrozenEntities` | `true` | Clears freezes marked by Refixes. |
| `CleanupExcludedNpcTypes` | `[]` | NPC types skipped by marked cleanup. |
| `LegacyCleanup` | `false` | Also clears unmarked freezes on loading entities. Only very old Refixes saves have unmarked freezes. **It also unfreezes NPCs frozen with `/npc freeze`, the spawn page or another mod.** Turn it off once old saves have loaded and saved. |
| `LegacyCleanupExcludedNpcTypes` | `[]` | NPC types skipped by legacy cleanup. |

## Watchdog Diagnostics

`Runtime.Diagnostics.Watchdog`

Checks run every 5 seconds after the activation delay. `Enabled`, `ShutdownOnDefaultWorldCrash`, `HaltOnShutdownTimeout` or a nonempty `StallWorlds` list starts the watchdog.

| Key | Default | Description |
|-----|---------|-------------|
| `Enabled` | `true` | Reports default world stalls and crashes with thread dumps. |
| `DumpAllThreads` | `false` | Dumps all threads instead of just world threads. |
| `ActivationDelayMs` | `10000` | Milliseconds after all worlds load before checks start. |
| `ThreadTimeoutMs` | `30000` | Milliseconds without response before a world counts as stalled. |
| `StallWorlds` | `[]` | Other worlds to check for stalls, case-insensitive. |

`*` selects all except the default world and instances. The watchdog logs a thread dump of each stalled listed world every `ThreadTimeoutMs`. Neither Hytale nor Refixes restarts a stalled world.

## Watchdog Recovery

`Runtime.Recovery.Watchdog`

| Key | Default | Description |
|-----|---------|-------------|
| `ShutdownOnDefaultWorldCrash` | `true` | Shuts down if the default world stalls for `ThreadTimeoutMs`, stops or rejects tasks. |
| `HaltOnShutdownTimeout` | `false` | Forces exit when shutdown exceeds `ShutdownTimeoutMs`. |
| `ShutdownTimeoutMs` | `60000` | Milliseconds before forced exit. |

**`HaltOnShutdownTimeout` exits with code 1.** It skips remaining saves and shutdown hooks.

For crashes, Hytale uses the world's `CrashRecovery` block. Without one, only the default world uses the server's `Defaults.CrashRecovery`. Dedicated servers reload it unless configured otherwise or deleted on removal.

To keep reloading a world, add `"CrashRecovery": {"Mode": "Reload", "MaxAttempts": 5, "Fallback": "None"}` to its config. **Without `Fallback`, the server shuts down after `MaxAttempts` failed reloads, 3 by default.**

When Hytale reloads a crashed default world, the watchdog reports it with a thread dump. It waits `MaxAttempts` times the sum of `RetryDelaySeconds` and `ThreadTimeoutMs`, 105 seconds with defaults. With `ShutdownOnDefaultWorldCrash` on, it then shuts down the server if the world remains down. Stalls get no reload wait.

## Hytale settings without a patch

Pass these before `-jar`, for example `java -Dhytale.rocksdb.io_threads=8 -jar HytaleServer.jar`.

| Property | Default | Description |
|----------|---------|-------------|
| `hytale.rocksdb.io_threads` | `4` | RocksDB chunk loading and saving threads per world. |
| `hytale.protocol.compressionLevel` | Zstandard's default | Lower outgoing compression saves CPU but costs bandwidth, higher compression does the reverse. |
| `server.io.netty.eventLoopThreads` | processors times 2 | Network threads for deprecated `QUIC` only, not default `QUICHE`. |
| `java.util.concurrent.ForkJoinPool.common.parallelism` | processors minus 1 | Parallelism for chunk saves, fluid packets and world generation handoffs. |

Raise `hytale.rocksdb.io_threads` if chunk loads lag on fast disks with many scattered players.

With [`Mixins.Correctness.ChunkSaveConcurrency`](/mod/refixes/patches#correctness) off, concurrent saves per world follow `java.util.concurrent.ForkJoinPool.common.parallelism`, at least 8. On hosts with 9 or fewer processors, fast flight can exhaust memory with unsaved sections. Try `-Djava.util.concurrent.ForkJoinPool.common.parallelism=24`.

## Flight Recorder Events

`Runtime.Diagnostics`

| Key | Default | Description |
|-----|---------|-------------|
| `JfrEvents` | `true` | Enables JDK Flight Recorder events at startup. |

Read `Mods`, `Refixes` with the [jfr tool](https://docs.oracle.com/en/java/javase/25/docs/specs/man/jfr.html) or [JDK Mission Control](https://www.oracle.com/java/technologies/jdk-mission-control.html).

| Event | Fields | Written |
|-------|--------|---------|
| `refixes.Metric` | `name`, `kind`, `value` | Every 5 seconds. |
| `refixes.Action` | `category`, `message` | On `Watchdog`, `IdleWorldPause` or `PerPlayerHotRadius` actions. |
| `refixes.Setting` | `name`, `value` | At startup and at each recording chunk. |

A `counter` gives the change since the last event. Skip the first when recording starts late. A `gauge` gives the current value. Feature metrics appear only when their feature is enabled, and early patch counters only while their patch applies. Early counters include `Invalid NPC moves reset`, `Interaction sync gaps skipped` and `Invalid collision checks skipped`. With `Mixins.Diagnostics.PatchCounters`, `Patch <switch> reached` and `Patch <switch> effect` match `/patchcounters`. `PathfindingBudget deferrals` stays 0 without `Mixins.Experimental.PathfindingBudget`. Messages omit player names, IP addresses and file paths.
