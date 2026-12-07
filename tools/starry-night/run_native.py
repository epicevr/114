#!/usr/bin/env python3
"""Prepare by default; --run explicitly uses the existing, locked test instance.

No new instance or world copy is created. The native probe is a separate test-only mod.
"""
from __future__ import annotations
import argparse
from contextlib import contextmanager
from datetime import datetime
import hashlib
import importlib.util
import json
import msvcrt
import os
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile
import time
import tomllib
import zipfile

ROOT = Path(__file__).resolve().parents[2]
INSTANCE = ROOT.parents[2]
RUNTIME = INSTANCE / "validation-orderguard-0.3.22-client"
WORLD = RUNTIME / "saves/永生·零"
OUT = Path(os.environ.get('STARRY_ART_OUTPUT', str(ROOT / 'out/starry-overhaul'))) / 'native'
FRAMEWORK = Path("D:/mc/.minecraft/versions/1.3/.minecraft/versions/1.3/mods/immortal-dlc-framework.jar")
FRAMEWORK_COPY = ROOT.parent / "序衡-雷狱星枢救赎兼容工程/build/release-review-045/framework-fixture/immortal-dlc-framework.jar"
MANAGED = ("mods", "config", "defaultconfigs", "options.txt")

def sha(path): return hashlib.sha256(Path(path).read_bytes()).hexdigest()
def write(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
def tree(path):
    if not path.exists(): return None
    if path.is_symlink() or path.is_junction(): raise RuntimeError("Linked managed target refused: " + str(path))
    if path.is_file(): return {"type": "file", "sha256": sha(path)}
    values = {}
    for child in sorted(path.rglob("*")):
        if child.is_symlink() or child.is_junction(): raise RuntimeError("Linked content refused: " + str(child))
        values[child.relative_to(path).as_posix()] = sha(child) if child.is_file() else None
    return {"type": "directory", "entries": values}
def safe_target(path):
    absolute = path.resolve()
    if absolute.parent != RUNTIME.resolve() or absolute.name not in MANAGED:
        raise RuntimeError("Unsafe runtime mutation target: " + str(absolute))
    tree(path)
    return absolute
def safe_out(path):
    absolute = path.resolve()
    if not absolute.is_relative_to(OUT.resolve()): raise RuntimeError("Unsafe output target: " + str(path))
    return absolute
@contextmanager
def byte_lock(path, deadline):
    if not path.is_file(): raise RuntimeError("Existing test lock missing: " + str(path))
    with path.open("r+b") as handle:
        waiting = False
        while True:
            try:
                handle.seek(0); msvcrt.locking(handle.fileno(), msvcrt.LK_NBLCK, 1); break
            except OSError:
                if not waiting: print("Existing test occupied; waiting for " + str(path), flush=True); waiting = True
                if time.monotonic() > deadline: raise RuntimeError("Test lock wait deadline reached; no new snapshot created")
                time.sleep(.5)
        try: yield
        finally:
            handle.seek(0); msvcrt.locking(handle.fileno(), msvcrt.LK_UNLCK, 1)

def prepare(shutdown_only=False):
    if not RUNTIME.is_dir() or not (WORLD / "level.dat").is_file():
        raise RuntimeError("Existing validation instance and world required; refusing to create either")
    OUT.mkdir(parents=True, exist_ok=True)
    full = ROOT / "dist/vangogh-0.1.0.jar"
    expected = full.with_suffix(".jar.sha256").read_text("ascii").split()[0]
    if sha(full) != expected: raise RuntimeError("Full artifact differs from its SHA sidecar")
    builds = sorted((ROOT / "out/local-builds").glob("*-full/metadata.json"), reverse=True)
    metadata = next(json.loads(p.read_text("utf-8")) for p in builds
                    if json.loads(p.read_text("utf-8")).get("artifact", {}).get("sha256") == expected)
    # Ensure this is the compiled production code being tested, without rebuilding it.
    changed_sources = [item["path"] for item in metadata["sources"] if sha(item["path"]) != item["sha256"]]
    # These two entries are injected by build_local.py, rather than source files.
    generated_resources = {"META-INF/MANIFEST.MF", "META-INF/starry-vfx-build.json"}
    resource_inputs = {name: digest for name, digest in metadata.get("resourceHashes", {}).items()
                       if name not in generated_resources}
    current_resources = {p.relative_to(ROOT/"src/main/resources").as_posix(): sha(p)
                         for p in (ROOT/"src/main/resources").rglob("*") if p.is_file()}
    changed_resources = sorted(name for name in resource_inputs.keys() | current_resources.keys()
                               if resource_inputs.get(name) != current_resources.get(name))
    cp = [str(full)] + [item["path"] for item in metadata["classpath"]]
    sources = sorted((ROOT / "tools/native-src").rglob("*.java"))
    compilation = OUT / ("probe-build-" + datetime.now().strftime("%Y%m%d-%H%M%S-%f"))
    classes = compilation / "classes"; classes.mkdir(parents=True)
    q = lambda value: '"' + str(value).replace("\\", "/") + '"'
    args = ["--release", "17", "-encoding", "UTF-8", "-proc:none", "-cp", q(";".join(cp)), "-d", q(classes)]
    args += [q(p) for p in sources]
    with tempfile.TemporaryDirectory(prefix="starry-native-javac-", dir="D:/tmp") as temp:
        argfile = Path(temp) / "args.txt"; argfile.write_text("\n".join(args), encoding="utf-8")
        result = subprocess.run(["D:/java17/bin/javac.exe", "-J-Dfile.encoding=UTF-8", "@" + str(argfile)], stdout=subprocess.PIPE, stderr=subprocess.STDOUT)
    (compilation / "javac.log").write_bytes(result.stdout)
    print(result.stdout.decode("utf-8", "replace"), end="", flush=True)
    if result.returncode: raise RuntimeError("Native probe compile failed: " + str(compilation / "javac.log"))
    probe = compilation / "starry-native-probe.jar"
    toml = '''modLoader="javafml"
loaderVersion="[47,)"
license="Apache-2.0"
[[mods]]
modId="starry_native_probe"
version="0.1.0"
displayName="Starry Native Verification Probe"
[[dependencies.starry_native_probe]]
modId="vangogh"
mandatory=true
versionRange="[0,)"
ordering="AFTER"
side="BOTH"
'''
    with zipfile.ZipFile(probe, "w", zipfile.ZIP_DEFLATED) as archive:
        archive.writestr("META-INF/mods.toml", toml)
        for path in classes.rglob("*.class"): archive.write(path, path.relative_to(classes).as_posix())
    # The actual immortal core requires Oculus 1.8.0. Keep its loader installed,
    # but explicitly disable shader packs in the staged copy of its configuration.
    selected = []
    for path in sorted((RUNTIME / "mods").glob("*.jar")):
        with zipfile.ZipFile(path) as archive:
            text = archive.read("META-INF/mods.toml").decode("utf-8", "replace") if "META-INF/mods.toml" in archive.namelist() else ""
        own_ids = {item.get("modId") for item in tomllib.loads(text).get("mods", [])}
        if own_ids.intersection(("immortal", "orderguard", "vangogh", "starry_native_probe", "immortal_dlc")):
            continue
        selected.append(path)
    framework = FRAMEWORK if FRAMEWORK.is_file() else FRAMEWORK_COPY
    if not framework.is_file() or sha(framework) != metadata["framework"]["sha256"]:
        raise RuntimeError("Real framework input missing or differs from the fixed full build")
    selected += [INSTANCE / "mods/immortal-公测V1.3-hotfix1.jar", INSTANCE / "mods/immortal-DLC管理.0.4.6.jar", framework, full, probe]
    for path in selected:
        if not path.is_file(): raise FileNotFoundError(path)
    spec = importlib.util.spec_from_file_location("starry_readonly_installed_launcher", INSTANCE / "工作区/tools/run_instance.py")
    helper = importlib.util.module_from_spec(spec); spec.loader.exec_module(helper)
    command = helper.build_command(False)
    index = command.index("--gameDir"); command[index+1] = str(RUNTIME)
    if "--username" in command: command[command.index("--username")+1] = "Developer"
    for flag in ("--width", "--height"):
        while flag in command:
            offset = command.index(flag); del command[offset:offset+2]
    while "--fullscreen" in command: command.remove("--fullscreen")
    command += ["--width", "1280", "--height", "720", "--quickPlaySingleplayer", WORLD.name]
    command[1:1] = ["-Dfile.encoding=UTF-8", "-Dstarry.native.enabled=true", "-Dstarry.native.out=" + str(OUT),
                     "-Dstarry.native.shutdownOnly=" + str(shutdown_only).lower(), "-Dmixin.debug.export=true"]
    core = INSTANCE / "mods/immortal-公测V1.3-hotfix1.jar"
    with zipfile.ZipFile(core) as archive:
        core_toml = tomllib.loads(archive.read("META-INF/mods.toml").decode("utf-8"))
    oculus_dependencies = [item for dependencies in core_toml.get("dependencies", {}).values()
                           for item in dependencies if item.get("modId") == "oculus"]
    plan = {"preparedOnly": True, "runtime": str(RUNTIME), "world": str(WORLD), "newSnapshots": 0,
            "scope": "shutdown-lifecycle" if shutdown_only else "blue-yellow-standard-low-and-combat",
            "fullJar": {"path": str(full), "sha256": expected}, "probe": {"path": str(probe), "sha256": sha(probe)},
            "mods": [{"path": str(p), "sha256": sha(p)} for p in selected], "command": command,
            "cwd": str(RUNTIME), "noExternalShaders": True, "changedProductionSources": changed_sources,
            "changedProductionResources": changed_resources, "coreOculusDependency": oculus_dependencies,
            "stagedOculus": {"enableShaders": False, "shaderPack": ""}}
    write(OUT / "prepare-plan.json", plan)
    print("PREPARED: " + str(OUT / "prepare-plan.json"), flush=True)
    return plan, selected

def run(plan, selected, deadline_seconds):
    if plan["changedProductionSources"] or plan["changedProductionResources"]:
        raise RuntimeError("Production inputs changed after fixed build; freeze and rebuild before --run: "
                           + repr(plan["changedProductionSources"] + plan["changedProductionResources"]))
    backup = OUT / "runtime-original-state"
    if backup.exists(): raise RuntimeError("Previous runtime backup exists; recover it before another run: " + str(backup))
    until = time.monotonic() + deadline_seconds
    with byte_lock(RUNTIME / "codex-test.lock", until):
        with byte_lock(WORLD / "session.lock", until): pass
        before = {name: tree(RUNTIME/name) for name in MANAGED}
        write(OUT / "runtime-before.json", before)
        backup.mkdir(); moved = []; staged = []; process = None
        outcome = {"started": False, "newSnapshots": 0, "restored": False, "scope": plan["scope"],
                   "coreOculusDependency": plan["coreOculusDependency"], "stagedOculus": plan["stagedOculus"]}
        try:
            for name in MANAGED:
                target = safe_target(RUNTIME/name)
                if target.exists():
                    destination = safe_out(backup/name)
                    shutil.move(str(target), str(destination)); moved.append(name)
                staged.append(name)
                if name == "mods":
                    target.mkdir()
                    for source in selected: shutil.copy2(source if source.parent != RUNTIME/"mods" else backup/"mods"/source.name, target/source.name)
                elif (backup/name).is_dir(): shutil.copytree(backup/name, target)
                elif (backup/name).is_file(): shutil.copy2(backup/name,target)
            options = RUNTIME / "options.txt"
            lines = options.read_text("utf-8").splitlines() if options.exists() else []
            values = dict(line.split(":",1) for line in lines if ":" in line)
            values.update(fullscreen="false", overrideWidth="1280", overrideHeight="720", pauseOnLostFocus="false", enableVsync="false", maxFps="60", fov="0.5")
            options.write_text("\n".join(k+":"+v for k,v in values.items())+"\n", encoding="utf-8")
            shader_options = RUNTIME / "config/oculus.properties"
            shader_options.parent.mkdir(parents=True, exist_ok=True)
            shader_lines = shader_options.read_text("utf-8").splitlines() if shader_options.exists() else []
            shader_lines = [line for line in shader_lines if not line.startswith(("enableShaders=", "shaderPack="))]
            shader_options.write_text("\n".join(shader_lines + ["enableShaders=false", "shaderPack="]) + "\n", encoding="utf-8")
            for name in ("probe-result.json", "probe-events.log", "stop-request.txt", "frames.csv", "shutdown-thread-dump.txt"):
                path = safe_out(OUT/name)
                if path.exists(): path.unlink()
            captures = safe_out(OUT/"captures")
            if captures.exists():
                previous = safe_out(OUT/("captures-previous-"+datetime.now().strftime("%Y%m%d-%H%M%S-%f")))
                shutil.move(str(captures),str(previous))
            # Selection was validated before staging; hash-check the exact staged files.
            for item in plan["mods"]:
                if sha(RUNTIME/"mods"/Path(item["path"]).name) != item["sha256"]: raise RuntimeError("Staging hash mismatch")
            with (OUT / "launch.log").open("wb") as log:
                until = time.monotonic() + deadline_seconds
                process = subprocess.Popen(plan["command"], cwd=RUNTIME, stdout=log, stderr=subprocess.STDOUT,
                                           creationflags=subprocess.CREATE_NO_WINDOW)
                outcome.update(started=True,pid=process.pid)
                write(OUT/"launch-process.json", outcome | {"runtime":str(RUNTIME),"command":plan["command"]})
                print("Owned Java PID " + str(process.pid) + "; waiting for probe and normal save/exit", flush=True)
                probe_finished_at = None
                dump_attempted = False
                while process.poll() is None and time.monotonic()<until:
                    if probe_finished_at is None and (OUT/"probe-result.json").exists():
                        try:
                            current = json.loads((OUT/"probe-result.json").read_text("utf-8"))
                            if "passed" in current: probe_finished_at = time.monotonic()
                        except (OSError, json.JSONDecodeError): pass
                    if probe_finished_at is not None and time.monotonic()-probe_finished_at > 15 and not dump_attempted:
                        dump_attempted = True
                        # Diagnose an owned JVM that remains alive after the probe,
                        # before a deadline stop can obscure its blocked threads.
                        try:
                            dump = subprocess.run(["D:/java17/bin/jcmd.exe", str(process.pid), "Thread.print", "-l"],
                                                  stdout=subprocess.PIPE, stderr=subprocess.STDOUT, timeout=10,
                                                  creationflags=subprocess.CREATE_NO_WINDOW)
                            (OUT/"shutdown-thread-dump.txt").write_bytes(dump.stdout)
                            outcome["shutdownThreadDumpExitCode"] = dump.returncode
                        except (OSError, subprocess.TimeoutExpired) as error:
                            outcome["shutdownThreadDumpError"] = repr(error)
                    time.sleep(.5)
                if process.poll() is None:
                    outcome["deadlineReached"] = True
                    (OUT/"stop-request.txt").write_text("deadline graceful stop\n", encoding="ascii")
                    try: process.wait(timeout=25)
                    except subprocess.TimeoutExpired:
                        process.terminate(); outcome["forcedOwnedProcessExit"] = True
                        try: process.wait(timeout=15)
                        except subprocess.TimeoutExpired: process.kill(); process.wait(timeout=10)
                outcome["exitCode"] = process.returncode
            runtime_log=RUNTIME/"logs/latest.log"
            if runtime_log.is_file(): shutil.copy2(runtime_log,OUT/"minecraft-latest.log")
            result_path=OUT/"probe-result.json"
            probe=json.loads(result_path.read_text("utf-8")) if result_path.exists() else {}
            outcome["probe"] = probe
            outcome["passed"] = (bool(probe.get("passed")) and bool(probe.get("disconnectReturned"))
                                 and bool(probe.get("integratedServerStopped")) and bool(probe.get("shutdownRequested"))
                                 and process.returncode==0 and not outcome.get("forcedOwnedProcessExit"))
        except BaseException as error:
            outcome["error"] = repr(error)
            if process is not None and process.poll() is None:
                (OUT/"stop-request.txt").write_text("runner exception graceful stop\n", encoding="ascii")
                try: process.wait(timeout=25)
                except subprocess.TimeoutExpired:
                    process.terminate(); outcome["forcedOwnedProcessExit"] = True
                    try: process.wait(timeout=15)
                    except subprocess.TimeoutExpired: process.kill(); process.wait(timeout=10)
                outcome["exitCode"] = process.returncode
            raise
        finally:
            if process is not None and process.poll() is None:
                raise RuntimeError("Owned JVM still running; runtime backup preserved for recovery")
            # Absolute target and link validation precede every recursive removal or move.
            for name in reversed(staged):
                target=safe_target(RUNTIME/name)
                if target.exists():
                    if target.is_dir(): shutil.rmtree(target)
                    else: target.unlink()
                original=safe_out(backup/name)
                if name in moved and original.exists(): shutil.move(str(original),str(target))
            after={name:tree(RUNTIME/name) for name in MANAGED}
            outcome["restored"]=after==before
            write(OUT/"runtime-after.json",after)
            write(OUT/"run-result.json",outcome)
            if outcome["restored"] and not any(backup.iterdir()): backup.rmdir()
            if not outcome["restored"]: raise RuntimeError("Runtime restoration hash mismatch; inspect backup and run-result")
        print(json.dumps(outcome,ensure_ascii=False,indent=2),flush=True)
        return 0 if outcome.get("passed") else 1

def main():
    sys.stdout.reconfigure(encoding="utf-8",errors="replace")
    sys.stderr.reconfigure(encoding="utf-8",errors="replace")
    parser=argparse.ArgumentParser(description=__doc__)
    choice=parser.add_mutually_exclusive_group()
    choice.add_argument("--prepare-only",action="store_true",help="Default: compile probe, validate inputs, write plan; do not launch or stage")
    choice.add_argument("--run",action="store_true",help="Explicitly stage and launch only the existing locked test instance, restore on exit")
    parser.add_argument("--shutdown-only",action="store_true",help="Short begin/abort/cleanup/save/exit lifecycle check; does not repeat standard/low coverage")
    parser.add_argument("--deadline",type=int,default=240)
    args=parser.parse_args()
    if args.deadline<90 or args.deadline>600: parser.error("deadline must be 90..600 seconds")
    plan,selected=prepare(args.shutdown_only)
    return run(plan,selected,args.deadline) if args.run else 0
if __name__=="__main__":
    try: raise SystemExit(main())
    except Exception as error:
        print("FAILED: "+str(error),file=sys.stderr,flush=True); raise
