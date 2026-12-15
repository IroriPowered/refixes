import argparse
import fcntl
import hashlib
import json
import math
import os
import re
import shutil
import statistics
import subprocess
import threading
import time
import uuid
import base64
import zipfile
from pathlib import Path

HERE = Path(__file__).resolve().parent
REPO = HERE.parents[1]
PLUGIN = REPO / "early/src/main/java/cc/irori/refixes/early/RefixesMixinPlugin.java"
STATE = re.compile(r"\[Refixes\]\s+- \[( |x)\] ([\w$]+)\s*$", re.M)
SKIPPED = re.compile(r"\[Refixes\] Skipped switches: (.*)$", re.M)
HEALTH = re.compile(r"Mixin transformation of .* failed|InjectionError|InvalidMixinException|current compatibility version")
T975 = {1: 12.706, 2: 4.303, 3: 3.182, 4: 2.776, 5: 2.571, 6: 2.447, 7: 2.365, 8: 2.306, 9: 2.262, 10: 2.228, 11: 2.201,
        12: 2.179, 13: 2.160, 14: 2.145, 15: 2.131, 16: 2.120, 18: 2.101, 20: 2.086, 25: 2.060, 30: 2.042}

HORDE = ("-Dai.hordeDistance=2 -Dai.hordeXOffset=16 -Dai.loadPad=4 -Dai.hordeWarmupMs=10000 -Dai.hordeMeasureMs=20000"
         " -Dai.hordeRole=Sheep").split()
SCENARIOS = {
    "hns": {"fixture": "horde", "world": "nosave", "props": ["-Dai.hordeCount=250", "-Dai.hordeRepulsion=DefaultRepulsion"]},
    "hs": {"fixture": "horde", "world": "save", "props": ["-Dai.hordeCount=250", "-Dai.hordeRepulsion=DefaultRepulsion"]},
    "hsnr": {"fixture": "horde", "world": "save", "props": ["-Dai.hordeCount=250"]},
    "h8": {"fixture": "horde", "world": "nosave", "props": ["-Dai.hordeCount=800", "-Dai.hordeRepulsion=DefaultRepulsion"]},
    "sc": {"fixture": "spawnchange", "world": "nosave",
           "props": ["-Dai.scRadius=5", "-Dai.scSettleMs=15000", "-Dai.scWindowMs=30000"]},
    "fl12": {"fixture": "flight", "radius": 12},
    "fl24": {"fixture": "flight", "radius": 24},
}
FLIGHT = ("-Dtl.flightMs=90000 -Dtl.tailMs=15000 -Dtl.settleMs=25000 -Dtl.fillMaxMs=90000 -Dtl.mapWaitMs=150000"
          " -Dtl.speed=13.14").split()
METRICS = {
    "horde": ["worldCpuMsPerTick", "worldBusyMsPerTick", "processCpuSeconds", "lightingCpuSeconds", "worldAllocBytesPerTick",
              "processAllocBytesPerTick", "tickP99Ms"],
    "spawnchange": ["processCpuSeconds", "worldCpuSeconds", "processAllocBytes"],
    "flight": ["worldCpuMsPerTick", "worldBusyMsPerTick", "procCpuCores", "lightingCores", "worldgenCores", "worldAllocBytesPerTick",
               "gcPauseMs", "genColumns"],
}
CPU_METRICS = {"worldCpuMsPerTick", "worldBusyMsPerTick", "processCpuSeconds", "lightingCpuSeconds", "worldCpuSeconds", "procCpuCores",
               "lightingCores", "worldgenCores", "tickP99Ms"}


def toggles():
    text = PLUGIN.read_text()
    start = text.index("TOGGLES = List.of(")
    body = text[start:text.index(";", start)]
    out = {}
    for m in re.finditer(r'toggle\(\s*"(\w+)",\s*"(\w+)",\s*(true|false)((?:,\s*"[\w$]+")*)\s*\)', body):
        mixins = re.findall(r'"([\w$]+)"', m.group(4))
        out[f"{m.group(1)}.{m.group(2)}"] = (m.group(3) == "true", mixins)
    return out


def arms():
    t = toggles()
    out = {"none": None, "defaults": {}}
    for key, (default, mixins) in t.items():
        if mixins and key.split(".")[0] in ("Optimizations", "Tuning", "Experimental", "Correctness"):
            out[f"{key.split('.')[1]}-{'off' if default else 'on'}"] = {key: not default}
    return t, out


def refixes_json(overrides, counters):
    m = {}
    for key, value in (overrides or {}).items():
        section, name = key.split(".")
        m.setdefault(section, {})[name] = value
    if counters:
        m.setdefault("Diagnostics", {})["PatchCounters"] = True
    return json.dumps({"Mixins": m} if m else {})


def check_mixins(table, overrides, text):
    states = {name: mark for mark, name in STATE.findall(re.sub(r"\x1b\[[0-9;]*m", "", text))}
    if overrides is None:
        return ["Refixes mixin lines in the Refixes-absent arm"] if states else []
    if not states:
        return ["no [Refixes] mixin selection lines"]
    plain = re.sub(r"\x1b\[[0-9;]*m", "", text)
    skipped = {s.strip().removeprefix("Mixins.") for line in SKIPPED.findall(plain) for s in line.split(",")}
    problems = []
    for key, (default, mixins) in table.items():
        want = overrides.get(key, default) and key not in skipped
        if mixins and overrides.get(key) is True and not any(states.get(mixin) == "x" for mixin in mixins):
            problems.append(f"{key}: enabled, but none of its mixins was selected on this server")
        for mixin in mixins:
            got = states.get(mixin)
            if got is not None and got != ("x" if want else " "):
                problems.append(f"{key}: {mixin} expected {'on' if want else 'off'}")
    return problems


def busy(cpus):
    out = {}
    for line in Path("/proc/stat").read_text().splitlines():
        f = line.split()
        if f[0].startswith("cpu") and f[0][3:].isdigit() and int(f[0][3:]) in cpus:
            v = list(map(int, f[1:9]))
            out[int(f[0][3:])] = sum(v) - v[3] - v[4]
    return out


def cpu_list(spec):
    out = set()
    for part in spec.split(","):
        a, _, b = part.partition("-")
        out.update(range(int(a), int(b or a) + 1))
    return sorted(out)


def siblings(cpus):
    out = set()
    for c in cpus:
        path = Path(f"/sys/devices/system/cpu/cpu{c}/topology/thread_siblings_list")
        out.update(cpu_list(path.read_text().strip()) if path.exists() else [c])
    return sorted(out)


def wait_quiet(watch, limit=0.5, max_wait=600):
    t0 = time.time()
    while True:
        a = busy(watch)
        time.sleep(3)
        b = busy(watch)
        load = sum(b[c] - a[c] for c in a) / (3 * os.sysconf("SC_CLK_TCK"))
        if load < limit or time.time() - t0 > max_wait:
            return round(time.time() - t0, 1), round(load, 2)
        time.sleep(5)


class Sampler(threading.Thread):

    def __init__(self, pid, watch):
        super().__init__(daemon=True)
        self.pid, self.watch, self.rows, self.stop = pid, watch, [], threading.Event()

    def own(self):
        total = 0
        try:
            for t in os.listdir(f"/proc/{self.pid}/task"):
                try:
                    s = Path(f"/proc/{self.pid}/task/{t}/stat").read_text()
                    f = s[s.rindex(")") + 2:].split()
                    total += int(f[11]) + int(f[12])
                except (OSError, ValueError):
                    pass
        except OSError:
            return None
        return total

    def run(self):
        hz = os.sysconf("SC_CLK_TCK")
        a, o = busy(self.watch), self.own()
        while not self.stop.wait(1.0):
            b, p = busy(self.watch), self.own()
            if p is None or o is None:
                break
            self.rows.append({"epochMs": int(time.time() * 1000),
                              "foreignCores": round((sum(b[c] - a[c] for c in a) - (p - o)) / hz, 3)})
            a, o = b, p


class Bench:

    def __init__(self, args):
        for name in ("java_home", "server_jar", "assets", "hyinit_jar", "refixes_jar", "mixin_jar"):
            setattr(args, name, getattr(args, name).resolve())
        self.args = args
        self.out = args.output_dir.resolve()
        self.out.mkdir(parents=True, exist_ok=True)
        self.results = self.out / "results.jsonl"
        self.lock = self.out / ".lock"
        self.cpus = cpu_list(args.cpus)
        self.watch = siblings(self.cpus)
        self.table, self.arms = arms()
        self.version = server_version(args.server_jar)

    def probe(self, fixture):
        name = "flight" if fixture == "flight" else "horde"
        jar = self.out / f"probe-{name}-{self.version}.jar"
        if jar.exists():
            return jar
        classes = self.out / f"classes-{name}-{self.version}"
        shutil.rmtree(classes, ignore_errors=True)
        classes.mkdir()
        sources = sorted(str(p) for p in (HERE / name).rglob("*.java"))
        release = java_release(self.args.java_home)
        subprocess.run([str(self.args.java_home / "bin/javac"), "--release", release, "-nowarn", "-proc:none", "-cp",
                        os.pathsep.join(map(str, (self.args.server_jar, self.args.mixin_jar))), "-d", str(classes), *sources],
                       check=True)
        package = "local.tl" if name == "flight" else "local.ai"
        mixins = sorted(p.stem for p in (classes / package.replace(".", "/") / "mixin").glob("*.class") if "$" not in p.stem)
        with zipfile.ZipFile(jar, "w", zipfile.ZIP_DEFLATED) as z:
            z.writestr("manifest.json", json.dumps({"Group": "LocalBench", "Name": name.capitalize() + "Probe", "Version": "1.0.0",
                                                    "Mixins": [name + ".mixins.json"]}))
            z.writestr(name + ".mixins.json", json.dumps({"required": True, "minVersion": "0.8", "package": package + ".mixin",
                                                          "mixins": mixins, "injectors": {"defaultRequire": 1}}))
            for f in sorted(classes.rglob("*.class")):
                z.write(f, str(f.relative_to(classes)))
        return jar

    def runtime(self, label, scenario, overrides, counters, extra_config):
        spec = SCENARIOS[scenario]
        d = self.out / "runs" / label
        if d.exists():
            raise SystemExit(f"{d} exists, pick another label")
        (d / "earlyplugins").mkdir(parents=True)
        base = json.loads((HERE / "world-config.json").read_text())
        if spec["fixture"] == "flight":
            base.update({"Seed": 20261115, "ChunkStorage": {"Type": "RocksDb"}})
            names = ["default"]
        else:
            env = "Env_Zone1_Plains" if spec["fixture"] == "spawnchange" else "Default"
            base.update({"Seed": 424242, "IsSpawningNPC": False, "IsSpawnMarkersEnabled": False, "IsBlockSpawnersEnabled": False,
                         "IsUnloadingChunks": False, "IsGameTimePaused": True,
                         "WorldGen": {"Type": "Flat", "Layers": [{"From": 0, "To": 39, "BlockType": "Soil_Dirt", "Environment": env},
                                                                {"From": 39, "To": 40, "BlockType": "Soil_Grass", "Environment": env}]}})
            if spec["world"] == "nosave":
                base["IsSavingChunks"] = False
            names = ["default"] + ([f"w{i:02d}" for i in range(1, 20)] if spec["fixture"] == "spawnchange" else [])
            (d / "ai-scenario.txt").write_text("spawnchange" if spec["fixture"] == "spawnchange" else "horde")
        base.update(extra_config)
        for name in names:
            world = d / "universe/worlds" / name
            world.mkdir(parents=True)
            config = dict(base)
            config["UUID"] = {"$binary": base64.b64encode(uuid.uuid4().bytes).decode(), "$type": "04"}
            (world / "config.json").write_text(json.dumps(config, indent=1))
        shutil.copy2(self.probe(spec["fixture"]), d / "earlyplugins")
        if overrides is not None:
            shutil.copy2(self.args.refixes_jar, d / "earlyplugins" / "refixes.jar")
            mods = d / "mods/IroriPowered_Refixes"
            mods.mkdir(parents=True)
            (mods / "Refixes.json").write_text(refixes_json(overrides, counters))
        return d, spec

    def run(self, label, scenario, arm, counters=False, extra_props=(), extra_config=None):
        overrides = self.arms[arm] if arm in self.arms else custom_arm(arm, self.table)
        d, spec = self.runtime(label, scenario, overrides, counters, extra_config or {})
        port = 19450 + (os.getpid() % 50)
        heap = self.args.heap
        cmd = [str(self.args.java_home / "bin/java"), f"-Xms{heap}", f"-Xmx{heap}", "-XX:+AlwaysPreTouch",
               f"-XX:ActiveProcessorCount={len(self.cpus)}", "-Djava.awt.headless=true", f"-Djava.io.tmpdir={d / 'tmp'}"]
        (d / "tmp").mkdir()
        if self.args.jfr:
            cmd.append(f"-XX:StartFlightRecording=filename={d / 'rec.jfr'},settings=profile,dumponexit=true")
        if spec["fixture"] == "flight":
            cmd += FLIGHT + [f"-Dtl.viewRadius={spec['radius']}"]
        else:
            cmd += HORDE + spec["props"] if spec["fixture"] == "horde" else spec["props"]
        cmd += list(extra_props)
        cmd += ["-jar", str(self.args.hyinit_jar), "--server-jar", str(self.args.server_jar), "--accept-early-plugins",
                "--disable-sentry", "--assets=" + str(self.args.assets), "--auth-mode=offline", f"--bind=127.0.0.1:{port}",
                "--prefab-cache=" + str(self.out / f"prefab-cache-{self.version}"), "--disable-cpb-build", "--disable-file-watcher"]
        env = {k: v for k, v in os.environ.items() if k not in ("JAVA_TOOL_OPTIONS", "_JAVA_OPTIONS", "JDK_JAVA_OPTIONS", "CLASSPATH")}
        with self.lock.open("a") as lock:
            fcntl.flock(lock, fcntl.LOCK_EX)
            waited, foreign_start = wait_quiet(self.watch, max_wait=self.args.quiet_wait)
            t0 = time.time()
            with (d / "server.log").open("wb") as log:
                p = subprocess.Popen(["timeout", "-s", "TERM", "-k", "15", str(self.args.timeout), "taskset", "-c", self.args.cpus] + cmd,
                                     cwd=d, env=env, stdin=subprocess.DEVNULL, stdout=log, stderr=subprocess.STDOUT, start_new_session=True)
                sampler = Sampler(java_pid(p.pid) or p.pid, self.watch)
                sampler.start()
                code = p.wait()
                sampler.stop.set()
                sampler.join(5)
            seconds = time.time() - t0
        text = (d / "server.log").read_text(errors="replace")
        receipt = d / ("tl-result.json" if spec["fixture"] == "flight" else "ai-result.json")
        result = json.loads(receipt.read_text()) if receipt.exists() else None
        problems = [] if code == 0 else [f"exit={code}"]
        if result is None:
            problems.append("no result file")
        elif result.get("status") != "ok":
            problems.append(f"status={result.get('status')} {result.get('error')}")
        bad = [line for line in text.splitlines() if HEALTH.search(line)]
        if bad:
            problems.append(f"{len(bad)} mixin errors, first: {bad[0][:200]}")
        problems += check_mixins(self.table, overrides, text)
        metrics = {}
        if result is not None and not problems:
            try:
                metrics = METRIC_READERS[spec["fixture"]](result, sampler.rows)
            except (KeyError, TypeError, ZeroDivisionError, ValueError) as failure:
                problems.append(f"metrics: {failure!r}")
        if spec["fixture"] == "horde" and metrics:
            if not 29.0 <= metrics["achievedTps"] <= 30.5:
                problems.append(f"tps={metrics['achievedTps']:.2f}")
        record = {"label": label, "series": self.args.series, "version": self.version, "scenario": scenario, "arm": arm,
                  "overrides": overrides, "counters": counters, "valid": not problems, "problems": problems, "exit": code,
                  "seconds": round(seconds, 1), "lockAndQuietWait": waited, "foreignAtStart": foreign_start,
                  "startedAt": time.strftime("%Y-%m-%dT%H:%M:%S", time.localtime(t0)), "metrics": metrics,
                  "patchCounters": patch_counters(result), "props": list(extra_props), "worldConfig": extra_config or {},
                  "artifacts": {p.name: sha(p) for p in (self.args.server_jar, self.args.hyinit_jar, self.args.refixes_jar, self.args.assets)}}
        if self.args.jfr and (d / "rec.jfr").exists() and result is not None:
            record["profile"] = profile(self, d, spec, result)
        (d / "summary.json").write_text(json.dumps(record, indent=1) + "\n")
        with self.lock.open("a") as lock:
            fcntl.flock(lock, fcntl.LOCK_EX)
            with self.results.open("a") as f:
                f.write(json.dumps(record) + "\n")
        if not self.args.keep_worlds:
            shutil.rmtree(d / "universe", ignore_errors=True)
        print(json.dumps({k: record[k] for k in ("label", "valid", "problems", "seconds")} |
                         {k: metrics.get(k) for k in METRICS[SCENARIOS[scenario]["fixture"]] if k in metrics}), flush=True)
        return record


def custom_arm(arm, table):
    overrides = {}
    for part in arm.split("+"):
        key, _, value = part.partition("=")
        if key not in table:
            raise SystemExit(f"unknown arm or switch {key}")
        overrides[key] = value != "false"
    return overrides


def java_pid(parent):
    for _ in range(200):
        try:
            for k in Path(f"/proc/{parent}/task/{parent}/children").read_text().split():
                for kk in [k] + Path(f"/proc/{k}/task/{k}/children").read_text().split():
                    if Path(f"/proc/{kk}/cmdline").read_bytes().split(b"\0")[0].endswith(b"java"):
                        return int(kk)
        except OSError:
            pass
        time.sleep(0.05)
    return None


def java_release(java_home):
    for line in (java_home / "release").read_text().splitlines():
        if line.startswith("JAVA_VERSION="):
            return line.split("=")[1].strip('"').split(".")[0]
    raise SystemExit(f"no JAVA_VERSION in {java_home / 'release'}")


def server_version(jar):
    with zipfile.ZipFile(jar) as z:
        for line in z.read("META-INF/MANIFEST.MF").decode().splitlines():
            if line.startswith("Implementation-Version:"):
                return line.split(":", 1)[1].strip()
    raise SystemExit(f"no Implementation-Version in {jar}")


def sha(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()[:16]


def patch_counters(result):
    if not result:
        return None
    for case in result.get("cases", []):
        data = case.get("data") or {}
        if isinstance(data.get("refixesPatchCounters"), dict):
            return data["refixesPatchCounters"]
    return None


def quiet_fraction(rows, t0, t1):
    rs = [r for r in rows if t0 <= r["epochMs"] <= t1 + 500]
    return round(sum(1 for r in rs if r["foreignCores"] < 0.5) / len(rs), 3) if rs else None


def horde_metrics(result, rows):
    cases = {c["case"]: c["data"] for c in result["cases"]}
    if "spawnchange" in cases:
        m = cases["spawnchange"]
        slices = m["slices"]
        return {"processCpuSeconds": m["processCpuSeconds"], "worldCpuSeconds": m["worldCpuSeconds"],
                "processAllocBytes": m["processAllocBytes"],
                "quietFraction": round(sum(1 for s in slices if s["foreignCores"] < 0.5) / len(slices), 3)}
    m = cases["horde-measurement"]
    slices = m["slices"]
    return {"achievedTps": m["achievedTps"], "worldCpuMsPerTick": m["worldCpuMsPerTick"], "worldBusyMsPerTick": m["worldBusyMsPerTick"],
            "processCpuSeconds": m["processCpuSeconds"], "lightingCpuSeconds": sum(v for k, v in m["threadCpuSeconds"].items() if "light" in k.lower()),
            "worldAllocBytesPerTick": m["worldAllocBytesPerTick"], "processAllocBytesPerTick": m["processAllocBytesPerTick"],
            "tickP99Ms": m["tickTiming"]["tickMs"].get("p99"), "gcMillis": m["gcMillis"],
            "quietFraction": round(sum(1 for s in slices if s["foreignCores"] < 0.5) / len(slices), 3)}


def flight_metrics(result, rows):
    cases = {c["case"]: c["data"] for c in result["cases"]}
    fl = cases["flight"]
    a, b = fl["start"], fl["flightEnd"]
    sec = (b["tNanos"] - a["tNanos"]) / 1e9
    ticks = max(b["ticks"] - a["ticks"], 1)

    def group(prefix):
        return sum(b["threadCpuMs"].get(k, 0.0) - a["threadCpuMs"].get(k, 0.0) for k in b["threadCpuMs"] if prefix(k)) / 1000 / sec

    final = cases.get("final") or {}
    if final.get("disconnects"):
        raise ValueError(f"disconnects={final['disconnects']}")
    t = fl["times"]
    return {"tps": round(ticks / sec, 2), "worldCpuMsPerTick": (b["worldCpuNanos"] - a["worldCpuNanos"]) / 1e6 / ticks,
            "worldBusyMsPerTick": (b["tickWallNanos"] - a["tickWallNanos"]) / 1e6 / ticks,
            "procCpuCores": (b["procCpuNanos"] - a["procCpuNanos"]) / 1e9 / sec,
            "lightingCores": group(lambda k: "light" in k.lower()),
            "worldgenCores": group(lambda k: k.startswith("WorkPool") or "generator" in k.lower()),
            "worldAllocBytesPerTick": (b["worldAllocBytes"] - a["worldAllocBytes"]) / ticks,
            "gcPauseMs": b["gcMs"] - a["gcMs"], "genColumns": b["generatedColumns"] - a["generatedColumns"],
            "quietFraction": quiet_fraction(rows, t["flightStartEpochMs"], t["flightEndEpochMs"])}


METRIC_READERS = {"horde": horde_metrics, "spawnchange": horde_metrics, "flight": flight_metrics}


def profile(bench, d, spec, result):
    cases = {c["case"]: c["data"] for c in result["cases"]}
    if spec["fixture"] == "flight":
        t0, t1 = cases["flight"]["times"]["flightStartEpochMs"], cases["flight"]["times"]["flightEndEpochMs"]
        world = (cases.get("final") or {}).get("worldThreadName") or "WorldThread - default"
    else:
        m = cases.get("horde-measurement")
        if m is None:
            return None
        t0, t1, world = m["windowStartEpochMs"], m["windowEndEpochMs"], "WorldThread - default"
    out = d / "profile.json"
    subprocess.run([str(bench.args.java_home / "bin/java"), "-Xmx2g", str(HERE / "Profile.java"), str(d / "rec.jfr"), str(out),
                    str(t0), str(t1), world], check=True, stdout=subprocess.DEVNULL)
    (d / "rec.jfr").unlink()
    return json.loads(out.read_text())


def order(arm_list, blocks):
    p2 = arm_list[len(arm_list) // 2:] + arm_list[:len(arm_list) // 2]
    seq = []
    for i in range(blocks):
        p = arm_list if i % 2 == 0 else p2
        seq += p + p[::-1]
    return seq


def load(path):
    if not path.exists():
        return []
    return [json.loads(line) for line in path.read_text().splitlines() if line.strip()]


def eligible(r, metric):
    if not r["valid"] or metric not in r["metrics"] or r["metrics"][metric] is None:
        return False
    return metric not in CPU_METRICS or (r["metrics"].get("quietFraction") or 0) >= 0.9


def welch(xa, xb):
    ma, mb = statistics.mean(xa), statistics.mean(xb)
    va, vb = statistics.variance(xa) / len(xa), statistics.variance(xb) / len(xb)
    se = math.sqrt(va + vb)
    df = se ** 4 / ((va ** 2) / (len(xa) - 1) + (vb ** 2) / (len(xb) - 1)) if se else 1
    t = T975[min(T975, key=lambda k: abs(k - df))] if df < 30 else 1.96
    d = mb - ma
    return d, d - t * se, d + t * se


def report(args):
    rows = [r for r in load(args.output_dir / "results.jsonl") if not r["counters"] and (not args.series or r["series"] in args.series)]
    groups = {}
    for r in rows:
        groups.setdefault((r["version"], r["scenario"]), {}).setdefault(r["arm"], []).append(r)
    out = []
    for (version, scenario), by_arm in sorted(groups.items()):
        fixture = SCENARIOS[scenario]["fixture"]
        out.append(f"\n## Hytale {version}, {scenario}\n")
        out.append("| Arm | Metric | n | Mean | CV | Change vs " + args.baseline + " [95% CI] |")
        out.append("|---|---|---|---|---|---|")
        base = by_arm.get(args.baseline, [])
        for arm in sorted(by_arm, key=lambda a: (a != args.baseline, a)):
            for metric in METRICS[fixture]:
                xs = [r["metrics"][metric] for r in by_arm[arm] if eligible(r, metric)]
                if not xs:
                    continue
                mean = statistics.mean(xs)
                cv = statistics.stdev(xs) / mean * 100 if len(xs) > 1 and mean else 0.0
                cell = ""
                bs = [r["metrics"][metric] for r in base if eligible(r, metric)]
                if arm != args.baseline and len(xs) > 1 and len(bs) > 1 and statistics.mean(bs):
                    d, lo, hi = welch(bs, xs)
                    m = statistics.mean(bs)
                    mark = " *" if lo > 0 or hi < 0 else ""
                    cell = f"{d / m * 100:+.1f}% [{lo / m * 100:+.1f}, {hi / m * 100:+.1f}]{mark}"
                out.append(f"| {arm} | {metric} | {len(xs)}/{len(by_arm[arm])} | {mean:.4g} | {cv:.1f}% | {cell} |")
    text = "\n".join(out).lstrip() + "\n"
    print(text)
    return text


def profiles(args):
    rows = [r for r in load(args.output_dir / "results.jsonl") if r.get("profile") and (not args.series or r["series"] in args.series)]
    groups = {}
    for r in rows:
        groups.setdefault((r["version"], r["scenario"], r["arm"]), []).append(r["profile"])
    for (version, scenario, arm), ps in sorted(groups.items()):
        total = sum(p["worldSamples"] for p in ps)
        refixes = {}
        for p in ps:
            for k, v in p["refixesFrames"].items():
                refixes[k] = refixes.get(k, 0) + v
        share = sum(p["refixesSamples"] for p in ps) / total * 100 if total else 0
        print(f"Hytale {version} {scenario} {arm}: {total} world thread samples, {share:.2f}% with a Refixes frame")
        for k, v in sorted(refixes.items(), key=lambda x: -x[1])[:args.top]:
            print(f"  {v / total * 100:6.2f}%  {k}")


def main():
    p = argparse.ArgumentParser(description="Refixes benchmark: NPC horde, spawn file change and flight scenarios on a real server.")
    sub = p.add_subparsers(dest="command", required=True)
    run = sub.add_parser("run", help="run arms of one scenario in ABBA order")
    run.add_argument("--java-home", type=Path, required=True)
    run.add_argument("--server-jar", type=Path, required=True)
    run.add_argument("--assets", type=Path, required=True)
    run.add_argument("--hyinit-jar", type=Path, required=True)
    run.add_argument("--refixes-jar", type=Path, required=True)
    run.add_argument("--mixin-jar", type=Path, required=True)
    run.add_argument("--output-dir", type=Path, required=True)
    run.add_argument("--scenario", choices=sorted(SCENARIOS), required=True)
    run.add_argument("--arms", nargs="+", default=["none", "defaults"])
    run.add_argument("--blocks", type=int, default=2, help="ABBA blocks, each arm runs 2 times per block")
    run.add_argument("--series", default="bench")
    run.add_argument("--cpus", default="24-31")
    run.add_argument("--heap", default="4g")
    run.add_argument("--timeout", type=int, default=600)
    run.add_argument("--quiet-wait", type=int, default=600, help="seconds to wait for quiet cores before a run")
    run.add_argument("--jfr", action="store_true", help="record JFR and keep a world thread profile per run")
    run.add_argument("--counters", action="store_true", help="one untimed run per arm with Mixins.Diagnostics.PatchCounters on")
    run.add_argument("--keep-worlds", action="store_true")
    run.add_argument("--prop", action="append", default=[], help="extra JVM property for the probe, such as -Dai.hordeCount=100")
    run.add_argument("--world-config", default="{}", help="JSON merged into each world config")
    report_parser = sub.add_parser("report")
    profiles_parser = sub.add_parser("profiles")
    for r in (report_parser, profiles_parser):
        r.add_argument("--output-dir", type=Path, required=True)
        r.add_argument("--series", nargs="*")
    report_parser.add_argument("--baseline", default="defaults")
    profiles_parser.add_argument("--top", type=int, default=3)
    sub.add_parser("arms", help="list arm names")
    args = p.parse_args()
    if args.command == "arms":
        print("\n".join(arms()[1]))
        return
    if args.command == "report":
        report(args)
        return
    if args.command == "profiles":
        profiles(args)
        return
    bench = Bench(args)
    extra = json.loads(args.world_config)
    stamp = time.strftime("%m%d%H%M")
    if args.counters:
        for arm in args.arms:
            bench.run(f"{args.series}-{bench.version}-{args.scenario}-count-{arm}-{stamp}", args.scenario, arm, True, args.prop, extra)
        return
    for i, arm in enumerate(order(args.arms, args.blocks), 1):
        label = f"{args.series}-{bench.version}-{args.scenario}-{i}-{arm}-{stamp}"
        for attempt in range(3):
            r = bench.run(label + (f"-r{attempt}" if attempt else ""), args.scenario, arm, False, args.prop, extra)
            if r["valid"] and (r["metrics"].get("quietFraction") or 0) >= 0.9:
                break


if __name__ == "__main__":
    main()
