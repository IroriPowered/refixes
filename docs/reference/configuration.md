---
title: "Configuration"
order: 1
published: true
---

Edit `mods/IroriPowered_Refixes/config.json`, then [restart the server](/mod/refixes/installing-refixes#settings-files). The unknown block cleaner, AI tick throttler, idle player handler and idle world pause do nothing until `Enabled` is `true` in their section.

## Early Patches

`Early`

| Settings | Required switch in [Patches](/mod/refixes/patches) |
| --- | --- |
| `MaxSections*`, `UnloadDistanceOffset` | `Mixins.Tuning.ChunkStreaming` |
| `Adaptive*` | `Mixins.Tuning.AdaptiveChunkStreaming` |
| `VanillaKeepSpawnLoaded` | `Mixins.Features.OriginRetention` |
| `CubicVerticalRadius` | `Mixins.Tuning.CubicVerticalRadius` |
| `GeneratorBufferRadius`, `GeneratorBufferMaxMiB`, `GeneratorBufferBiomePercent` | `Mixins.Optimizations.GeneratorBufferCapacity` |
| `WorldMapLookaheadChunks` | `Mixins.Tuning.WorldMapLookahead` |
| `TickWaitRecoveryTicks` | `Mixins.Tuning.TickWait` |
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
| `AdaptiveMinSectionsPerSecond` | `120` | Lowest adaptive rate for a remote player, in sections per second. |
| `AdaptiveInitialSectionsPerSecond` | `360` | Starting rate and temporary ceiling when the client reports a high packet queue. |
| `AdaptiveMaxSectionsPerSecond` | `2400` | Highest adaptive rate for a remote player, in sections per second. |
| `AdaptiveMaxSectionsPerTick` | `80` | Maximum sections per remote player per tick. |
| `AdaptiveBusyTickThresholdMs` | `25` | World tick busy time in milliseconds at which to reduce the rate. |
| `VanillaKeepSpawnLoaded` | `true` | Keeps column X 0, Z 0 and sections 0 to 9 loaded. |
| `UnloadDistanceOffset` | `4` | Extra chunks beyond view radius for pending generation, not unloading. |
| `CubicVerticalRadius` | `4` | Sections kept above and below the player in worlds that load single sections. A small part of the next layer is loaded ahead of movement. `0` or at least the view radius keeps the full sphere. |
| `GeneratorBufferRadius` | `16` | Radius in chunks, from 1 to 32, of biome data that `GeneratorBufferCapacity` aims to keep. At the default, `GeneratorBufferMaxMiB` limits the cache first. |
| `GeneratorBufferMaxMiB` | `16` | Estimated extra heap budget in MiB per generator cache. Refixes limits the number of containers, not the JVM's memory use. `0` removes the budget limit. With no limit, three V2 worlds together used about 125 MiB more heap on Hytale 0.8.3 and 220 MiB more on 0.9.0-pre.2. |
| `GeneratorBufferBiomePercent` | `32` | Share of `GeneratorBufferMaxMiB`, from 0 to 100, that goes to the Biome buffer. The rest goes to the BiomeDistance buffer. Any other value gives both buffers the same number of extra containers. |
| `WorldMapLookaheadChunks` | `0` | Largest radius in chunks of the map tiles that the world map of an unbounded world requests. Tiles at the edge still read the neighboring chunk columns. `0` keeps Hytale's radius. Only a value smaller than Hytale's radius changes anything. Hytale's own `WorldMap.ViewRadiusMax` in the server config also caps the radius. See [Patches](/mod/refixes/patches#tuning). |
| `TickWaitRecoveryTicks` | `0` | Number of light ticks, from 0 to 8, after a tick that took at least half the tick interval during which `TickWait` keeps Hytale's spin instead of sleeping. Larger values count as 8. |
| `PathfindingMaxPathLength` | `200` | Nodes per NPC path. |
| `PathfindingOpenNodesLimit` | `200` | Open nodes per search. |
| `PathfindingTotalNodesLimit` | `900` | Discovered nodes per search. |
| `PathfindingMaxNewSearchesPerTick` | `8` | New searches per world tick. |
| `PathfindingMaxNodeExpansionsPerTick` | `600` | A* expansions per world tick. |
| `ShutdownSaveTimeoutSeconds` | `10` | Shutdown save timeout in seconds. |
| `BackgroundSaveWaitSeconds` | `5` | Minimum time between save starts for lighting, block tick and random tick changes to the same section. |
| `ExternalAuthFile` | `""` | Existing JSON file for refreshed external session tokens, relative to the server folder. |

**Upgrading `ChunkStreaming`.** If `MaxSectionsPerTickCubic` is missing, a `MaxSectionsPerTick` value other than the old default `40` also applies to cubic storage, including `0`. Set both limits explicitly to use different values. To keep a cap of `40` everywhere, set the cubic limit to `40` too.

**`AdaptiveChunkStreaming`.** In `Refixes.json`, turn on `Mixins.Tuning.AdaptiveChunkStreaming` and leave `Mixins.Tuning.ChunkStreaming` off. Fixed limits take priority if both are on. Set the five `Early.Adaptive*` values in `config.json` to positive integers with `AdaptiveMinSectionsPerSecond` no higher than `AdaptiveInitialSectionsPerSecond` and the initial rate no higher than `AdaptiveMaxSectionsPerSecond`. `AdaptiveMaxSectionsPerTick` cannot exceed `238609294`. An invalid combination disables adaptive streaming for that start and logs a warning instead of substituting defaults.

**`BackgroundSaveWaitSeconds`.** In RocksDB worlds, a section changed only by lighting, block ticks or random ticks (such as spreading grass) is not saved again until `BackgroundSaveWaitSeconds` (5 by default) have passed since its previous save started. Such a change is therefore written at most about that long after it happens, and it is lost if the server process is killed before then. In kill tests on RocksDB worlds (Refixes 0.10.4, Hytale 0.8.2 and 0.9.0-pre.1.1, 10 trials per case), grass was made to spread in a section that had just been saved, and the server was killed 2 to 20 seconds after the spread began. With the default 5 seconds, a kill after 6, 9 or 12 seconds left most of the grass on disk in every trial, where 15 seconds lost all of it in every trial. A kill after 2 or 4 seconds lost all of it with either setting, and a kill after 20 seconds kept nearly all of it with either setting. Hytale alone does not mark such a section for saving and kept none of the grass in any trial at any tested delay.

The main world of a fresh server uses RocksDB. The wait does not apply to worlds that name the storage `Hytale`, which stock instance and portal worlds do. Older worlds keep the storage their world config names. In a 3-minute flight at view radius 12 on RocksDB, `15` against `5` wrote about 12% less to disk (-11.8% [-13.6, -10.0] on Hytale 0.9.0-pre.1.1, -12.4% [-15.6, -9.2] on 0.8.2, 3 runs per arm, one player, 4 GB heap). Player and plugin edits marked for a normal save bypass this delay. The wait limits when a save starts. It does not guarantee when the data reaches disk.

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

These `Early` settings need `Mixins.Correctness.OutgoingQueueLimits`. Each limit counts per player connection. A player who exceeds one is disconnected. On Quiche the log shows `Outgoing packet queue limit exceeded for <connection id>`. On Netty QUIC it shows `[Refixes-Early] Outgoing packet queue <limit> limit exceeded: pendingBytes=<n><...>`. Higher limits let more data wait in memory for a slow player. They do not send faster.

| Key | Default | Description |
|-----|---------|-------------|
| `OutgoingQueueMaxBytes` | `67108864` | Estimated queued bytes, 64 MiB by default. `1` to `2621452` is raised to `2621453`. `0` means no limit. |
| `OutgoingQueueMaxPackets` | `65536` | Queued packets. |
| `OutgoingQueueBroadcastWaitMs` | `120000` | Milliseconds an asset broadcast waits per asset for a player's queue to drain. |
| `OutgoingQueueBroadcastStallMs` | `30000` | Milliseconds a broadcast waits for a player who reads nothing. |

A positive `OutgoingQueueMaxBytes` below `2621453` is raised to `2621453` with `[Refixes] Early.OutgoingQueueMaxBytes=<n> is below one asset part, so 2621453 is used. A smaller limit would disconnect every joining player.` Invalid values stop startup whenever early patches apply, even with this switch off.

`0` disables the corresponding limit or check. With `OutgoingQueueBroadcastWaitMs` at `0`, an asset pack broadcast does not wait for slow players, and its packets count against their queue limits, so a slow player can be disconnected during a reload. A player who stops reading can delay reloads for others by about the stall time.

### QUIC congestion window

`Early.QuicInitialCongestionWindowPackets` requires `Mixins.Tuning.QuicInitialCongestionWindow`. It sets quiche's initial congestion window, in packets, for every new QUIC connection. The default `0` keeps quiche's own value. The JVM option `-Drefixes.quic.initialCwndPackets=N` overrides the setting. An invalid value stops startup whenever early patches apply.

With the switch on, the server logs `[Refixes-Early] QuicInitialCongestionWindowPackets=<n>: new QUIC connections start with a <n> packet congestion window` once when it starts listening. With `0` it logs `[Refixes-Early] QuicInitialCongestionWindowPackets=0: new QUIC connections keep quiche's default initial congestion window`. A value set while the switch is off logs `[Refixes] QuicInitialCongestionWindowPackets=<n> does nothing on this start because Mixins.Tuning.QuicInitialCongestionWindow is not applied.` A larger window can speed up setup on high-latency links but sends a larger initial burst. Leave it at `0` unless you have tested your network.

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

Nothing changes until `AddTimerWhenMissing` or `OverrideExistingTimers` is `true`. Then new spawns get the timers below. Items that cannot be picked up are skipped. `0` means permanent.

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

With `MemoryGuardEnabled`, memory pressure lowers `MaxViewRadius` and lifts it back after recovery. Entity tracking and the clients follow each change, as with `/maxviewradius`. A value set by `/maxviewradius` or another plugin becomes the new baseline. After a restart, `mods/IroriPowered_Refixes/viewradius-restore` restores the baseline only if the saved server radius matches a reduction made by the guard. If the log shows `[Refixes] Legacy viewradius-restore lists <saved> without a last applied value. Keeping MaxViewRadius <current>; check it manually`, the file is from an older Refixes. `<saved>` is the radius from before the memory guard lowered it. If `<current>` is not the radius you want, set `MaxViewRadius` in the server config.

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

Worlds with loaders stay active when `Runtime.Features.ChunkLoader.Enabled` is `true`. Instances with removal conditions also stay active, so that their timeouts run. Stopping this service undoes only its own pauses.

It works without Hyinit. Without `Mixins.Compatibility.IdleWorldPause`, Refixes remembers which worlds it paused. If another plugin pauses a world that Refixes already paused, a new chunk loader or removal condition in that world or stopping this service unpauses it.

| Key | Default | Description |
|-----|---------|-------------|
| `Enabled` | `false` | Pauses empty worlds, including the default world and instances without removal conditions. |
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

`Runtime.Features.SharedInstances` requires `Mixins.Features.SharedInstances`, `Mixins.Features.SharedInstanceStorage` and `Runtime.Compatibility.ExistingSharedInstances`. If a plugin supplies a world name, Hytale uses that name. Otherwise it uses the asset's `InstanceKey` if present. The sharing lists choose a world name only when neither is set.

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
- A `Regions/` prefix affects `/instances spawn` and instance blocks. It does not affect the Zone 3 Taiga portal of the hub. That portal opens the permanent world `zone3_taiga1_world`, which Hytale creates once and keeps.

Saved shared worlds outside the rules load briefly at startup but get no new spawns. They stay on disk until you delete them.

## Compatibility

`Runtime.Compatibility`

| Key | Default | Description |
|-----|---------|-------------|
| `ExistingSharedInstances` | `true` | Preserves existing shared worlds that Hytale can delete when set to `false`. |

Without `Mixins.Features.SharedInstanceStorage` and with `ResetOnEmpty` off, Refixes logs `[Refixes] Mixins.Features.SharedInstanceStorage is not applied on this start<...>` and keeps only the folders on removal. **Hytale can then delete worlds marked `DeleteOnUniverseStart`.**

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

When a world crashes, Hytale reads the `CrashRecovery` block of that world's config. A world without the block is not reloaded and stays down. Hytale logs `Removing world exceptionally: <world>` and nothing more. The default world is the exception. Without a block it uses `Defaults.CrashRecovery` of the server config, and on a dedicated server its mode is `Reload` unless you set another. A block without `Mode` also means `Reload`. In `Reload` mode a world with `DeleteOnRemove` is not reloaded, and Hytale logs `Skipping reload of crashed world '<world>' because it is set to delete on remove`.

To keep reloading a world, add `"CrashRecovery": {"Mode": "Reload", "MaxAttempts": 5, "Fallback": "None"}` to its config. **Without `Fallback`, the crash that follows `MaxAttempts` reloads, 3 by default, shuts down the server.** A world that stays up for 5 minutes after a reload starts the count again.

When Hytale reloads a crashed default world, the watchdog reports it with a thread dump. It waits `MaxAttempts` times the sum of `RetryDelaySeconds` and `ThreadTimeoutMs`, 105 seconds with defaults. With `ShutdownOnDefaultWorldCrash` on, it then shuts down the server if the world remains down. Stalls get no reload wait.

## Hytale settings without a patch

Pass these before `-jar`, for example `java -Dhytale.rocksdb.io_threads=8 -jar HytaleServer.jar`.

| Property | Default | Description |
|----------|---------|-------------|
| `hytale.rocksdb.io_threads` | `4` | RocksDB chunk loading and saving threads per world. |
| `hytale.protocol.compressionLevel` | Zstandard's default | Lower outgoing compression saves CPU but costs bandwidth, higher compression does the reverse. |
| `server.io.netty.eventLoopThreads` | processors times 2 | Network threads for the deprecated `QUIC` transport only. The default `QUICHE` does not use them. |
| `java.util.concurrent.ForkJoinPool.common.parallelism` | processors minus 1 | Size of Java's common thread pool. Hytale uses it for the chunk save limit, RocksDB background threads, pregeneration, fluid ticking and the building of chunk packets. |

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
