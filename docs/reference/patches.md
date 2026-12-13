---
title: "Patches"
order: 2
published: true
---

Set switches under the `Mixins` paths below in `mods/IroriPowered_Refixes/Refixes.json`. [Restart after editing](/mod/refixes/installing-refixes#settings-files).

[Other server versions](/mod/refixes/installing-refixes#other-server-versions) can skip patches, including [exact-version switches](/mod/refixes/installing-refixes#exact-version-switches). See [Startup warnings](/mod/refixes/troubleshooting#startup-warnings) for disabled dependencies and `Removed retired settings`.

## Correctness

`Mixins.Correctness`

Hytale 0.9 includes the fixes marked **0.8 only**. The optional fixes in this section can change gameplay. Test on a copy first.

| Key | Default | Description |
|-----|---------|-------------|
| `MountPlugin` | `true` | Skips invalid riders. |
| `OutgoingQueueLimits` | `true` | [Limits outgoing queues](/mod/refixes/configuration#outgoing-packet-queues) and paces setup assets to each client. |
| `QuicCloseRetention` | `true` | Waits up to 2 seconds for Netty QUIC clients to see the disconnect reason. |
| `ChunkSectionFences` | `true` | Orders block, fluid, tint and environment updates on the world grid, not entity grids. |
| `MarkerAddRemoveSystem` | `true` | Prevents "Incorrect store for entity reference" errors after an NPC changes world. |
| `AuthSessionRetry` | `true` | Retries failed game session creation with the refreshed OAuth token. |
| `TickingSpawnMarkerSystem` | `true` | Checks NPCs during marker updates and keeps the despawn delay while they are busy. |
| `TrackedPlacementOnAddRemove` | `true` | Skips count updates for removed placements without block names. |
| `WindowManager` | `true` | Unregisters windows that fail to open. |
| `ConfigLoad` | `true` | Orders config saves and fixes reloads. |
| `PluginPreload` | `true` | Unloads plugins after a live config load failure so you can retry. |
| `PluginLoaderCache` | `true` | Rereads a plugin JAR after a failed or skipped load. |
| `PluginManifestErrors` | `true` | **0.8 only:** Warns and skips plugins or packs in `mods` with invalid `manifest.json` or missing `Group`. |
| `PacketStringSize` | `true` | **0.8 only:** Prevents packet corruption and disconnects from broken characters in chat or names. |
| `SectionPacketViewers` | `true` | **0.8 only:** Sends particles, block animation speeds and music emitters only to players with the section loaded. |
| `WorldTransfer` | `true` | Returns players and entities after a refused transfer but [cannot prevent losses on a crash](#known-issues). |
| `StorageOrdering` | `true` | Orders column writes and finishes pending chunk and entity saves before world close. |
| `ChunkSaveQueueOrder` | `true` | Saves changed columns in order so none wait beyond one pass. |
| `ChunkSaveConcurrency` | `true` | Allows up to 64 simultaneous chunk, section and entity saves. |
| `BlockChangeSaving` | `true` | Saves random tick and multi-block changes such as spreading grass, at higher allocation cost for busy sections. |
| `TransferCombatClock` | `true` | Adjusts combat and damage timers to the destination world's clock. |
| `ParallelTaskLifecycle` | `true` | Waits for parallel tasks to finish and reports failures. |
| `ChunkStoreSectionBackoffDeadlock` | `true` | Prevents load deadlocks for columns and sections on 0.8, only columns on 0.9. |
| `FluidSectionSerializeLock` | `true` | **0.8 only:** Prevents failed or corrupt saves during fluid changes. |
| `ReadOnlyChunkUnload` | `true` | **0.8 only:** Unloads changed chunks away from players when `IsSavingChunks` is `false`, discarding edits. |
| `DespawnSystem` | `true` | Avoids an error for entities without despawn data. |
| `CommandBuffer` | `true` | Skips invalid or cross-world removals and warns once per missing component type. |
| `EntityViewer` | `true` | Skips updates for entities the viewer cannot see. |
| `EffectConditionClock` | `true` | Checks effect conditions against world time. |
| `AssetInheritance` | `true` | Loads contained assets in dependency order. |
| `NPCKillsEntitySystem` | `true` | Ignores invalid NPC killers and those in other worlds. |
| `PortalDeviceSummonPage` | `true` | Prevents duplicate shared return portals and handles missing spawns. |
| `RemovalSystem` | `true` | Delays shared world removal at startup and respects portal lifetimes. |
| `StateSupport` | `true` | Drops invalid players from NPC interactions. |
| `DeployableOwnerComponent` | `true` | Clears stale deployable references after world changes. |
| `TeleportToPlayerCommand` | `true` | Fixes cross-world `/tp <player>` without adding history after the player leaves. |
| `TickingThreadStart` | `true` | Lets startup finish if a ticking thread fails to start. |
| `WorldOwnership` | `true` | Checks ownership during world creation and removal. |
| `StateAliasOrder` | `false` | **0.8 only:** Matches client block state names by preferring non-`default` states, then alphabetical order. |
| `AnimationWaitSpeed` | `false` | **0.8 only:** Makes `WaitForAnimationToFinish` wait for animation length divided by `Speed`. |
| `MissingResponseCurve` | `true` | **0.8 only:** Fails asset validation with the missing response curve ID instead of crashing the load. |
| `TargetMissingSection` | `true` | **0.8 only:** Treats missing sections as empty when targeting blocks for markers, stash or interactions. |
| `ChangeStatTarget` | `false` | **0.8 only:** Applies `ChangeStat` to `Entity` set to `Target` or `Owner`, charging the caster. |
| `FluidDrain` | `false` | **0.8 only:** Preserves finite fluid volume, updates neighbors and avoids `NullPointerException` at unloaded sections. |
| `TriggerEffectAnyY` | `false` | **0.8 only:** Lets Control Doors and Replace Block Type work outside Y -512 to 511 in cubic worlds. |
| `SkinGradientTone` | `true` | **0.8 only:** Rejects unknown tones on gradient-only parts with an invalid skin message. |
| `BrushFluidPlacement` | `false` | **0.8 only:** Fluid-only brushes replace blocks and respect history, masks and density. |

- `OutgoingQueueLimits` disconnects Quiche clients that stop reading the main, chunk or world map stream.
- `ChunkSectionFences` can delay updates during a backlog.
- `StorageOrdering` adds a second save pass when a world stops. With `DeleteOnRemove`, deletion waits for indexed storage to close, and creating or loading a world with that name waits up to 30 seconds for the deletion.
- `ChunkSaveConcurrency` prevents memory exhaustion during exploration. Lighting updates, block tick state and random tick changes such as spreading grass can wait up to five seconds after the last save started, so a crash can lose those. Every other block change, including player edits, commands, plugin edits and multi-blocks that cross into another section, bypasses this wait. Shutdown also bypasses it. Slow disks can increase memory use during saves. With the switch off, [raise the save limit](/mod/refixes/configuration#hytale-settings-without-a-patch) if unsaved sections pile up.
- `ReadOnlyChunkUnload` loses changes on unload just like a restart. Sections return as generated even when the column stays loaded.

## Optimizations

`Mixins.Optimizations`

| Key | Default | Description |
|-----|---------|-------------|
| `SpawnManagerRecalc` | `false` | Combines pending spawn recalculations. |
| `RepulsionTicker` | `false` | Reuses entity repulsion buffers. |
| `RepulsionNeighbors` | `false` | Skips sorting neighbors without changing their push. |
| `DefaultMovementResistance` | `false` | Shares one default movement resistance for NPC pushes. |
| `CodecMetadata` | `true` | Reduces memory allocated for metadata during saves and loads. |
| `AssetPartSnapshotSharing` | `false` | Reuses identical asset packets across joining clients at the cost of comparing every byte. |

`AssetPartSnapshotSharing` has not been benchmarked.

## Tuning

`Mixins.Tuning`

| Key | Default | Description |
|-----|---------|-------------|
| `ChunkStreaming` | `false` | Applies [section send limits and generation radius](/mod/refixes/configuration#early-patches). |
| `WorldMapExistingTerrain` | `false` | Maps only chunks with all eight neighbors present, without generating terrain or changing fixed-area maps. |
| `TickWait` | `true` | Reduces CPU use between world ticks unless the host sleeps imprecisely. |
| `PathfindingLimits` | `false` | Applies the per-search `Early.Pathfinding*` limits. |

Send rates apply at join. Rates set with `/chunk maxsendrate` persist across world changes.

## Measured effect

Tests on Hytale 0.8.1 and 0.9.0-pre.1.1 compared Refixes defaults with no Refixes. Each setup ran 8 to 12 times with `scripts/bench`. Other activity on the host makes the figures approximate. Your results depend on players, terrain, NPCs and mods.

| Change with Refixes | 250 NPCs, repulsion and saving | Flight, radius 12 |
| --- | --- | --- |
| World thread CPU | -34% to -38% | -33% to -39% |
| World busy time | +16.5% on 0.8.1, unchanged on 0.9.0-pre.1.1 | -3.7% on 0.8.1, unchanged on 0.9.0-pre.1.1 |
| Process CPU | -13% to -15% | -6% |
| World thread allocation | Unchanged | +11% |
| Process allocation | +25% to +26% | Not reported |
| GC pause time | Not reported | Unchanged |

Flight lighting CPU and generated columns did not change.

In separate 20-minute flights on both builds, memory after GC stayed flat with `ChunkSaveConcurrency`. Without it, memory reached 3.6 to 3.8 GB with tens of thousands of unsaved sections.

With `ChunkSaveConcurrency` off, compared with defaults in the radius 12 flight, 8 runs each, 95% confidence:

| Change with the switch off | 0.8.1 | 0.9.0-pre.1.1 |
| --- | --- | --- |
| World thread CPU | +8.8% | +7.2% |
| World busy time | +8.9% | +7.0% |
| GC pause time | +12.8% | +12.4% |
| Process CPU | -3.5% | -2.5% |
| World thread allocation | -8.2% | -8.7% |

**Test conditions**

- NPCs: flat world, one simulated player, chunk saving off unless marked. Repulsion was added to every NPC. Stock Hytale does not do this, so treat repulsion results as upper bounds.
- Flight: one player at 13 blocks per second over a RocksDB world.
- Spawn file change: one world NPC spawn file, 20 worlds and 2,420 loaded chunks.

**Historical tests** compared one switch on versus off, not the full mod. Both columns predate the builds above. Minus means lower and plus means higher. WT means world thread, proc means process, alloc means allocation and GC means garbage collection.

| Switch | Scenario | Unsupported release | 0.8 pre-release |
| --- | --- | --- | --- |
| `RepulsionTicker` | 250 NPCs, repulsion | WT alloc -4.8%, proc alloc -4.8% | WT alloc -3.2%, proc alloc -2.4% |
| `RepulsionNeighbors` | 250 NPCs, repulsion | WT CPU -4.5%, WT alloc -17.3%, proc alloc -15.2% | WT busy time -4.6%, WT CPU -4.4%, proc CPU -0.8%, WT alloc -16.1%, proc alloc -12.6% |
| `CodecMetadata` | 250 NPCs, repulsion, saving | proc alloc -2.9% | proc CPU -1.1%, proc alloc -4.0% |
| `CodecMetadata` | 250 NPCs, saving | WT alloc -2.4%, proc alloc -3.8% | proc alloc -6.8% |
| `TickWait` | 250 NPCs, repulsion | WT CPU -41.2%, proc CPU -9.0% | WT CPU -43.1%, proc CPU -9.1% |
| `TickWait` | 800 NPCs, repulsion | WT CPU -2.6% | WT CPU -4.5% |
| `TickWait` | Flight, radius 12 | WT CPU -33.1%, proc CPU -7.3% | WT CPU -33.8%, proc CPU -10.3% |
| `TickWait` | Flight, radius 24 | WT CPU -24.7% | WT CPU -27.6%, proc CPU -6.9% |
| `SpawnManagerRecalc` | Spawn file change | Next 30 seconds: proc CPU -1.7%, WT CPU -26.4%, proc alloc -7.1% | Not reported |
| `WorldMapExistingTerrain` | Flight, radius 12 | Columns/s halved, proc CPU -27.5%, WT CPU -6.1%, GC pause time -52.9%, GC count -63.9%, 701 map images instead of 1,793 | Columns/s halved, proc CPU -17.1%, WT CPU -7.0%, GC pause time -36.4%, GC count -37.5%, 701 map images instead of 1,793 |
| `WorldMapExistingTerrain` | Flight, radius 24 | Columns/s -26.9%, proc CPU -19.3%, WT CPU -4.3%, WT alloc -8.4%, GC pause time -38.4%, GC count -35.1%, 2,155 map images instead of 3,209 | Columns/s -26.9%, proc CPU -8.1%, WT CPU -3.5%, GC pause time -31.8%, GC count -42.6%, 2,155 map images instead of 3,209 |
| `ChunkStreaming` | Flight, radius 24 | WT CPU -60.6%, proc CPU -31.7%, lighting CPU -86.5%, WT alloc -52.8% | Not reported |

`TickWait` saved CPU only with players present. Ticks took about 0.3 ms longer and world busy time rose 5.9% to 8.0%. On the 0.8 pre-release, lighting CPU rose 5.9% at radius 24. With `WorldMapExistingTerrain`, lighting CPU rose 47.3% at radius 12 and 73.0% at radius 24 on that build.

Use [`/patchcounters`](#diagnostics) to check activity on your server.

## Features

`Mixins.Features`

| Key | Default | Description |
|-----|---------|-------------|
| `OriginRetention` | `false` | Keeps column X 0, Z 0 and sections 0 to 9 loaded with `Early.VanillaKeepSpawnLoaded`. |
| `SharedInstances` | `false` | [Shares instance worlds](/mod/refixes/configuration#shared-instance-worlds) except portals and breaches by default. |
| `SharedInstanceStorage` | `true` | Preserves saved `instance-shared-` worlds on removal or restart with `Runtime.Compatibility.ExistingSharedInstances`. |
| `WorldPauseCommand` | `false` | Enables `/world pause` in empty multiplayer worlds. |

`SharedInstances` can change consumable dungeons. It needs `SharedInstanceStorage` and `Runtime.Compatibility.ExistingSharedInstances` set to `true`. Storage alone creates no worlds. [Turning storage off risks losing worlds](/mod/refixes/configuration#compatibility).

## Recovery

`Mixins.Recovery`

**Back up worlds first.** These patches may discard data or skip failed work without fixing the cause.

| Key | Default | Description |
|-----|---------|-------------|
| `ShutdownSaveTimeout` | `false` | Can exit before a [timed-out shutdown save](/mod/refixes/configuration#early-patches) finishes. |
| `TickSurvival` | `false` | Keeps a world running after a system fails, allowing partial changes to be saved. |
| `CorruptSectionReset` | `false` | Quarantines unreadable sections and saves them empty once, removing blocks. |
| `MotionControllerBase` | `false` | Resets nonfinite NPC motion to zero. |
| `TurnOffTeleportersSystem` | `false` | Defers teleporter updates outside chunk loading. |
| `UnresolvedNPCRoles` | `false` | Preserves saved NPCs and live roles when a requested role cannot load. |
| `InvalidCollisionData` | `false` | Skips block collision checks for nonfinite positions or inverted hitboxes. |
| `InteractionChain` | `false` | Skips missing interaction steps instead of throwing `Temp sync data sent out of order`. |
| `WorldSpawningSystem` | `false` | Skips failed random spawn chunk selection. |
| `DuplicateComponentReferences` | `false` | Keeps the newer saved block entity, favors live over saved and removes the newer of two live duplicates. |

**`ShutdownSaveTimeout`** uses `Early.ShutdownSaveTimeoutSeconds`. `DeleteOnRemove` waits for the world config save before deleting the folder.

**`TickSurvival`** stops the failed system's tick but applies queued changes without rollback. Hytale would otherwise stop the world, save it and use crash recovery. Refixes names the likely plugin at most once per system every five minutes. Failed saves retry at the next save. Three failures in five minutes crash the world.

**`CorruptSectionReset`** stores original bytes once in `mods/IroriPowered_Refixes/quarantine/block-sections/` as `block-section-<world>-<x>.<y>.<z>-<sha256>.bin` or `block-section-<sha256>-<id>.bin` without a label. Unsupported formats or failed quarantine writes prevent loading. `--verify-worlds` uses Hytale's own recovery instead.

**`UnresolvedNPCRoles`** leaves Hytale's SEVERE lines intact. Refixes warns once per missing name and remembers the last 256. Forgotten names can warn again.

The NPC motion, collision, interaction and spawn selection warnings appear at most once per minute each. See [runtime messages](/mod/refixes/troubleshooting#runtime-messages) and [Flight Recorder counters](/mod/refixes/configuration#flight-recorder-events).

## Compatibility

`Mixins.Compatibility`

| Key | Default | Description |
|-----|---------|-------------|
| `DisableLiveConfig` | `false` | Keeps local feature flags by stopping remote config refreshes. |
| `ServerAuthManager` | `true` | Supports external session authentication and game profiles. |
| `UpdateCheckCommand` | `true` | Accepts an identity token for the `/update check` session check. |
| `UpdateDownloadCommand` | `true` | Accepts an identity token for the `/update download` session check. |
| `UpdateModule` | `true` | Accepts an identity token for module update session checks. |
| `WorldConfig` | `true` | Saves spawn provider changes. |

The update service requires OAuth credentials even when the session check passes.

For `ServerAuthManager`, use `--oauth-access-token`, `--oauth-refresh-token` and `--oauth-access-expires` or matching `HYTALE_SERVER_OAUTH_*` variables. Set `--profile-uuid` and `--profile-name` or `HYTALE_PROFILE_UUID` and `HYTALE_PROFILE_NAME`. Only an existing [`Early.ExternalAuthFile`](/mod/refixes/configuration#early-patches) receives refreshed tokens.

### Runtime support hooks

These switches support `config.json` features without enabling them. Missing requirements leave the feature inactive and log a warning.

| Key | Default | Description |
|-----|---------|-------------|
| `PlayerRadius` | `true` | Needed by `Runtime.Tuning.PerPlayerHotRadius` and `Runtime.Tuning.IdlePlayerHandler`. |
| `ServerViewRadius` | `true` | Needed by `Runtime.Tuning.PerPlayerHotRadius.MemoryGuardEnabled`. |
| `AiTickThrottler` | `true` | Required by `Runtime.Tuning.AiTickThrottler.Enabled` to keep freezes out of saves. |
| `IdleWorldPause` | `true` | Needed by `Runtime.Tuning.IdleWorldPause.Enabled`. |
| `UnknownBlockCleaner` | `true` | Speeds up `Runtime.Recovery.UnknownBlockCleaner` scans for `ScanContainers` and `ScanFluids`, which also run without it. |

## Diagnostics

`Mixins.Diagnostics`

| Key | Default | Description |
|-----|---------|-------------|
| `HytaleServer` | `true` | Warns when the runtime Refixes plugin is not enabled. |
| `PatchCounters` | `false` | Counts patch activity since server start for `/patchcounters`. |

`/patchcounters` requires `hytale.command.refixes.patchcounters`. It shows each counted switch's state, times reached and times it changed the outcome. Zero hits mean no effect so far. Counts do not measure time saved. `ChunkStreaming` and `PathfindingBudget` have no counters.

## Experimental

`Mixins.Experimental`

Test on a copy first. The [soft limits](/mod/refixes/configuration#early-patches) exempt attacking NPCs and those with a marked target.

| Key | Default | Description |
|-----|---------|-------------|
| `PathfindingBudget` | `false` | Can delay NPC paths through `Early.PathfindingMaxNewSearchesPerTick` and `Early.PathfindingMaxNodeExpansionsPerTick`. |

## Known issues

- **A crash during a world transfer can lose or duplicate an NPC.** `Mixins.Correctness.WorldTransfer` handles refused transfers, not crashes. Each world saves separately: if the source saves the removal first, the NPC is lost; if the destination saves first, both worlds keep a copy. Vanilla Hytale has the same gap.
- **Ticks can take longer on Hytale 0.8.1.** With 250 NPCs, repulsion and saving, defaults cut world thread CPU 38% against no Refixes but raised world busy time 16.5% and tick P99 10.9%, to 7.5 ms. Turning `TickWait` off recovers part of it, about 6.7% busy time in earlier runs. Hytale 0.9.0-pre.1.1 shows no busy time increase and an 11% to 14% lower tick P99.
