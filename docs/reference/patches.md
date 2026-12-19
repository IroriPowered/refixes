---
title: "Patches"
order: 2
published: true
---

Set switches under the `Mixins` paths below in `mods/IroriPowered_Refixes/Refixes.json`. [Restart after editing](/mod/refixes/installing-refixes#settings-files).

Outside 0.8.3, 0.9.0-pre.2 and its hotfixes, the default version check can skip some or all early patches. When Refixes compares patches, it lists each switch skipped by that check as `[Refixes]   - <switch>` with the reason. Skipping a switch does not turn it off in your settings. On such a start Refixes can also remove entries that equal their defaults. [Compatibility](/mod/refixes/installing-refixes#compatibility) lists what runs on each version.

## Correctness

`Mixins.Correctness`

Rows in this table marked **0.8 only** port fixes that Hytale 0.9.0-pre.2 has itself. On Hytale 0.9 these switches do nothing. If you turn on one that is off by default and early patches run, the log shows `[Refixes] <switch> is on, but its patch does not exist for Hytale <version>, so it does nothing on this start.`

The **0.8 only** switches that are `false` in the table are off until you turn them on. Of these, `StateAliasOrder`, `AnimationWaitSpeed`, `ChangeStatTarget`, `FluidDrain`, `TriggerEffectAnyY` and `BrushFluidPlacement` change how the game plays. Try them on a copy of your world first.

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
| `BrushFluidPlacement` | `false` | **0.8 only:** Fluid-only brushes replace the blocks they cover instead of only adding fluid to them. |
| `ItemPhysicsValues` | `false` | **0.8 only:** Restores gravity to dropped items when Hytale reloads them from disk. Turn on if items float after a reload. |
| `NPCMountRider` | `false` | **0.8 only:** Frees a mount if its rider leaves while mounting. Prevents a world crash if a ridden NPC moves to another world without its rider. |
| `GatewayReturnPoint` | `false` | **0.8 only:** Sets a new portal world's fallback return point at the Ancient Gateway instead of near the world centre. A player's personal return point takes priority. |
| `TeleportNetworkId` | `false` | **0.8 only:** Gives NPCs and items a fresh network ID when they teleport to another world. Turn on if your server moves them between worlds to prevent a joining player from receiving an ID already in use. |

- `OutgoingQueueLimits` disconnects a Quiche player whose client stops reading the main, chunk or world map stream. The log shows `Peer stopped stream <id> (<channel>), closing connection: <code>`. The player can reconnect. Nothing needs to change on the server.
- With `OutgoingQueueLimits` on, `ChunkSectionFences` holds back block, fluid, tint and environment updates for a player whose chunk queue is backed up: 512 KiB waiting, or 1024 packets on Netty QUIC. The player sees the old blocks until the queue drains, then gets the whole section again. Nothing is logged.
- `StorageOrdering` saves the chunks of a stopping world twice, so saves queued during the first pass are written. A new world with the name of a stopping world waits up to 30 seconds for it, with `[Refixes-Early] Waiting for the previous generation of world '<name>' to finish before opening it`. After 30 seconds the new world fails to open with `World '<name>' is still being written by its previous generation. Try again after it finishes`. With `DeleteOnRemove`, the folder is deleted only after these saves.
- `ChunkSaveConcurrency` limits concurrent saves during exploration. In RocksDB worlds, lighting, block tick and random tick changes such as spreading grass can wait until [`BackgroundSaveWaitSeconds`](/mod/refixes/configuration#early-patches) (5 by default) after the last save started. Until then they exist only in memory, so killing the server process loses them. With `BlockChangeSaving` off, the next local lighting update can mark the section for an immediate save. Slow disks can increase memory use during saves. With the switch off, [raise the save limit](/mod/refixes/configuration#hytale-settings-without-a-patch) if unsaved sections pile up.
- With `ReadOnlyChunkUnload`, read-only sections return as generated even when the column stays loaded. On Hytale 0.8 in a RocksDB world with `IsSavingChunks` `true` and `SaveNewChunks` `false`, newly generated sections stay in memory unsaved until something in them changes. If loading such a section fails, the retry starts again from the generated terrain.

## Optimizations

`Mixins.Optimizations`

| Key | Default | Description |
|-----|---------|-------------|
| `SpawnManagerRecalc` | `false` | Combines pending spawn recalculations. |
| `RepulsionTicker` | `false` | Reuses entity repulsion buffers. |
| `RepulsionNeighbors` | `false` | Skips sorting neighbors without changing their push. |
| `DefaultMovementResistance` | `false` | Shares one default movement resistance for NPC pushes. |
| `FlockSensorGate` | `false` | Skips eligible flock searches when every NPC in the sensor's cached range already has a flock membership. Checks the current entries on each search. Sensor visualization uses the normal search. Follows the [exact-version rule](/mod/refixes/installing-refixes#exact-version-switches), including pre-release hotfixes. |
| `GeneratorAllocations` | `false` | Cuts garbage from the biome distance pass of `HytaleGenerator` worlds without changing the terrain. |
| `CodecMetadata` | `true` | Reduces memory allocated for metadata during saves and loads. |
| `AssetPartSnapshotSharing` | `false` | **0.8 only:** Reuses identical asset part packets across joining clients at the cost of comparing every byte. The patch does not fit Hytale 0.9, where the switch does nothing. |
| `SectionPacketCacheRelease` | `false` | Frees each section's cached chunk, fluid and environment packet after it is built, so the copies do not stay in memory. Players who see a section again cause it to be serialized again. |
| `TickingBitsTrim` | `false` | Frees oversized block ticking buffers after 300 idle block ticks (10 seconds at 30 TPS). Sections with blocks waiting for neighbors keep their buffers. |
| `EffectRefreshSync` | `false` | Sends fewer timer refreshes of hidden effects that NPCs renew while active. |
| `EntityUpdateReuse` | `false` | Reuses each player's entity update containers instead of allocating new ones every tick. |

`AssetPartSnapshotSharing` has not been benchmarked.

`EffectRefreshSync` holds back a timer refresh only when a hidden effect is renewed with a longer time. Hidden means the effect has no status icon, no visual or sound effects, no model or cosmetic change and no stats, and is neither a debuff nor invulnerability. Shorter timers, removals and every other effect go out as Hytale sends them. Fewer updates do not necessarily mean a similar reduction in network traffic because repeated data compresses well.

`EntityUpdateReuse` keeps up to 4096 emptied updates per player for reuse. On a Hytale version that ticks entity trackers in parallel, the switch does nothing and logs `[Refixes-Early] Entity tracker updates can be queued in parallel, EntityUpdateReuse stays inactive`. Hytale 0.8.3 and 0.9.0-pre.2 do not. Plugins can queue entity updates from other threads. Those updates are held and applied in order on the player's world thread just before that tick's entity packet is built. They do not throw "Entity is not visible!" and are discarded if the entity is gone, in another world or out of view by then, or if the player changes world first. Up to 65,536 updates can wait per player. Further ones are dropped with `[Refixes-Early] Dropped an entity update that another thread queued for a player whose world is not sending entity updates: 65536 are already waiting (EntityUpdateReuse)`, at most once a minute. Plugins that read or change a viewer's update map directly are not covered.

## Tuning

`Mixins.Tuning`

| Key | Default | Description |
|-----|---------|-------------|
| `ChunkStreaming` | `false` | Applies [section send limits and generation radius](/mod/refixes/configuration#early-patches). |
| `AdaptiveChunkStreaming` | `false` | Adjusts [section send limits](/mod/refixes/configuration#early-patches) for remote players as network queues and world tick load change. Leaves LAN and local players alone. `ChunkStreaming` takes priority if both are on. |
| `WorldMapExistingTerrain` | `false` | Draws the map from existing chunk columns only and does not generate new ones. A tile stays black until its column and the eight around it have generated, so the outer edge of generated terrain is not drawn. The map can load or generate the surface sections of those columns. In a world that does not save its chunks, a column that unloads while its tile is being drawn can generate again. If a neighboring column disappears during rendering, the map retries the tile. A refresh keeps the old tile until the new image arrives. Fixed-area maps are unchanged. |
| `CubicVerticalRadius` | `false` | In worlds that load single sections (RocksDB storage with a cubic generator, such as Flat, Void and CubicTest), limits each player's view to [`Early.CubicVerticalRadius`](/mod/refixes/configuration#early-patches) sections above and below, for loading, unloading and generation. |
| `TickWait` | `true` | After a tick that took less than half the tick interval, Refixes can sleep through part of Hytale's spin wait to save CPU. If nine 100 us test sleeps overshoot by more than 500 us at the median, Refixes keeps Hytale's spin and logs `[Refixes-Early] TickWait: a 100 us park typically overshot by <n> us here, keeping vanilla's tick spin`. |
| `PathfindingLimits` | `false` | Applies the per-search `Early.Pathfinding*` limits. |
| `QuicInitialCongestionWindow` | `false` | Applies [`Early.QuicInitialCongestionWindowPackets`](/mod/refixes/configuration#quic-congestion-window) to new QUIC connections. |

With `ChunkStreaming`, the per-second limit is set once when a player joins. The per-tick limit is set again in each world the player enters, from that world's storage. A per-tick value set with `/chunk maxsendrate` stays across world changes unless it equals the value Refixes set last.

`AdaptiveChunkStreaming` estimates how fast the server can send terrain, not how fast the client renders it. A recent report of a high client packet queue limits the rate to the initial value or lower. The report does not confirm that any particular section arrived.

Adaptive streaming needs packet statistics on the Chunks channel. Some transports, including Netty QUIC, can lack them. Refixes warns once and leaves the original limits alone until statistics are available. If statistics stop after pacing starts, the rate returns to the configured initial value. An explicit per-tick limit set before the first adaptive update keeps the tracker on manual limits. After that update, changing either limit to a different value stops adaptive updates for that tracker.

## Measured effect

All results are for Refixes 0.10.4. Values in brackets are 95% intervals. Hytale 0.8.2 and 0.9.0-pre.1.1 were never measured against each other, so no result here compares the two server versions. "Hytale alone" is the same server started through Hyinit without Refixes. World busy time is the time the world thread spends working inside a tick.

**Flight.** One simulated player flew 5 minutes at 13 blocks per second across new terrain at view radius 12, in a fresh world with the default generator on RocksDB storage (what the main world of a new server uses), on one machine with 8 CPU cores per server and a 4 GB heap unless a cell says 12 GB. Ranges cover Hytale 0.8.2 and 0.9.0-pre.1.1. Each cell gives Hytale alone first, then Refixes. Lower, higher and less describe Refixes.

| Measurement | Result |
| --- | --- |
| World busy time per tick | 10% to 12% lower |
| World thread CPU per tick | 8.9 to 9.3 ms against 5.1 to 5.3 ms, about 3.9 to 4.0 ms less (43%) |
| Process CPU | 1.19 to 1.26 against 1.09 to 1.16 cores (0.10 cores, 8% less). With a 12 GB heap 0.06 cores, about 5% less |
| Heap after a collection | Hytale alone filled the 4 GB heap. With Refixes it stayed at 1.6 to 1.9 GB with either heap size |
| Total GC pause | 1.3 to 1.8 s against 1.0 to 1.1 s with a 4 GB heap, which Hytale alone filled (29% to 41% less). With a 12 GB heap about a quarter to a third less (0.64 to 0.70 s against 0.47 s) |
| Allocation | World thread 16% to 18% higher, process 15% higher, with either heap size |
| Disk written, flight start to server exit | 2.2 GB against 3.4 GB. Refixes wrote about 1.25 GB more. Bytes written, not world size |

Most of the world thread CPU saving is the wait before each tick, where Hytale spins for about 3 ms and Refixes sleeps (`TickWait`). It does not grow with load.

**NPC test scene.** 250 idle sheep 7 chunks from one simulated player and outside entity tracking, flat world on `Hytale` storage (the `ChunkStorage` type of stock instance worlds), chunk saving on, 30 TPS, 4 GB heap, 8 CPU cores, 20-second window, one machine. The versions ran one after the other.

| Change with Refixes | Hytale 0.8.2 | Hytale 0.9.0-pre.1.1 |
| --- | --- | --- |
| World thread CPU per tick | 6.67 ms against 3.71 ms, 2.95 ms less [2.88, 3.03] (-44%) | 6.62 ms against 3.47 ms, 3.15 ms less [3.06, 3.23] (-48%) |
| World busy time per tick | +0.37 ms [0.30, 0.43] (+11%) | +0.19 ms [0.10, 0.27] (+6%) |
| Process CPU | 0.144 cores less [0.139, 0.149] | 0.143 cores less [0.138, 0.149] |

What is saved is Hytale's spin wait of about 3.4 ms before each tick. It applies to worlds with a player online and to ticks under half the tick step (16.67 ms at 30 TPS). In this scene ticks got longer, not shorter (see the table). Every run held the 30 TPS target with and without Refixes (29.94 to 30.04), so this test cannot show a TPS gain. With `TickWait` off, world thread CPU was 3.1 ms per tick higher than with defaults (+84% and +88%) and within 2.2% of Hytale alone. On this machine, turning `TickWait` off lowered world busy time by 0.30 ms [0.16, 0.44] and 0.26 ms [0.21, 0.31] per tick against defaults, at the cost of the whole CPU saving.

**Saving.** These tests ran on RocksDB worlds only, with one player and a 4 GB heap. A 90-second flight at view radius 12 compared `ChunkSaveConcurrency` off with defaults. The two versions ran on different hosts and are not compared.

| Change with the switch off | Hytale 0.8.2 (4 pairs) | Hytale 0.9.0-pre.1.1 (8 pairs) |
| --- | --- | --- |
| World thread CPU | +7.8% [+5.9, +9.7] | +7.4% [+4.4, +10.3] |
| World busy time per tick | +7.5% [+5.6, +9.3] | +7.3% [+4.4, +10.1] |
| Process CPU | -3.9% [-4.9, -2.9] | -5.6% [-7.2, -4.0] |
| World thread allocation | -10.0% [-11.0, -9.0] | -10.8% [-11.6, -10.0] |

In 20-minute flights on Hytale 0.8.2 and 0.9.0-pre.1.1 (fixed 4 GB heap, 8 CPUs, 13 blocks per second through new terrain, view radius 12), memory after GC stayed between 1.1 and 1.8 GiB with `ChunkSaveConcurrency` and at most 1,742 sections waited to be saved. With the switch off, unsaved sections reached about 45,000 and the server ran out of memory after 11.4 to 12.5 minutes in all 6 runs. Hytale alone also ran out of memory in all 4 runs.

## Features

`Mixins.Features`

| Key | Default | Description |
|-----|---------|-------------|
| `OriginRetention` | `false` | Keeps column X 0, Z 0 and sections 0 to 9 loaded with `Early.VanillaKeepSpawnLoaded`. |
| `SharedInstances` | `false` | [Shares instance worlds](/mod/refixes/configuration#shared-instance-worlds) except portals and breaches by default. |
| `SharedInstanceStorage` | `true` | Preserves saved `instance-shared-` worlds on removal or restart with `Runtime.Compatibility.ExistingSharedInstances`. |
| `WorldPauseCommand` | `false` | Enables `/world pause` in empty multiplayer worlds. |

`SharedInstanceStorage` alone creates no worlds. It keeps worlds that `SharedInstances` creates. [Turning storage off can delete them](/mod/refixes/configuration#compatibility).

## Recovery

`Mixins.Recovery`

**Back up worlds first.** These switches keep the server running past an error. They can save a world with the error's partial changes or drop the broken data. They do not fix the cause. They are [exact-version switches](/mod/refixes/installing-refixes#exact-version-switches).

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

**`ShutdownSaveTimeout`** stops waiting for a save at shutdown after `Early.ShutdownSaveTimeoutSeconds` and logs `[Refixes-Early] <operation> timed out. Continuing shutdown`. The save can be lost. A world with `DeleteOnRemove` is deleted only after its config save finishes.

**`TickSurvival`** catches an error in one system's tick, ends that system's tick and keeps the world running. Changes the system queued before the error are applied, not rolled back. Without the switch, Hytale saves the world and removes it. Hytale reloads it only if it is the default world of a dedicated server or its config has a `CrashRecovery` block. See [Watchdog Recovery](/mod/refixes/configuration#watchdog-recovery). The log shows `[Refixes-Early] Refixes TickSurvival: system <system> threw<...>` at most every five minutes per system. A failed save retries at the next save. After three failed saves in five minutes, the world crashes as without the switch.

**`CorruptSectionReset`** keeps one copy of the original bytes in `mods/IroriPowered_Refixes/quarantine/block-sections/`. If Hytale reports `Version not supported` for a block section, Refixes leaves it untouched and the load fails as without the switch. Other read errors can cause the section to be saved empty after quarantine. If the copy cannot be written, the section is not reset either and the log shows `[Refixes-Early] BlockSection#deserialize(): Quarantine failed. Corrupt section was not reset`. Make the quarantine folder writable. With `--verify-worlds`, Refixes does not reset sections.

**`UnresolvedNPCRoles`** logs `[Refixes-Early] Keeping live NPCs on their current role because role <role> cannot be prepared` once per role name. Hytale's own SEVERE lines about the role stay. Fix or install the role's asset.

The warnings of `MotionControllerBase`, `InvalidCollisionData`, `InteractionChain`, `WorldSpawningSystem` and `DespawnSystem` appear at most once per minute each. The inverted hitbox warning appears once per start. [Flight Recorder counters](/mod/refixes/configuration#flight-recorder-events) count the NPC moves, collision checks and interaction steps they skip.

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

These switches turn nothing on by themselves. They support the `config.json` features each row names. Without its switch, `Runtime.Tuning.AiTickThrottler` stays off and logs `[Refixes] AI tick throttler is inactive without its early mixins`. The other features run without their switch, as each row describes.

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

`/patchcounters` requires `hytale.command.refixes.patchcounters`. It shows, for each counted switch since server start, whether it is on, how often its code ran and how often it changed the result. Counts do not measure time saved. Counters cover `SpawnManagerRecalc`, `RepulsionTicker`, `RepulsionNeighbors`, `DefaultMovementResistance`, `FlockSensorGate`, `GeneratorAllocations`, `CodecMetadata`, `AssetPartSnapshotSharing`, `EffectRefreshSync`, `EntityUpdateReuse`, `WorldMapExistingTerrain`, `CubicVerticalRadius`, `TickWait`, `PathfindingLimits` and `ChunkSaveQueueOrder`.

## Experimental

`Mixins.Experimental`

This switch can make NPCs wait for a path. Test it on a copy of your world first. A search can use more than what is left of a tick's budget, so the [limits](/mod/refixes/configuration#early-patches) are not exact.

| Key | Default | Description |
|-----|---------|-------------|
| `PathfindingBudget` | `false` | Can delay NPC paths through `Early.PathfindingMaxNewSearchesPerTick` and `Early.PathfindingMaxNodeExpansionsPerTick`. |

## Known issues

- **If the server process dies during a world transfer, an NPC can be lost or duplicated.** Hytale removes the NPC from the old world before it adds it to the new one, and each world saves on its own. If only the old world saved, the NPC is in neither. If only the new world saved, it is in both. `Mixins.Correctness.WorldTransfer` returns an NPC that the new world refuses. It cannot help when the process is killed. Vanilla Hytale has the same gap.
- **Ticks can take longer with `TickWait` on.** If the server has spare CPU but individual ticks often run late, compare `TickWait` on and off on the same machine with the same players and world. See [Measured effect](#measured-effect).
