---
title: "Benchmarks"
order: 4
published: true
---

These are the measurements behind the advice in [Patches](/mod/refixes/patches) and [Configuration](/mod/refixes/configuration).

## Refixes defaults against Hytale alone

The tables in this section compare the Refixes 0.10.7 release JAR at its defaults with the same server started through Hyinit without Refixes. Hytale 0.8.3 and 0.9.0-pre.2 ran on one AMD Ryzen 9 9950X host, each server on its own 8 CPU cores with a 4 GB heap. Players are synthetic clients inside the server process, not real game clients. Worlds use seed 20261115, the default generator, RocksDB storage and view radius 12. Each scenario had 4 pairs of runs per Hytale version, one run of each arm per pair. The two Hytale versions ran at the same time on separate cores and are not compared with each other. MSPT is the mean time the world thread spends working inside a tick. A change marked not resolved has a confidence interval that includes zero.

[Measured effect](/mod/refixes/patches#measured-effect) summarizes the results.

An earlier 0.10.4 test timed some default switches one by one with 250 NPCs on Hytale 0.8.2 and 0.9.0-pre.1.1. Among them, only `TickWait` had a resolved tick time cost. In that earlier 0.10.4 test, turning `TickWait` off lowered world busy time by 6.8% [3.7, 9.9] on 0.9.0-pre.1.1 but raised world thread CPU by 81.0% [76.7, 85.4].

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

**250 NPCs.** 250 idle sheep inside the entity tracking range of one player, flat world created at boot, chunk saving on, 20-second window.

| Measurement | Hytale | Hytale alone | Refixes defaults | Change with Refixes |
| --- | --- | --- | --- | --- |
| MSPT mean | 0.8.3 | 3.32 ms | 3.74 ms | +12.8% [+6.5, +19.1] |
| MSPT mean | 0.9.0-pre.2 | 3.20 ms | 3.35 ms | +4.9% [+0.2, +9.5] |
| World thread CPU per tick | 0.8.3 | 6.67 ms | 3.75 ms | -43.7% [-46.9, -40.6] |
| World thread CPU per tick | 0.9.0-pre.2 | 6.58 ms | 3.41 ms | -48.1% [-49.6, -46.6] |
| Process CPU | 0.8.3 | 0.306 cores | 0.165 cores | -46.2% [-47.7, -44.7] |
| Process CPU | 0.9.0-pre.2 | 0.323 cores | 0.156 cores | -51.7% [-55.0, -48.4] |
| Heap after GC, end of window | 0.8.3 | 458 MB | 323 MB | -29.4% [-29.6, -29.2] |
| Heap after GC, end of window | 0.9.0-pre.2 | 432 MB | 426 MB | -1.3% [-2.7, +0.1], not resolved |

**Tuned opt-ins.** A third arm added `SectionSerializationScratch`, `GeneratorBufferCapacity` and `WorldMapLookahead` with `WorldMapLookaheadChunks` at `18`, `GeneratorBufferMaxMiB` at `16` and `GeneratorBufferBiomePercent` at `32`. Compared with defaults, the clear difference was on new terrain. There it generated 23.3% fewer columns on 0.8.3 (6,244 against 4,787) and 23.7% fewer on 0.9.0-pre.2 (6,237 against 4,758). MSPT was 1.1% [0.0, 2.2] lower on 0.8.3 (5.33 against 5.27 ms) and 3.5% [-0.8, 7.8] lower on 0.9.0-pre.2 (5.04 against 4.86 ms, not resolved). Process CPU was 13.3% and 15.1% lower. On loaded worlds most changes against defaults were not resolved. The resolved ones were small, such as 4.8% lower MSPT with 10 players on 0.8.3 (3.22 against 3.07 ms). One exception is 0.8.3 with 250 NPCs, where the tuned arm used 15.3% [10.1, 20.5] more process CPU (0.165 against 0.190 cores) and ended the window with 131 MB [129, 133] more heap after GC (323 against 454 MB). MSPT there did not change measurably.

## Single switches

The results for `GeneratorBufferCapacity`, `SectionSerializationScratch`, `WorldMapLookahead` and `TickWaitRecoveryTicks` come from Refixes 0.10.6 development builds, not the release JAR. Each comparison paired runs on the same host and Hytale version. Brackets give 95% confidence intervals for the mean paired difference. A pair of runs counts as one observation, not each tick or section.

### GeneratorBufferCapacity

`GeneratorBufferCapacity` reduced the time to fill a radius of 12 chunks in a V2 Seedling world on Hytale 0.9.0-pre.2. With the switch off the mean was 38.4 s. With it on at the default budget of 16 MiB and 32% for Biome, the mean was 24.7 s. Four pairs passed the timing checks. Within those pairs the saving was 14.0 s [12.2, 15.8]. The two means include all accepted runs, not just complete pairs.

Compared with a 32 MiB budget that gave both buffers the same number of extra containers (`GeneratorBufferBiomePercent` set to `-1`), the default budget filled the view 0.66 s [0.24, 1.07] faster in 3 pairs and used 14.2 MiB [12.5, 15.9] less heap at the end of the fill in 6 pairs. An earlier test of that 32 MiB setting found no measurable speedup on Hytale 0.8.3.

### SectionSerializationScratch

`SectionSerializationScratch` reduced allocation per saved section on RocksDB save threads by 9.0% [8.8, 9.2] on Hytale 0.8.3 and 8.9% [8.6, 9.2] on 0.9.0-pre.2. Allocation across the process fell by about 3%. Each version had 6 pairs of runs with saving on, a 60 s flight at view radius 12 and 40 s after the flight. We found no measurable change in garbage collection pauses, resident memory or world busy time. In a 5 minute flight at view radius 12 with the other defaults on, the garbage collector reclaimed 2.28 GB [1.28, 3.29] less on 0.8.3 and 2.30 GB [1.21, 3.38] less on 0.9.0-pre.2, out of about 50 GB, with 4 runs per arm. Tick times, collection count and pause time, process CPU and generated chunks did not change measurably.

### WorldMapLookahead

`WorldMapLookahead` trades map coverage for less work generating terrain. At view radius 24, setting `Early.WorldMapLookaheadChunks` to `12` instead of Hytale's radius of 32 cut tile requests by about 45%. Process CPU fell by 18.3% [17.0, 19.6] on Hytale 0.8.3 and 17.8% [16.0, 19.5] on 0.9.0-pre.2. World busy time fell by 0.67 and 0.47 ms per tick respectively. Each version had 4 pairs of 90 s flights over new terrain with one simulated player. Resident memory did not change measurably. Players see less of the map and some tiles at the leading edge appeared 1 to 2 seconds later.

### TickWaitRecoveryTicks

`Early.TickWaitRecoveryTicks` only helps when heavy ticks come every few ticks. On one host with an 18 ms burst every fourth tick, setting it to `3` instead of `0` reduced busy time on the first light tick after each burst by 2.03 ms [1.76, 2.30] on Hytale 0.8.3 and 2.14 ms [1.49, 2.80] on 0.9.0-pre.2 (6 pairs per version). The world then used as much CPU as with `TickWait` off. With the same burst only every 30th tick, no value from 1 to 8 reduced the slower light ticks after it on either of two hosts (6 blocks per host and version), and each tick of recovery cost about 3.3 ms of world thread CPU per burst. These runs measured time spent in a tick, not player latency. Leave it at `0` unless your heavy ticks come every few ticks and the light ticks right after them are measurably slower than other light ticks.

## World map radius

For a server that wants the saving without gaps, set `ViewRadiusMax` to 1.5 times the view radius. At view radius 12, a map radius of 18 instead of 24 cut process CPU by about 9.5% and world generation by about 19%, and no tile within 12 chunks was missing. A map radius equal to the view radius cut process CPU by about 21% and world generation by about 40%, but a strip of up to 25 tiles at the leading edge stayed black for 1 to 2 seconds while a player flew. From view radius 22, 1.5 times the view radius reaches Hytale's limit of 32 and changes nothing. Each comparison had 4 pairs of flights over new terrain with one simulated player on one host, on Hytale 0.8.3 and 0.9.0-pre.2.

## BackgroundSaveWaitSeconds

In kill tests on RocksDB worlds (Refixes 0.10.4, Hytale 0.8.2 and 0.9.0-pre.1.1, 10 trials per case), grass was made to spread in a section that had just been saved, and the server was killed 2 to 20 seconds after the spread began. With the default 5 seconds, a kill after 6, 9 or 12 seconds left most of the grass on disk in every trial, where 15 seconds lost all of it in every trial. A kill after 2 or 4 seconds lost all of it with either setting, and a kill after 20 seconds kept nearly all of it with either setting. Hytale alone does not mark such a section for saving and kept none of the grass in any trial at any tested delay.

In a 3-minute flight at view radius 12 on RocksDB, `15` against `5` wrote about 12% less to disk (-11.8% [-13.6, -10.0] on Hytale 0.9.0-pre.1.1, -12.4% [-15.6, -9.2] on 0.8.2, 3 runs per arm, one player, 4 GB heap).
