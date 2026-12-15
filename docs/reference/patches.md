---
title: "Patches"
order: 2
published: true
---

Set switches under the `Mixins` paths below in `mods/IroriPowered_Refixes/Refixes.json`. [Restart after editing](/mod/refixes/installing-refixes#settings-files).

[Other server versions](/mod/refixes/installing-refixes#other-server-versions) can skip patches, including [exact-version switches](/mod/refixes/installing-refixes#exact-version-switches). [Startup warnings](/mod/refixes/troubleshooting#startup-warnings) explains skipped switches.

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
| `PluginLoaderCache` | `true` | Rereads a plugin JAR after a load that failed once the plugin was created. |
| `PluginManifestErrors` | `true` | **0.8 only:** Warns and skips plugins or packs in `mods` with invalid `manifest.json` or missing `Group`. |
| `PacketStringSize` | `true` | **0.8 only:** Prevents packet corruption and disconnects from broken characters in chat or names. |
| `SectionPacketViewers` | `true` | **0.8 only:** Sends particles, block animation speeds and music emitters only to players with the section loaded. |
| `WorldTransfer` | `true` | Returns players and entities after a refused transfer but [cannot prevent losses on a crash](#known-issues). |
| `StorageOrdering` | `true` | Orders column writes and finishes pending chunk and entity saves before world close. |
| `ChunkSaveQueueOrder` | `true` | Saves changed columns in order so none wait beyond one pass. |
| `ChunkSaveConcurrency` | `true` | Allows up to 64 simultaneous chunk, section and entity saves. |
| `BlockChangeSaving` | `true` | Saves random tick and multi-block changes such as spreading grass, at higher allocation cost for busy sections. |
| `TransferCombatClock` | `true` | Adjusts combat and damage timers of players and other entities to the destination world's clock. |
| `ParallelTaskLifecycle` | `true` | Waits for parallel tasks to finish and reports failures. |
| `ChunkStoreSectionBackoffDeadlock` | `true` | Prevents load deadlocks for columns and sections on 0.8, only columns on 0.9. |
| `FluidSectionSerializeLock` | `true` | **0.8 only:** Prevents failed or corrupt saves during fluid changes. |
| `ReadOnlyChunkUnload` | `true` | **0.8 only:** Unloads changed chunks away from players when `IsSavingChunks` is `false`, discarding edits. |
| `DespawnSystem` | `true` | Avoids an error for entities without despawn data. |
| `CommandBuffer` | `true` | Skips invalid or cross-world removals and warns once per missing component type. |
| `EntityViewer` | `true` | Skips combat text for entities the attacker cannot see. |
| `EffectConditionClock` | `true` | Checks effect conditions against world time. |
| `AssetInheritance` | `true` | Loads contained assets in dependency order. |
| `NPCKillsEntitySystem` | `true` | Ignores invalid NPC killers. |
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
- `StorageOrdering` adds a second save pass when a world stops. With `DeleteOnRemove`, recreating a world with that name waits up to 30 seconds for the deletion.
- `ChunkSaveConcurrency` limits concurrent saves during exploration. Lighting, block tick and random tick changes such as spreading grass can wait until [`BackgroundSaveWaitSeconds`](/mod/refixes/configuration#early-patches) (5 by default) after the last save started, so a crash can lose them. With `BlockChangeSaving` off, the next local lighting update can mark the section for an immediate save. Slow disks can increase memory use during saves. With the switch off, [raise the save limit](/mod/refixes/configuration#hytale-settings-without-a-patch) if unsaved sections pile up.
- With `ReadOnlyChunkUnload`, read-only sections return as generated even when the column stays loaded. On Hytale 0.8.2, if `SaveNewChunks` is off in a writable world, a failed first load can retry from the generated terrain while the column is still loaded.

## Optimizations

`Mixins.Optimizations`

| Key | Default | Description |
|-----|---------|-------------|
| `SpawnManagerRecalc` | `false` | Combines pending spawn recalculations. |
| `RepulsionTicker` | `false` | Reuses entity repulsion buffers. |
| `RepulsionNeighbors` | `false` | Skips sorting neighbors without changing their push. |
| `DefaultMovementResistance` | `false` | Shares one default movement resistance for NPC pushes. |
| `FlockSensorGate` | `false` | Skips eligible flock searches when every NPC in the world is already in a flock. Sensor visualization uses the normal search. |
| `GeneratorAllocations` | `false` | Cuts garbage from the biome distance pass of `HytaleGenerator` worlds without changing the terrain. |
| `CodecMetadata` | `true` | Reduces memory allocated for metadata during saves and loads. |
| `AssetPartSnapshotSharing` | `false` | Reuses identical asset packets across joining clients at the cost of comparing every byte. |
| `SectionPacketCacheRelease` | `false` | Frees each section's cached chunk, fluid and environment packet after it is built, so the copies do not stay in memory. Players who see a section again cause it to be serialized again. |
| `TickingBitsTrim` | `false` | Frees oversized block ticking buffers after 300 idle block ticks (10 seconds at 30 TPS). Sections with blocks waiting for neighbors keep their buffers. |
| `EffectRefreshSync` | `false` | Sends fewer timer refreshes of hidden effects that NPCs renew while active. |
| `EntityUpdateReuse` | `false` | Reuses each player's entity update containers instead of allocating new ones every tick. |

`AssetPartSnapshotSharing` has not been benchmarked.

`EffectRefreshSync` reduces repeated timer extensions for hidden effects. Shorter timers, removals and visible effects still use Hytale's normal updates. Fewer updates do not necessarily mean a similar reduction in network traffic because repeated data compresses well.

`EntityUpdateReuse` replaces each player's concurrent update map with a plain one and keeps up to 4096 emptied updates per player. It stays inactive, with a warning, if Hytale's standard parallel ticking check is enabled. Plugins can still queue entity updates from other threads. Those updates are held and applied in order on the player's world thread just before that tick's entity packet is built. They do not throw "Entity is not visible!" and are discarded if the entity is gone, in another world or no longer visible by then, or if the player changes world first. Up to 65,536 updates can wait per player, and further ones are dropped with a warning at most once a minute. Plugins that read or change a viewer's update map directly are not covered.

## Tuning

`Mixins.Tuning`

| Key | Default | Description |
|-----|---------|-------------|
| `ChunkStreaming` | `false` | Applies [section send limits and generation radius](/mod/refixes/configuration#early-patches). |
| `WorldMapExistingTerrain` | `false` | Draws the map from existing chunk columns only and does not generate new ones. A tile stays black until its column and the eight around it have generated, so the outer edge of generated terrain is not drawn. The map can still load or generate the surface sections of those columns. In a world that does not save its chunks, a column that unloads while its tile is being drawn can generate again. A refresh keeps the old tile until the new image arrives. Fixed-area maps are unchanged. |
| `CubicVerticalRadius` | `false` | In worlds that load single sections (RocksDB storage with a cubic generator, such as Flat, Void and CubicTest), limits each player's view to [`Early.CubicVerticalRadius`](/mod/refixes/configuration#early-patches) sections above and below, for loading, unloading and generation. |
| `TickWait` | `true` | Reduces CPU use between world ticks unless the host sleeps imprecisely. |
| `PathfindingLimits` | `false` | Applies the per-search `Early.Pathfinding*` limits. |
| `QuicInitialCongestionWindow` | `false` | Applies [`Early.QuicInitialCongestionWindowPackets`](/mod/refixes/configuration#quic-congestion-window) to new QUIC connections. |

Send rates apply at join. The per-tick limit follows the storage of each world the player enters. Rates set with `/chunk maxsendrate` persist across world changes, unless the per-tick value equals the limit Refixes last applied.

## Measured effect

These are historical measurements on Hytale 0.8.1 and 0.9.0-pre.1.1, not a comparison of the two server versions. The initial tests used different hosts, 8 to 12 runs each. The NPC scene used one simulated player, repulsion on every NPC and a flat world with buried grass that kept changing to dirt. These results include that extra work. Flight tests moved one player at 13 blocks per second.

| Change with Refixes | 250 NPCs, repulsion and saving | Flight, radius 12 |
| --- | --- | --- |
| World thread CPU | -34% to -38% | -33% to -39% |
| World busy time | Varied by host (see below) | -3.7% in the 0.8.1 runs |
| Process CPU | -13% to -15% | -6% |
| World thread allocation | Unchanged | +11% |
| Process allocation | +25% to +26% | Not reported |
| GC pause time | Not reported | Unchanged |

In a follow-up with only the surface layer covered in grass, both server versions ran on the same host. Refixes defaults reduced world thread CPU by 41% on 0.8.1 and 46% on 0.9.0-pre.1.1, but increased time spent working inside each tick by 13% and 6% respectively. The CPU saved between ticks outweighed that increase. The size of the tradeoff depends on how quickly the CPU returns to full speed after sleeping.

In 20-minute flights, memory after GC stayed flat with `ChunkSaveConcurrency`. Without it, memory reached 3.6 to 3.8 GB with tens of thousands of unsaved sections. In the radius 12 flight with the switch off, at 95% confidence:

| Change with the switch off | 0.8.1 | 0.9.0-pre.1.1 |
| --- | --- | --- |
| World thread CPU | +8.8% | +7.2% |
| World busy time | +8.9% | +7.0% |
| GC pause time | +12.8% | +12.4% |
| Process CPU | -3.5% | -2.5% |
| World thread allocation | -8.2% | -8.7% |

In flights at radius 12 through two Hytale Generator regions on 0.9.0-pre.1.1, the server generated about 40% fewer columns per second with `WorldMapExistingTerrain`. The map covered less terrain beyond the player's view. This is a generation rate, not a CPU saving.

## Features

`Mixins.Features`

| Key | Default | Description |
|-----|---------|-------------|
| `OriginRetention` | `false` | Keeps column X 0, Z 0 and sections 0 to 9 loaded with `Early.VanillaKeepSpawnLoaded`. |
| `SharedInstances` | `false` | [Shares instance worlds](/mod/refixes/configuration#shared-instance-worlds) except portals and breaches by default. |
| `SharedInstanceStorage` | `true` | Preserves saved `instance-shared-` worlds on removal or restart with `Runtime.Compatibility.ExistingSharedInstances`. |
| `WorldPauseCommand` | `false` | Enables `/world pause` in empty multiplayer worlds. |

`SharedInstanceStorage` alone creates no worlds. [Turning storage off risks losing worlds](/mod/refixes/configuration#compatibility).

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

**`TickSurvival`** stops the failed system's tick but applies queued changes without rollback. Hytale would otherwise stop the world, save it and use crash recovery. Each failing system is logged at most every five minutes. Failed saves retry at the next save. Three failures in five minutes crash the world.

**`CorruptSectionReset`** keeps one copy of the original bytes in `mods/IroriPowered_Refixes/quarantine/block-sections/`. Unsupported formats or failed quarantine writes prevent loading. `--verify-worlds` uses Hytale's own recovery instead.

**`UnresolvedNPCRoles`** leaves Hytale's SEVERE lines intact and warns once per missing name.

The NPC motion, collision, interaction, spawn selection, entity viewer and despawn warnings appear at most once per minute each. [Flight Recorder counters](/mod/refixes/configuration#flight-recorder-events) count some of them.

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

The update service requires OAuth credentials even when the session check passes. For `ServerAuthManager`, use `--oauth-access-token`, `--oauth-refresh-token` and `--oauth-access-expires` or matching `HYTALE_SERVER_OAUTH_*` variables, and `--profile-uuid` and `--profile-name` or `HYTALE_PROFILE_UUID` and `HYTALE_PROFILE_NAME`.

### Runtime support hooks

These switches support `config.json` features without enabling them. Without its switch, `Runtime.Tuning.AiTickThrottler` stays off and logs a warning. The other features still run, as each row describes.

| Key | Default | Description |
|-----|---------|-------------|
| `PlayerRadius` | `true` | Lets `Runtime.Tuning.PerPlayerHotRadius` and `Runtime.Tuning.IdlePlayerHandler` notice every radius change by another source. Without it, a change to the value Refixes set goes unnoticed. |
| `ServerViewRadius` | `true` | Lets `Runtime.Tuning.PerPlayerHotRadius.MemoryGuardEnabled` notice every `MaxViewRadius` change by another source. Without it, a change to the value Refixes set goes unnoticed. |
| `AiTickThrottler` | `true` | Required by `Runtime.Tuning.AiTickThrottler.Enabled` to keep freezes out of saves. |
| `IdleWorldPause` | `true` | Lets `Runtime.Tuning.IdleWorldPause.Enabled` tell its own pauses from those of other plugins. Without it, a pause by another plugin on a world Refixes already paused is undone by a new chunk loader or when the service stops. |
| `UnknownBlockCleaner` | `true` | Speeds up `Runtime.Recovery.UnknownBlockCleaner` scans for `ScanContainers` and `ScanFluids`, which also run without it. |

## Diagnostics

`Mixins.Diagnostics`

| Key | Default | Description |
|-----|---------|-------------|
| `HytaleServer` | `true` | Warns when the runtime Refixes plugin is not enabled. |
| `PatchCounters` | `false` | Counts patch activity since server start for `/patchcounters`. |

`/patchcounters` requires `hytale.command.refixes.patchcounters`. It shows each counted switch's state, times reached and times it changed the outcome. Counts do not measure time saved. Counters cover `SpawnManagerRecalc`, `RepulsionTicker`, `RepulsionNeighbors`, `DefaultMovementResistance`, `FlockSensorGate`, `GeneratorAllocations`, `CodecMetadata`, `AssetPartSnapshotSharing`, `EffectRefreshSync`, `EntityUpdateReuse`, `WorldMapExistingTerrain`, `CubicVerticalRadius`, `TickWait`, `PathfindingLimits` and `ChunkSaveQueueOrder`.

## Experimental

`Mixins.Experimental`

Test on a copy first. The [soft limits](/mod/refixes/configuration#early-patches) apply.

| Key | Default | Description |
|-----|---------|-------------|
| `PathfindingBudget` | `false` | Can delay NPC paths through `Early.PathfindingMaxNewSearchesPerTick` and `Early.PathfindingMaxNodeExpansionsPerTick`. |

## Known issues

- **A crash during a world transfer can lose or duplicate an NPC.** `Mixins.Correctness.WorldTransfer` handles refused transfers, not crashes. Each world saves separately, so the NPC can end up in neither or both. Vanilla Hytale has the same gap.
- **Ticks can take longer with `TickWait` on.** If the server has spare CPU but individual ticks often run late, compare `TickWait` on and off on the same machine with the same players and world. See [Measured effect](#measured-effect).
