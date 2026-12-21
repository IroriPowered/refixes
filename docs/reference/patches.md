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
| `GeneratorBufferCapacity` | `false` | Keeps more biome data while `HytaleGenerator` (V2) worlds generate, so the generator computes it again less often. [`Early.GeneratorBufferMaxMiB`](/mod/refixes/configuration#early-patches) caps the extra memory and [`Early.GeneratorBufferBiomePercent`](/mod/refixes/configuration#early-patches) divides it. Follows the [exact-version rule](/mod/refixes/installing-refixes#exact-version-switches), including pre-release hotfixes. |
| `SectionSerializationScratch` | `false` | Reuses temporary arrays while block and environment sections are encoded for saving. Every encoded section still gets its own result, so the saved bytes are unchanged. Follows the [exact-version rule](/mod/refixes/installing-refixes#exact-version-switches). |
| `CodecMetadata` | `true` | Reduces memory allocated for metadata during saves and loads. |
| `AssetPartSnapshotSharing` | `false` | **0.8 only:** Reuses identical asset part packets across joining clients at the cost of comparing every byte. The patch does not fit Hytale 0.9, where the switch does nothing. |
| `SectionPacketCacheRelease` | `false` | Frees each section's cached chunk, fluid and environment packet after it is built, so the copies do not stay in memory. Players who see a section again cause it to be serialized again. |
| `TickingBitsTrim` | `false` | Frees oversized block ticking buffers after 300 idle block ticks (10 seconds at 30 TPS). Sections with blocks waiting for neighbors keep their buffers. |
| `EffectRefreshSync` | `false` | Sends fewer timer refreshes of hidden effects that NPCs renew while active. |
| `EntityUpdateReuse` | `false` | Reuses each player's entity update containers instead of allocating new ones every tick. |

`AssetPartSnapshotSharing` has not been benchmarked.

`GeneratorBufferCapacity` reduced the time to fill a radius of 12 chunks in a V2 Seedling world on Hytale 0.9.0-pre.2. With the switch off the mean was 38.4 s. With it on at the default budget of 16 MiB and 32% for Biome, the mean was 24.7 s. Four pairs passed the timing checks. Within those pairs the saving was 14.0 s [12.2, 15.8]. The two means include all accepted runs, not just complete pairs.

Compared with a 32 MiB budget that gave both buffers the same number of extra containers (`GeneratorBufferBiomePercent` set to `-1`), the default budget filled the view 0.66 s [0.24, 1.07] faster in 3 pairs and used 14.2 MiB [12.5, 15.9] less heap at the end of the fill in 6 pairs. An earlier test of that 32 MiB setting found no measurable speedup on Hytale 0.8.3.

`GeneratorBufferCapacity` leaves custom buffer capacity functions alone. If the generator builder or capacity API is missing or incompatible, Refixes skips just this optimization without changing your setting. Even with `"AllPatches"`, it logs `[Refixes] Mixins.Optimizations.GeneratorBufferCapacity is off on this start because it needs a compatible generator capacity API.`

`SectionSerializationScratch` reduced allocation per saved section on RocksDB save threads by 9.0% [8.8, 9.2] on Hytale 0.8.3 and 8.9% [8.6, 9.2] on 0.9.0-pre.2. Allocation across the process fell by about 3%. Each version had 6 pairs of runs with saving on, a 60 s flight at view radius 12 and 40 s after the flight. We found no measurable change in garbage collection pauses, resident memory or world busy time. In a 5 minute flight at view radius 12 with the other defaults on, the garbage collector reclaimed 2.28 GB [1.28, 3.29] less on 0.8.3 and 2.30 GB [1.21, 3.38] less on 0.9.0-pre.2, out of about 50 GB, with 4 runs per arm. Tick times, collection count and pause time, process CPU and generated chunks did not change measurably.

If the startup check fails, Refixes keeps Hytale's serializers and logs `[Refixes] Mixins.Optimizations.SectionSerializationScratch is off on this start because it needs both section serializers on Hytale <target>.`

`EffectRefreshSync` holds back a timer refresh only when a hidden effect is renewed with a longer time. Hidden means the effect has no status icon, no visual or sound effects, no model or cosmetic change and no stats, and is neither a debuff nor invulnerability. Shorter timers, removals and every other effect go out as Hytale sends them. Fewer updates do not necessarily mean a similar reduction in network traffic because repeated data compresses well.

`EntityUpdateReuse` keeps up to 4096 emptied updates per player for reuse. On a Hytale version that ticks entity trackers in parallel, the switch does nothing and logs `[Refixes-Early] Entity tracker updates can be queued in parallel, EntityUpdateReuse stays inactive`. Hytale 0.8.3 and 0.9.0-pre.2 do not. Plugins can queue entity updates from other threads. Those updates are held and applied in order on the player's world thread just before that tick's entity packet is built. They do not throw "Entity is not visible!" and are discarded if the entity is gone, in another world or out of view by then, or if the player changes world first. Up to 65,536 updates can wait per player. Further ones are dropped with `[Refixes-Early] Dropped an entity update that another thread queued for a player whose world is not sending entity updates: 65536 are already waiting (EntityUpdateReuse)`, at most once a minute. Plugins that read or change a viewer's update map directly are not covered.

## Tuning

`Mixins.Tuning`

| Key | Default | Description |
|-----|---------|-------------|
| `ChunkStreaming` | `false` | Applies [section send limits and generation radius](/mod/refixes/configuration#early-patches). |
| `AdaptiveChunkStreaming` | `false` | Adjusts [section send limits](/mod/refixes/configuration#early-patches) for remote players as network queues and world tick load change. Leaves LAN and local players alone. `ChunkStreaming` takes priority if both are on. |
| `WorldMapExistingTerrain` | `false` | Draws the map from existing chunk columns only and does not generate new ones. A tile stays black until its column and the eight around it have generated, so the outer edge of generated terrain is not drawn. The map can load or generate the surface sections of those columns. In a world that does not save its chunks, a column that unloads while its tile is being drawn can generate again. If a neighboring column disappears during rendering, the map retries the tile. A refresh keeps the old tile until the new image arrives. Fixed-area maps are unchanged. |
| `WorldMapLookahead` | `false` | Limits the radius of map tiles that the world map requests to [`Early.WorldMapLookaheadChunks`](/mod/refixes/configuration#early-patches). Tiles at the edge still read the neighboring chunk columns. The server keeps its shared map images for Hytale's own radius. Fixed-area maps and a map view radius set by an admin are unchanged. |
| `CubicVerticalRadius` | `false` | In worlds that load single sections (RocksDB storage with a cubic generator, such as Flat, Void and CubicTest), limits each player's view to [`Early.CubicVerticalRadius`](/mod/refixes/configuration#early-patches) sections above and below, for loading, unloading and generation. |
| `TickWait` | `true` | After a tick that took less than half the tick interval, Refixes can sleep through part of Hytale's spin wait to save CPU. If nine 100 us test sleeps overshoot by more than 500 us at the median, Refixes keeps Hytale's spin and logs `[Refixes-Early] TickWait: a 100 us park typically overshot by <n> us here, keeping vanilla's tick spin`. [`Early.TickWaitRecoveryTicks`](/mod/refixes/configuration#early-patches) keeps the spin for a few light ticks after a heavy one. |
| `PathfindingLimits` | `false` | Applies the per-search `Early.Pathfinding*` limits. |
| `QuicInitialCongestionWindow` | `false` | Applies [`Early.QuicInitialCongestionWindowPackets`](/mod/refixes/configuration#quic-congestion-window) to new QUIC connections. |

`WorldMapLookahead` trades map coverage for less work generating terrain. At view radius 24, setting `Early.WorldMapLookaheadChunks` to `12` instead of Hytale's radius of 32 cut tile requests by about 45%. Process CPU fell by 18.3% [17.0, 19.6] on Hytale 0.8.3 and 17.8% [16.0, 19.5] on 0.9.0-pre.2. World busy time fell by 0.67 and 0.47 ms per tick respectively. Each version had 4 pairs of 90 s flights over new terrain with one simulated player. Resident memory did not change measurably. Players see less of the map and some tiles at the leading edge appeared 1 to 2 seconds later.

Hytale has its own limit for the map radius. `"WorldMap": {"ViewRadiusMax": 12}` in the server `config.json` caps every world, and `WorldMapConfig` in a world config sets the limit for that world. Hytale's map radius is twice the view radius, at most 32, and at most `ViewRadiusMax`. At equal radius, this limit and `WorldMapLookahead` cost the same CPU and generated the same terrain, so most servers do not need the switch. `WorldMapLookahead` differs in two ways. It leaves fixed-area maps alone, and a radius set with `/worldmap viewradius set` still applies. Hytale's limit also shrinks the radius of compass markers.

For a server that wants the saving without gaps, set `ViewRadiusMax` to 1.5 times the view radius. At view radius 12, a map radius of 18 instead of 24 cut process CPU by about 9.5% and world generation by about 19%, and no tile within 12 chunks was missing. A map radius equal to the view radius cut process CPU by about 21% and world generation by about 40%, but a strip of up to 25 tiles at the leading edge stayed black for 1 to 2 seconds while a player flew. From view radius 22, 1.5 times the view radius reaches Hytale's limit of 32 and changes nothing. Each comparison had 4 pairs of flights over new terrain with one simulated player on one host, on Hytale 0.8.3 and 0.9.0-pre.2.

`Early.TickWaitRecoveryTicks` only helps when heavy ticks come every few ticks. On one host with an 18 ms burst every fourth tick, setting it to `3` instead of `0` reduced busy time on the first light tick after each burst by 2.03 ms [1.76, 2.30] on Hytale 0.8.3 and 2.14 ms [1.49, 2.80] on 0.9.0-pre.2 (6 pairs per version). The world then used as much CPU as with `TickWait` off. With the same burst only every 30th tick, no value from 1 to 8 reduced the slower light ticks after it on either of two hosts (6 blocks per host and version), and each tick of recovery cost about 3.3 ms of world thread CPU per burst. These runs measured time spent in a tick, not player latency. Leave it at `0` unless your heavy ticks come every few ticks and the light ticks right after them are measurably slower than other light ticks.

With `ChunkStreaming`, the per-second limit is set once when a player joins. The per-tick limit is set again in each world the player enters, from that world's storage. A per-tick value set with `/chunk maxsendrate` stays across world changes unless it equals the value Refixes set last.

`AdaptiveChunkStreaming` estimates how fast the server can send terrain, not how fast the client renders it. A recent report of a high client packet queue limits the rate to the initial value or lower. The report does not confirm that any particular section arrived.

Adaptive streaming needs packet statistics on the Chunks channel. Some transports, including Netty QUIC, can lack them. Refixes warns once and leaves the original limits alone until statistics are available. If statistics stop after pacing starts, the rate returns to the configured initial value. An explicit per-tick limit set before the first adaptive update keeps the tracker on manual limits. After that update, changing either limit to a different value stops adaptive updates for that tracker.

## Measured effect

The four opt-in results above come from Refixes 0.10.6 development builds, not the release JAR. Each comparison paired runs on the same host and Hytale version. Brackets give 95% confidence intervals for the mean paired difference. A pair of runs counts as one observation, not each tick or section.

The tables below compare the Refixes 0.10.7 release JAR at its defaults with the same server started through Hyinit without Refixes. Hytale 0.8.3 and 0.9.0-pre.2 ran on one AMD Ryzen 9 9950X host, each server on its own 8 CPU cores with a 4 GB heap. Players are synthetic clients inside the server process, not real game clients. Worlds use seed 20261115, the default generator, RocksDB storage and view radius 12. Each scenario had 4 pairs of runs per Hytale version, one run of each arm per pair. The two Hytale versions ran at the same time on separate cores and are not compared with each other. MSPT is the mean time the world thread spends working inside a tick. A change marked not resolved has a confidence interval that includes zero.

**Summary.**
- With players online, world thread CPU per tick is 29.5 to 54.3% lower in every scenario. Most of this saving comes from `TickWait`, which sleeps through Hytale's spin wait between ticks.
- Ticks themselves get slightly longer on worlds that are already loaded. Where the change is resolved, MSPT is 4.9 to 28.7% higher, which is 0.15 to 0.55 ms. The crowds on 0.9.0-pre.2 show up to 18.9% or 0.82 ms more, but those changes are not resolved.
- The real gains are memory and new terrain. In a 5-minute flight over new terrain, MSPT is 11.6% lower on 0.8.3 and 5.7% lower on 0.9.0-pre.2, and the largest heap after GC is about half.
- In 20-minute flights, Hytale alone ran out of memory in all 4 runs. Refixes finished every run with the heap under 2 GB.
- Every scenario held 30 TPS with and without Refixes (means of 29.91 to 30.22), so these tests cannot show a TPS gain.

An earlier per-switch test of Refixes 0.10.4 (250 NPCs, Hytale 0.8.2 and 0.9.0-pre.1.1) found no default switch other than `TickWait` with a resolved tick time cost among those it timed one by one. Turning `TickWait` off lowered world busy time by 6.8% [3.7, 9.9] on 0.9.0-pre.1.1 but raised world thread CPU by 81.0% [76.7, 85.4].

**Flight over new terrain.** One player flew 5 minutes at 13 blocks per second across terrain that had not been generated.

| Measurement | Hytale | Hytale alone | Refixes defaults | Change with Refixes |
| --- | --- | --- | --- | --- |
| MSPT mean | 0.8.3 | 6.03 ms | 5.33 ms | -11.6% [-12.9, -10.4] |
| MSPT mean | 0.9.0-pre.2 | 5.34 ms | 5.04 ms | -5.7% [-8.2, -3.2] |
| World thread CPU per tick | 0.8.3 | 9.20 ms | 5.23 ms | -43.2% [-44.0, -42.4] |
| World thread CPU per tick | 0.9.0-pre.2 | 8.58 ms | 4.95 ms | -42.3% [-43.9, -40.7] |
| Process CPU | 0.8.3 | 1.247 cores | 1.151 cores | -7.7% [-9.5, -5.9] |
| Process CPU | 0.9.0-pre.2 | 1.132 cores | 1.069 cores | -5.6% [-6.9, -4.3] |
| Largest heap after GC | 0.8.3 | 4,095 MB | 1,858 MB | -54.6% [-57.7, -51.5] |
| Largest heap after GC | 0.9.0-pre.2 | 3,548 MB | 1,922 MB | -45.7% [-50.5, -40.9] |
| GC pause, flight start to settle end | 0.8.3 | 1,752 ms | 1,006 ms | -42.6% [-44.1, -41.1] |
| GC pause, flight start to settle end | 0.9.0-pre.2 | 1,139 ms | 918 ms | -19.2% [-25.6, -12.8] |
| Generated columns | 0.8.3 | 6,248 | 6,244 | -0.1% [-1.4, +1.3], not resolved |
| Generated columns | 0.9.0-pre.2 | 6,235 | 6,237 | +0.0% [-0.2, +0.3], not resolved |

**20-minute flight.** The same flight for 20 minutes, 2 runs per version and arm. The Refixes runs held the heap after GC between 1.01 and 1.72 GiB from minute 2 onward. The 4 runs with the tuned opt-ins below also finished, with the largest heap after GC between 1,777 and 1,995 MB and no full GC.

| Measurement | Hytale | Hytale alone | Refixes defaults |
| --- | --- | --- | --- |
| Ran out of memory | 0.8.3 | 2 of 2 runs, after 11.4 and 11.7 min | 0 of 2 runs |
| Ran out of memory | 0.9.0-pre.2 | 2 of 2 runs, after 13.0 and 13.1 min | 0 of 2 runs |
| Largest heap after GC | 0.8.3 | 4,096 and 4,095 MB | 1,794 and 1,853 MB |
| Largest heap after GC | 0.9.0-pre.2 | 4,096 and 4,095 MB | 1,960 and 1,949 MB |
| Most unsaved sections | 0.8.3 | 45,190 and 45,070 | 802 and 722 |
| Most unsaved sections | 0.9.0-pre.2 | 46,740 and 46,425 | 719 and 760 |
| Full GC count | 0.8.3 | 244 and 270 | 0 and 0 |
| Full GC count | 0.9.0-pre.2 | 341 and 362 | 0 and 0 |

**Flight over a pregenerated world.** The same 5-minute route over a copy of a world where the terrain already exists.

| Measurement | Hytale | Hytale alone | Refixes defaults | Change with Refixes |
| --- | --- | --- | --- | --- |
| MSPT mean | 0.8.3 | 3.77 ms | 4.04 ms | +7.0% [+4.4, +9.7] |
| MSPT mean | 0.9.0-pre.2 | 3.61 ms | 3.88 ms | +7.5% [+5.9, +9.0] |
| World thread CPU per tick | 0.8.3 | 7.13 ms | 4.04 ms | -43.3% [-44.1, -42.5] |
| World thread CPU per tick | 0.9.0-pre.2 | 6.99 ms | 3.89 ms | -44.3% [-45.2, -43.4] |
| Process CPU | 0.8.3 | 0.407 cores | 0.278 cores | -31.7% [-33.2, -30.2] |
| Process CPU | 0.9.0-pre.2 | 0.386 cores | 0.257 cores | -33.4% [-34.7, -32.1] |
| Largest heap after GC | 0.8.3 | 2,178 MB | 2,273 MB | +4.4% [-2.9, +11.8], not resolved |
| Largest heap after GC | 0.9.0-pre.2 | 2,426 MB | 2,448 MB | +1.0% [-9.6, +11.7], not resolved |

**Crowd.** 10 or 100 players each walk their own loop at 1 block per second on pregenerated terrain. Runs with 25 and 50 players are not shown. Their world thread CPU change lies between these two, and none of their MSPT changes is resolved.

| Measurement | Hytale | Hytale alone | Refixes defaults | Change with Refixes |
| --- | --- | --- | --- | --- |
| MSPT mean, 10 players | 0.8.3 | 2.88 ms | 3.22 ms | +12.3% [-1.4, +25.9], not resolved |
| MSPT mean, 10 players | 0.9.0-pre.2 | 2.81 ms | 3.25 ms | +16.0% [+1.2, +30.9] |
| World thread CPU per tick, 10 players | 0.8.3 | 6.31 ms | 3.27 ms | -48.2% [-50.8, -45.5] |
| World thread CPU per tick, 10 players | 0.9.0-pre.2 | 6.22 ms | 3.30 ms | -46.8% [-51.8, -41.9] |
| Process CPU, 10 players | 0.8.3 | 0.259 cores | 0.131 cores | -49.5% [-50.8, -48.2] |
| Process CPU, 10 players | 0.9.0-pre.2 | 0.256 cores | 0.128 cores | -50.0% [-55.0, -45.1] |
| MSPT mean, 100 players | 0.8.3 | 5.96 ms | 6.36 ms | +7.0% [-3.0, +17.0], not resolved |
| MSPT mean, 100 players | 0.9.0-pre.2 | 5.29 ms | 6.11 ms | +15.6% [-4.5, +35.6], not resolved |
| World thread CPU per tick, 100 players | 0.8.3 | 9.37 ms | 6.39 ms | -31.7% [-36.4, -27.1] |
| World thread CPU per tick, 100 players | 0.9.0-pre.2 | 8.71 ms | 6.14 ms | -29.5% [-41.1, -17.8] |
| Process CPU, 100 players | 0.8.3 | 0.400 cores | 0.279 cores | -30.4% [-34.7, -26.0] |
| Process CPU, 100 players | 0.9.0-pre.2 | 0.376 cores | 0.265 cores | -29.5% [-38.1, -20.8] |

**Idle with one player.** One player stands on loaded, settled terrain for 300 seconds.

| Measurement | Hytale | Hytale alone | Refixes defaults | Change with Refixes |
| --- | --- | --- | --- | --- |
| MSPT mean | 0.8.3 | 1.97 ms | 2.44 ms | +23.7% [+10.2, +37.2] |
| MSPT mean | 0.9.0-pre.2 | 1.93 ms | 2.47 ms | +28.7% [+3.7, +53.6] |
| World thread CPU per tick | 0.8.3 | 5.45 ms | 2.49 ms | -54.3% [-57.8, -50.7] |
| World thread CPU per tick | 0.9.0-pre.2 | 5.44 ms | 2.53 ms | -53.5% [-61.5, -45.6] |
| Process CPU | 0.8.3 | 0.229 cores | 0.105 cores | -54.3% [-56.6, -51.9] |
| Process CPU | 0.9.0-pre.2 | 0.218 cores | 0.091 cores | -58.4% [-64.2, -52.6] |
| Heap after GC, end of window | 0.8.3 | 776 MB | 774 MB | -0.1% [-3.2, +3.0], not resolved |
| Heap after GC, end of window | 0.9.0-pre.2 | 736 MB | 746 MB | +1.4% [+0.5, +2.4] |

**250 NPCs.** 250 idle sheep inside the entity tracking range of one player, flat world created at boot, chunk saving on, 20-second window. The NPC averages include a fifth run per arm. The changes use the 4 pairs.

| Measurement | Hytale | Hytale alone | Refixes defaults | Change with Refixes |
| --- | --- | --- | --- | --- |
| MSPT mean | 0.8.3 | 3.31 ms | 3.78 ms | +12.8% [+6.5, +19.1] |
| MSPT mean | 0.9.0-pre.2 | 3.25 ms | 3.40 ms | +4.9% [+0.2, +9.5] |
| World thread CPU per tick | 0.8.3 | 6.68 ms | 3.80 ms | -43.7% [-46.9, -40.6] |
| World thread CPU per tick | 0.9.0-pre.2 | 6.62 ms | 3.46 ms | -48.1% [-49.6, -46.6] |
| Process CPU | 0.8.3 | 0.307 cores | 0.166 cores | -46.2% [-47.7, -44.7] |
| Process CPU | 0.9.0-pre.2 | 0.321 cores | 0.158 cores | -51.7% [-55.0, -48.4] |
| Heap after GC, end of window | 0.8.3 | 459 MB | 323 MB | -29.4% [-29.6, -29.2] |
| Heap after GC, end of window | 0.9.0-pre.2 | 361 MB | 426 MB | -1.3% [-2.7, +0.1], not resolved |

**Tuned opt-ins.** A third arm added `SectionSerializationScratch`, `GeneratorBufferCapacity` and `WorldMapLookahead` with `WorldMapLookaheadChunks` at `18`, `GeneratorBufferMaxMiB` at `16` and `GeneratorBufferBiomePercent` at `32`. Compared with defaults, the clear difference was on new terrain. There it generated 23.3% fewer columns on 0.8.3 (6,244 against 4,787) and 23.7% fewer on 0.9.0-pre.2 (6,237 against 4,758). MSPT was 1.1% [0.0, 2.2] lower on 0.8.3 (5.33 against 5.27 ms) and 3.5% [-0.8, 7.8] lower on 0.9.0-pre.2 (5.04 against 4.86 ms, not resolved). Process CPU was 13.3% and 15.1% lower. On loaded worlds most changes against defaults were not resolved. The resolved ones were small, such as 4.8% lower MSPT with 10 players on 0.8.3 (3.22 against 3.07 ms). One exception is 0.8.3 with 250 NPCs, where the tuned arm used 15.3% more process CPU (0.166 against 0.191 cores) and ended the window with 131 MB more heap after GC (323 against 454 MB). MSPT there did not change measurably.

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

`/patchcounters` requires `hytale.command.refixes.patchcounters`. It shows, for each counted switch since server start, whether it is on, how often its code ran and how often it changed the result. Counts do not measure time saved. Counters cover `SpawnManagerRecalc`, `RepulsionTicker`, `RepulsionNeighbors`, `DefaultMovementResistance`, `FlockSensorGate`, `GeneratorAllocations`, `GeneratorBufferCapacity`, `CodecMetadata`, `AssetPartSnapshotSharing`, `EffectRefreshSync`, `EntityUpdateReuse`, `WorldMapExistingTerrain`, `CubicVerticalRadius`, `TickWait`, `PathfindingLimits` and `ChunkSaveQueueOrder`.

## Experimental

`Mixins.Experimental`

This switch can make NPCs wait for a path. Test it on a copy of your world first. A search can use more than what is left of a tick's budget, so the [limits](/mod/refixes/configuration#early-patches) are not exact.

| Key | Default | Description |
|-----|---------|-------------|
| `PathfindingBudget` | `false` | Can delay NPC paths through `Early.PathfindingMaxNewSearchesPerTick` and `Early.PathfindingMaxNodeExpansionsPerTick`. |

## Known issues

- **If the server process dies during a world transfer, an NPC can be lost or duplicated.** Hytale removes the NPC from the old world before it adds it to the new one, and each world saves on its own. If only the old world saved, the NPC is in neither. If only the new world saved, it is in both. `Mixins.Correctness.WorldTransfer` returns an NPC that the new world refuses. It cannot help when the process is killed. Vanilla Hytale has the same gap.
- **Ticks can take longer with `TickWait` on.** If the server has spare CPU but individual ticks often run late, compare `TickWait` on and off on the same machine with the same players and world. See [Measured effect](#measured-effect).
