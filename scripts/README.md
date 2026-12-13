# Scripts

## Porting worksheet

When porting to a new Hytale version, `worksheet` lists every Mixin whose Hytale targets changed between two server JARs. It runs the given Hyinit with `--check-mixins --report` on the new server, so Hyinit decides which targets changed, and reads their old and new code from the two server JARs itself. For each Mixin it shows the switch, the injectors with their method selectors and `@At` targets, and a unified diff of each changed target member. For missing members it shows the old member and the closest members in the new class.

```sh
python3 scripts/verify.py worksheet --java-home "$JAVA_HOME" \
  --hyinit-jar Hyinit.jar --refixes-jar build/bundle/refixes-X.X.X.jar \
  --baseline-server-jar Server-old.jar --server-jar Server-new.jar \
  --source-old hss-old --source-new hss-new --output-dir verify
```

The Refixes JAR must be built for the old version, since its Mixin set and fingerprints are the ones checked. The Hyinit JAR must be 0.6.0 or newer. When Hyinit compared the fingerprints of another Hytale version than the baseline server JAR, the worksheet says so in its first lines. `--source-old` and `--source-new` are optional checkouts of the Hytale shared source at the commits of the two servers, for example `git -C hytale-shared-source worktree add --detach ../hss-old <commit>`. With them the diffs show Java source, without them normalized bytecode. The result is `verify/worksheet/worksheet.md`, with Hyinit's report in `report.json` and the code of the changed members in `worksheet.json`. `all` does not run it.

## Live checks

`live` boots one server with assets and checks two fixes that need live stores. It adds a chunk loader, runs `/chunk unload` on its column and expects the command to succeed and the column to be loaded again. It also starts with a shared instance world whose removal Hytale has already begun and expects Refixes to leave that world to Hytale.

```sh
python3 scripts/verify.py live --java-home "$JAVA_HOME" \
  --hyinit-jar Hyinit.jar --refixes-jar build/bundle/refixes-X.X.X.jar \
  --server-jar Server.jar --assets Assets.zip --output-dir verify
```

The server log is `verify/live/logs/live.log`. `all` does not run it, and only one Hytale server can run on a host at a time.

## Queue limits

`queue-limits` runs Hyinit without assets against three queue-limit configurations and checks the outgoing packet queues on the Netty and Quiche transports. Besides the broadcast waits and limits, it drives the stopped-stream probe against a real libquiche connection and expects it to close the connection. `all` runs it.

```sh
python3 scripts/verify.py queue-limits --java-home "$JAVA_HOME" \
  --hyinit-jar Hyinit.jar --refixes-jar build/bundle/refixes-X.X.X.jar \
  --server-jar Server.jar --output-dir verify
```

## IPv4 fallback

`ipv4-fallback` runs Hyinit twice without assets. The first JVM has no IPv6, through `-Djava.net.preferIPv4Stack=true -Dio.netty.transport.noNative=true`, and expects the QUIC transport to start, warn that IPv6 is not available and bind IPv4, and a wildcard bind to ask only for `0.0.0.0`. The second JVM has IPv6 and expects the `::`, `0.0.0.0` and `::1` binds and no warning. Refixes has no patch here: both JVMs check that Hytale's own IPv4 fallback works with Refixes loaded. It needs a host with IPv6, and `all` runs it.

```sh
python3 scripts/verify.py ipv4-fallback --java-home "$JAVA_HOME" \
  --hyinit-jar Hyinit.jar --refixes-jar build/bundle/refixes-X.X.X.jar \
  --server-jar Server.jar --output-dir verify
```

## A backport without its fix

`apply --switch-off Mixins.Category.Switch` turns that switch off in default mode, repeatable. Run it on the Hytale version the backport is for, with `--assets`, to see the switch's regression fail without the fix. The default-mode run then stops at the failing check.

```sh
python3 scripts/verify.py apply --java-home "$JAVA_HOME" \
  --hyinit-jar Hyinit.jar --refixes-jar build/bundle/refixes-X.X.X.jar \
  --server-jar Server.jar --assets Assets.zip --output-dir verify \
  --switch-off Mixins.Correctness.FluidSectionSerializeLock
```

## Benchmarks

`bench/bench.py` boots real servers with a probe early plugin and measures one scenario per call. Each run waits for quiet cores, pins the JVM with `taskset`, repeats a run with less than 90 percent quiet seconds and checks from the startup log that each arm applied the intended Mixins. Arms run in ABBA order. `--blocks 2` gives each arm 4 runs.

Scenarios:
- `hns`, `hs`, `hsnr`, `h8`: 250 or 800 Sheep on a flat world with one simulated player. `hns` and `h8` give each NPC a repulsion component and turn chunk saving off, `hs` saves chunks, `hsnr` saves chunks without repulsion.
- `sc`: a world NPC spawn file is loaded again on a server with 20 worlds and 2,420 loaded chunks.
- `fl12`, `fl24`: one player flies at 13 blocks per second over a new RocksDB world at view radius 12 or 24.

Arms are `none` for Refixes absent, `defaults`, `<Switch>-on` or `<Switch>-off` for one switch flipped from its default, or `Section.Switch=true+Section.Other=false`. `python3 scripts/bench/bench.py arms` lists them.

```sh
python3 scripts/bench/bench.py run --java-home "$JAVA_HOME" --server-jar Server.jar --assets Assets.zip \
  --hyinit-jar Hyinit.jar --refixes-jar build/bundle/refixes-X.X.X.jar --mixin-jar sponge-mixin-0.17.5+mixin.0.8.7.jar \
  --output-dir bench --scenario hns --arms none defaults TickWait-off --blocks 2
python3 scripts/bench/bench.py report --output-dir bench
```

The horde scenarios light their sections during warm-up, before the measured window, so their `lightingCpuSeconds` is 0 and the patch counters in `refixesPatchCountersBefore` and `refixesPatchCounters` of `ai-result.json` match. Use the flight scenarios for lighting figures.

`--counters` runs each arm once with `Mixins.Diagnostics.PatchCounters` on and stores the counters, so you can check that a scenario reaches a patch before timing it. Counter runs never enter the report. `--jfr` records a profile and stores the share of world thread samples whose innermost Hytale frame was reached through a Refixes method, `profiles` prints it. The report gives n as runs used out of runs made, the coefficient of variation and the change against `--baseline` with a Welch 95 percent interval. A star marks an interval that excludes zero. CPU figures use only runs with at least 90 percent quiet seconds. Hytale 0.9.0-pre.1.1 needs a Java 27 `--java-home`. Use the assets of the same Hytale version as the server, and run one benchmark per host at a time.

### Still missing: many players joining at once

`AssetPartSnapshotSharing` is off by default and has never been measured. No scenario reaches it, and the horde and flight probes cannot reach it either. Their synthetic player drops every packet, and Hytale builds asset part packets only for a real connection. A test that could decide whether to bring it back:

1. Start a server with a large asset pack, so each joining player receives several hundred MiB of asset parts.
2. Connect 10, then 30 real clients in the same second through the QUIC client that `queue-limits` already drives.
3. Record peak heap, peak direct memory, the time until each client has joined and the number of disconnects. Run each count 4 times with the patch on and off in ABBA order.
4. Count cached asset part packets per join with `Mixins.Diagnostics.PatchCounters` first, to prove the test reaches the patch.

Recommend the switch only if peak memory drops clearly and join time does not get worse.
