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
| Per-search limits | `Mixins.Tuning.PathfindingLimits` |
| Per-tick limits | `Mixins.Experimental.PathfindingBudget` |
| `ShutdownSaveTimeoutSeconds` | `Mixins.Recovery.ShutdownSaveTimeout` |
| `ExternalAuthFile` | `Mixins.Compatibility.ServerAuthManager` |

| Key | Default | Description |
|-----|---------|-------------|
| `MaxSectionsPerSecond` | `360` | Chunk sections per second for a remote player. |
| `MaxSectionsPerSecondLan` | `1280` | Sections per second for a LAN player. |
| `MaxSectionsPerSecondLocal` | `2560` | Sections per second for a local player. |
| `MaxSectionsPerTick` | `40` | Sections per player per tick. |
| `VanillaKeepSpawnLoaded` | `true` | Keeps column X 0, Z 0 and sections 0 to 9 loaded. |
| `UnloadDistanceOffset` | `4` | Extra chunks beyond view radius for pending generation, not unloading. |
| `PathfindingMaxPathLength` | `200` | Nodes per NPC path. |
| `PathfindingOpenNodesLimit` | `200` | Open nodes per search. |
| `PathfindingTotalNodesLimit` | `900` | Discovered nodes per search. |
| `PathfindingMaxNewSearchesPerTick` | `8` | New searches per world tick. |
| `PathfindingMaxNodeExpansionsPerTick` | `600` | A* expansions per world tick. |
| `ShutdownSaveTimeoutSeconds` | `10` | Shutdown save timeout in seconds. |
| `ExternalAuthFile` | `""` | Existing JSON file for refreshed external session tokens, relative to the server folder. |

**`ExternalAuthFile`** writes plain text with owner-only permissions `rw-------` and follows symlinks. Unlike Hytale's store, this file is not encrypted. Leave empty to write nothing.

**At `0` or below:**

- `MaxSections*` stops new sections.
- Per-search limits use the NPC role's limits.
- `PathfindingMaxNewSearchesPerTick` stops new searches except for exempt NPCs.
- `PathfindingMaxNodeExpansionsPerTick` and `ShutdownSaveTimeoutSeconds` have no limit.

**Pathfinding.** Per-search limits can only lower role limits. Defaults match Hytale's `MaxPathLength`, `MaxOpenNodes` and `MaxTotalNodes`. If your file has `80` and `400` for open and total nodes, use `200` and `900` to restore defaults.

Per-tick limits are soft. Searches cost the role's requested expansion limit each tick, not actual expansions. The first can exceed the remaining budget. Attacking NPCs and those with a marked target do not count.

**Shutdown.** The timeout covers store resource saves, not chunk saves or the world stop save pass. It also covers world config saves and indexed storage close with `Mixins.Correctness.StorageOrdering`. The process can exit before a timed-out save finishes.

### Outgoing packet queues

`Early` requires `Mixins.Correctness.OutgoingQueueLimits` for these settings. Limits apply per Netty QUIC or Quiche connection. Exceeding one disconnects the player. Raising limits uses more memory without increasing speed.

| Key | Default | Description |
|-----|---------|-------------|
| `OutgoingQueueMaxBytes` | `67108864` | Estimated queued bytes, 64 MiB by default, minimum `2621453` when enabled. |
| `OutgoingQueueMaxPackets` | `65536` | Queued packets. |
| `OutgoingQueueBroadcastWaitMs` | `120000` | Milliseconds an asset broadcast waits per asset for a player's queue to drain. |
| `OutgoingQueueBroadcastStallMs` | `30000` | Milliseconds a broadcast waits for a player who reads nothing. |

Smaller positive byte limits rise to one asset part with a startup warning. Invalid values stop startup whenever early patches apply, even with this switch off.

`0` disables the corresponding limit or check. A zero wait makes asset pack broadcasts count against limits. Additions and removals bypass limits without waiting. A player who stops reading can delay reloads for others by about the stall time.

## Unknown Block Cleaner

`Runtime.Recovery.UnknownBlockCleaner`

**Removal is permanent.** Back up the world and check `Exclude` first. Only sections loaded while enabled are scanned. See [exact-version limits](/mod/refixes/installing-refixes#exact-version-switches).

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

`Runtime.Tuning.AiTickThrottler` requires `Mixins.Compatibility.AiTickThrottler`. Distant NPCs tick less often unless in or just after combat, changing AI state or targeting players. A chunk is 32 blocks.

Throttle freezes are not saved. **Another plugin's freeze during throttling persists and is saved.**

| Key | Default | Description |
|-----|---------|-------------|
| `Enabled` | `false` | Turns the throttler on. |
| `UpdateIntervalMs` | `150` | Milliseconds between scans, minimum 20 and preferably at most the longest tick interval. |
| `MaxCycleMs` | `30` | Milliseconds per scan for new freezes, `0` for unlimited. |
| `ScanShards` | `1` | Scans that new freezes are spread across. |
| `NearChunks` | `2` | Full tick rate within this many chunks. |
| `MidChunks` | `4` | Mid tick rate within this many chunks. |
| `FarChunks` | `6` | Far tick rate within this many chunks. |
| `MidTickSeconds` | `0.2` | Seconds between mid band ticks. |
| `FarTickSeconds` | `0.5` | Seconds between far band ticks. |
| `VeryFarTickSeconds` | `1.0` | Seconds between ticks beyond the far band. |
| `MinTickSeconds` | `0.05` | Minimum seconds between throttled ticks, never below the scan interval. |
| `MaxStepSeconds` | `1.0` | Maximum simulated step in seconds, `0` for uncapped. |
| `ActivationHysteresisChunks` | `0` | Extra chunks past a band before an NPC is first throttled. |
| `MaxUnfreezesPerTick` | `10` | NPCs resumed per scan, excluding newly exempt NPCs. |
| `MaxFreezesPerTick` | `20` | New freezes per scan. |
| `ThrottleExcludedNpcTypes` | `[]` | NPC types never throttled. |
| `ThrottleExcludeMounts` | `true` | Exempts ridden entities. |
| `ThrottleExcludeFlying` | `true` | Exempts flying NPCs. |
| `ThrottleExcludeAirborneOrDead` | `true` | Exempts airborne, falling or dead NPCs. |
| `StepWithoutPlayers` | `false` | Keeps NPCs active in empty worlds. |

Lower `MaxStepSeconds` values slow NPCs. With `StepWithoutPlayers` off, NPCs in empty worlds freeze immediately regardless of scan limits.

### Per Player Hot Radius

`Runtime.Tuning.PerPlayerHotRadius` requires `Mixins.Compatibility.PlayerRadius`. Falling TPS shrinks the ticking radius from `MaxRadius` toward `MinRadius`. Distant blocks and NPCs stop ticking until TPS recovers. Disable to use Hytale's radius.

The memory guard also requires `Mixins.Compatibility.ServerViewRadius`. At startup, `mods/IroriPowered_Refixes/viewradius-restore` sets `MaxViewRadius` and is deleted, even with the service off.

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
| `MemoryMinViewRadius` | `2` | Lowest view radius the guard sets. |
| `MemoryViewDecreaseFactor` | `0.75` | View radius multiplier per step down. |
| `MemoryRecoveryWaitSeconds` | `60` | Seconds without pressure per step back up. |

### Idle Player Handler

`Runtime.Tuning.IdlePlayerHandler` requires `Mixins.Compatibility.PlayerRadius`. Walking or turning the camera resets the timer.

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

`Runtime.Tuning.IdleWorldPause` requires `Mixins.Compatibility.IdleWorldPause`. Worlds with loaders stay active when `Runtime.Features.ChunkLoader.Enabled` is `true`. Stopping this service undoes only its own pauses.

| Key | Default | Description |
|-----|---------|-------------|
| `Enabled` | `false` | Pauses empty worlds, including the default world and instances. |
| `CheckIntervalMs` | `10000` | Milliseconds between checks, minimum 1000. |
| `ExcludedWorlds` | `[]` | Exempt worlds, case-insensitive. |

## Chunk Loader

`Runtime.Features.ChunkLoader`

Loaders keep their column, sections 0 to 9 and sections registered with `/chunkloader add` loaded and ticking. Sections loaded later are not added. Remove and re-add a loader to clear extra saved Y values.

| Key | Default | Description |
|-----|---------|-------------|
| `Enabled` | `true` | Enables `/chunkloader` and saved chunk loaders. |

| Command | Permission | Use |
|---------|------------|-----|
| `/chunkloader add` | `hytale.command.refixes.chunkloader.add` | Adds at your position or `x` and `z`, optionally with `y`, `label` and `world`. |
| `/chunkloader remove` | `hytale.command.refixes.chunkloader.remove` | Removes by position, `x` and `z` or `label`, optionally in `world`. |
| `/chunkloader list` | `hytale.command.refixes.chunkloader.list` | Lists loaders in your world or `world`. |

`--here` adds or removes loaders across your `/pos1` and `/pos2` selection. Each subcommand needs only its listed permission. Anyone can run `/chunkloader` for usage.

## Shared Instance Worlds

`Runtime.Features.SharedInstances` requires `Mixins.Features.SharedInstances`. Explicit names and instance keys take priority.

**Sharing changes consumable dungeons.** A shared breach reopens the same world with spent loot and enemies. If `ExcludedPrefixes` is `[]`, add `"Portals/"` for fresh breaches.

| Key | Default | Description |
|-----|---------|-------------|
| `IncludedPrefixes` | `[]` | Asset prefixes to share, or `[]` for all except exclusions. |
| `ExcludedPrefixes` | `["Portals/"]` | Asset prefixes to exclude from sharing. |
| `ResetOnEmpty` | `false` | Permanently deletes shared world data on removal for emptiness. |

**Back up before enabling `ResetOnEmpty`.** It deletes only `instance-shared-...` worlds that had players this run, are empty and have a `WorldEmptyCondition` removal rule. Crashes and shutdowns do not count. Without `Mixins.Features.SharedInstanceStorage`, Hytale's removal rules decide instead.

Use case-sensitive prefixes under `Server/Instances`, such as `Portals/Portals_Goblins`. Write `/` even on Windows. Refixes treats `\` as `/` and logs `/`. `""` matches every asset. The longest prefix wins and ties exclude.

| `IncludedPrefixes` | `ExcludedPrefixes` | Shared |
|--------------------|--------------------|--------|
| `[]` | `[]` | Every asset |
| `[]` | `["Portals/"]` | Every asset except portal and breach worlds |
| `[]` | `[""]` | Nothing |
| `["The_Deepworks"]` | `["Portals/"]` | Only `The_Deepworks` |
| `["Portals/Portals_Goblins"]` | `["Portals/"]` | Only the goblin breach |
| `["Portals/"]` | `["Portals/"]` | Nothing, the tie excludes |
| `["Portals/"]` | `["Portals/Debug_"]` | Every portal world except the debug ones |

- Share `The_Deepworks` for one persistent dungeon or exclude for fresh visits.
- The temple portal opens `Forgotten_Temple_Goblins`, which has its own `InstanceKey`, so Hytale already reuses one temple world and these lists do not affect it.
- `Regions/` affects `/instances spawn` and instance blocks, not the permanent `Zone3_Taiga1` hub destination.
- Exclude unused templates in `Defaults/`, test worlds and examples. Hytale deletes `CreativeHub` on removal.

Startup lists shared assets and warns about ties and unmatched inclusions. Saved worlds outside the rules load briefly at startup but get no new spawns. Refixes lists them and leaves them on disk until you delete them.

## Compatibility

`Runtime.Compatibility`

| Key | Default | Description |
|-----|---------|-------------|
| `ExistingSharedInstances` | `true` | Preserves existing shared worlds that Hytale can delete when set to `false`. |

Without `Mixins.Features.SharedInstanceStorage` and with `ResetOnEmpty` off, Refixes warns and keeps only the folders on removal. **Hytale can then delete worlds marked `DeleteOnUniverseStart`.**

### Saved Throttler Cleanup

`Runtime.Compatibility.TickThrottledCleanup` works on entity load even without early patches. See [exact-version limits](/mod/refixes/installing-refixes#exact-version-switches).

| Key | Default | Description |
|-----|---------|-------------|
| `CleanupFrozenEntities` | `true` | Clears freezes marked by Refixes. |
| `CleanupExcludedNpcTypes` | `[]` | NPC types skipped by marked cleanup. |
| `LegacyCleanup` | `false` | Also clears unmarked freezes on loading entities. Only Refixes 0.2.0 saved unmarked freezes. **It also unfreezes NPCs frozen with `/npc freeze`, the spawn page or another mod.** Turn it off once old saves have loaded and saved. |
| `LegacyCleanupExcludedNpcTypes` | `[]` | NPC types skipped by legacy cleanup. |

### AI-throttled NPCs

**Removing Refixes too soon leaves saved NPCs frozen.** Keep it installed with `CleanupFrozenEntities` on until affected chunks load and save once.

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

`*` selects all except the default world and instances. For each stalled listed world the watchdog logs a thread dump every `ThreadTimeoutMs`. Neither Hytale nor Refixes restarts a stalled world.

## Watchdog Recovery

`Runtime.Recovery.Watchdog`

| Key | Default | Description |
|-----|---------|-------------|
| `ShutdownOnDefaultWorldCrash` | `true` | Shuts down if the default world stalls for `ThreadTimeoutMs`, stops or rejects tasks. |
| `HaltOnShutdownTimeout` | `false` | Forces exit when shutdown exceeds `ShutdownTimeoutMs`. |
| `ShutdownTimeoutMs` | `60000` | Milliseconds before forced exit. |

**`HaltOnShutdownTimeout` exits with code 1.** It skips remaining saves and shutdown hooks. Unsaved data can be lost.

For crashes, Hytale uses the world's `CrashRecovery` block. Without one, only the default world uses the server's `Defaults.CrashRecovery`. Dedicated servers reload it unless configured otherwise or deleted on removal.

When Hytale reloads a stopped or task-rejecting default world, the watchdog reports the crash with a thread dump. It waits `MaxAttempts` times `RetryDelaySeconds` plus `ThreadTimeoutMs`. The default is 3 attempts with a 35-second delay each. With `ShutdownOnDefaultWorldCrash` on, the watchdog shuts down the server if the world remains down. Stalls get no reload wait.

## Hytale settings without a patch

Pass these before `-jar`, for example `java -Dhytale.rocksdb.io_threads=8 -jar HytaleServer.jar`. They do not change world data. Measure under normal load before keeping changes.

| Property | Default | Description |
|----------|---------|-------------|
| `hytale.rocksdb.io_threads` | `4` | RocksDB chunk loading and saving threads per world. |
| `hytale.protocol.compressionLevel` | Zstandard's default | Lower outgoing compression saves CPU but costs bandwidth, higher compression does the reverse. |
| `server.io.netty.eventLoopThreads` | processors times 2 | Network threads for deprecated `QUIC` only, not default `QUICHE`. |
| `java.util.concurrent.ForkJoinPool.common.parallelism` | processors minus 1 | Parallelism for chunk saves, fluid packets and world generation handoffs. |

Raise `hytale.rocksdb.io_threads` if chunk loads lag on fast disks with many scattered players.

With [`Mixins.Correctness.ChunkSaveConcurrency`](/mod/refixes/patches#correctness) off, concurrent saves per world follow `java.util.concurrent.ForkJoinPool.common.parallelism` with a minimum of 8. On hosts with 9 or fewer processors, fast flight can leave enough unsaved sections to exhaust memory. Try `-Djava.util.concurrent.ForkJoinPool.common.parallelism=24`.

## Removed settings

Refixes removes retired settings from `config.json` and `Refixes.json`. It groups defaults in one warning and explains changed values separately. See [startup warnings](/mod/refixes/troubleshooting#startup-warnings).

| Setting | Instead |
|---------|---------|
| `Runtime.Recovery.Watchdog.AutoRestartWorlds`, `RestartSaveTimeoutMs`, `AutoRestartingWorldFilter` and `Mixins.Compatibility.Watchdog` | Use Hytale [crash recovery](#watchdog-recovery). |
| `Mixins.Tuning.CylinderVisibility`, `Early.CylinderVisibility.HeightMultiplier` and `Mixins.Experimental.Parallel.CollectVisible` | No replacement or measured gain. |
| `Mixins.Optimizations.LightNeutralBlocks` and `SkipUnchangedLightSaves` | No replacement or measured gain. |
| `Mixins.Compatibility.ChunkLoader` | Use `Runtime.Features.ChunkLoader`, which reloads the column after `/chunk unload`. |

To replace `AutoRestartWorlds`, add `"CrashRecovery": {"Mode": "Reload", "MaxAttempts": 5, "Fallback": "None"}` to each affected world's config. Without `Mode`, a block reloads. **Without `Fallback`, the server shuts down after 3 failed reloads by default.** Refixes warns which worlds stay down or trigger shutdown. If `AutoRestartWorlds` was on, an empty `Runtime.Diagnostics.Watchdog.StallWorlds` inherits `AutoRestartingWorldFilter` or `[*]` for an empty filter.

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

A `counter` gives the change since the last event. Skip the first when recording starts late because it includes earlier counts. A `gauge` gives the current value. Messages omit player names, IP addresses and file paths.

- Gauges: `AiTickThrottler throttled`, `AiTickThrottler active`, `AiTickThrottler cycle ms`, `IdlePlayer idle`, `IdleWorldPause paused worlds`, `PerPlayerHotRadius radius`, `PathfindingBudget deferrals`.
- Counters: `AiTickThrottler froze`, `AiTickThrottler unfroze`, `AiTickThrottler budget exceeded`, `IdlePlayer applied`, `IdlePlayer restored`, `UnknownBlockCleaner removed`, `Netty queue limit disconnects`, `Quiche queue limit disconnects`, `Corrupt sections quarantined`, `Section quarantine failures`, `Invalid NPC moves reset`, `Interaction sync gaps skipped`, `Invalid collision checks skipped`.
- With `Mixins.Diagnostics.PatchCounters`: `Patch <switch> reached` and `Patch <switch> effect`, as in `/patchcounters`.

Settings include `Refixes version`, `Hytale server version`, `Early patches` with the version check, `Patch counters` and non-default values by path, such as `Mixins.Tuning.TickWait`.
