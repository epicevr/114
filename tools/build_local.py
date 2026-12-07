#!/usr/bin/env python3
"""Build real SRG Forge 1.20.1 sources with the locally installed Java 17.

Never downloads dependencies, generates framework substitutes, installs mods or launches MC.
"""
from __future__ import annotations

import argparse
from datetime import datetime, timezone
import hashlib
import json
import os
from pathlib import Path
import re
import subprocess
import sys
import tempfile
import zipfile

ROOT = Path(__file__).resolve().parents[1]
INSTANCE = ROOT.parents[2]
DEFAULT_FRAMEWORK = Path("D:/mc/.minecraft/versions/1.3/.minecraft/versions/1.3/mods/immortal-dlc-framework.jar")
FRAMEWORK_COPY = ROOT.parent / "序衡-雷狱星枢救赎兼容工程/build/release-review-045/framework-fixture/immortal-dlc-framework.jar"
VERSION = "0.1.0"


def sha(path: Path) -> str:
    return hashlib.sha256(path.read_bytes()).hexdigest()


def describe(path: Path) -> dict:
    return {"path": str(path.resolve()), "bytes": path.stat().st_size, "sha256": sha(path)}


def quote(value: str | Path) -> str:
    # javac @argfile syntax; slash-normalized Windows paths avoid backslash escapes.
    return '"' + str(value).replace("\\", "/").replace('"', '\\"') + '"'


def main() -> int:
    if hasattr(sys.stdout, "reconfigure"):
        sys.stdout.reconfigure(encoding="utf-8", errors="replace")
        sys.stderr.reconfigure(encoding="utf-8", errors="replace")
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--mode", choices=("lab", "full"), default="lab")
    parser.add_argument("--compile-only", action="store_true", help="Compile and record metadata without writing a distributable JAR")
    parser.add_argument("--java-home", type=Path, default=Path("D:/java17"))
    parser.add_argument("--libraries", type=Path, default=Path("D:/mc/.minecraft/libraries"))
    parser.add_argument("--version-json", type=Path, default=INSTANCE / (INSTANCE.name + ".json"))
    parser.add_argument("--core", type=Path, default=INSTANCE / "mods/immortal-公测V1.3-hotfix1.jar")
    parser.add_argument("--framework", type=Path, help="Real immortal_dlc >= 2.7.0 JAR; full mode only")
    args = parser.parse_args()

    build = ROOT / "out" / "local-builds" / (datetime.now().strftime("%Y%m%d-%H%M%S-%f") + "-" + args.mode)
    build.mkdir(parents=True)
    log = (build / "build.log").open("w", encoding="utf-8", newline="\n")
    meta = {"mode": args.mode, "compileOnly": args.compile_only,
            "createdUtc": datetime.now(timezone.utc).isoformat(), "status": "started",
            "buildDirectory": str(build), "gradleUsed": False, "runtimeNamespace": "SRG",
            "gameLaunched": False, "deployed": False}

    def say(message: str) -> None:
        print(message, flush=True)
        log.write(message + "\n")
        log.flush()

    def require(path: Path) -> Path:
        if not path.is_file():
            raise RuntimeError("Required local input missing: " + str(path))
        return path.resolve()

    try:
        javac = require(args.java_home / "bin/javac.exe")
        version = subprocess.run([str(javac), "-version"], stdout=subprocess.PIPE,
                                 stderr=subprocess.STDOUT, check=True).stdout.decode("utf-8", "replace").strip()
        say(version)
        if not re.search(r"javac 17(?:\.|$)", version):
            raise RuntimeError("Java 17 is required, got " + version)
        meta["javac"] = {"path": str(javac), "version": version}
        source_root = ROOT / "src/main/java"
        if args.mode == "lab":
            package = source_root / "com/immortaladdon/vangogh"
            sources = sorted((package / "vfx").glob("*.java")) + [package / "mixin/StarrySoundEngineMixin.java"]
            sources += sorted((package / "client/vfx").glob("*.java"))
            sources += sorted((ROOT / "tools/lab-src").rglob("*.java"))
        else:
            sources = sorted(source_root.rglob("*.java"))
        for path in sources:
            require(path)
        if not sources:
            raise RuntimeError("No Java sources selected")
        meta["sources"] = [describe(p) for p in sources]
        meta["buildTool"] = describe(Path(__file__))

        client = require(args.libraries / "net/minecraft/client/1.20.1-20230612.114412/client-1.20.1-20230612.114412-srg.jar")
        forge = require(args.libraries / "net/minecraftforge/forge/1.20.1-47.4.23/forge-1.20.1-47.4.23-universal.jar")
        cp = [client, forge]
        for component in ("fmlcore", "fmlloader", "javafmllanguage", "lowcodelanguage", "mclanguage"):
            cp.append(require(args.libraries / ("net/minecraftforge/" + component + "/1.20.1-47.4.23/" + component + "-1.20.1-47.4.23.jar")))
        cp.append(require(args.libraries / "com/google/code/findbugs/jsr305/3.0.2/jsr305-3.0.2.jar"))
        profile = json.loads(require(args.version_json).read_text(encoding="utf-8-sig"))
        # Resolve this exact installed profile, never every version in the library tree.
        for library in profile["libraries"]:
            if "rules" in library:
                allowed = False
                for rule in library["rules"]:
                    target_os = rule.get("os", {}).get("name")
                    if target_os is None or target_os == "windows":
                        allowed = rule["action"] == "allow"
                if not allowed:
                    continue
            artifact = library.get("downloads", {}).get("artifact", {}).get("path")
            if not artifact or ":natives-" in library["name"]:
                continue
            path = require(args.libraries / artifact)
            if path not in cp and path.name != "forge-1.20.1-47.4.23-client.jar":
                cp.append(path)
        if args.mode == "full":
            core = require(args.core)
            framework = require(args.framework or (DEFAULT_FRAMEWORK if DEFAULT_FRAMEWORK.is_file() else FRAMEWORK_COPY))
            if args.framework is None and framework == FRAMEWORK_COPY.resolve() and sha(framework) != "ce043716b6d0af86272ed89c4b191297a700ac6ccfcb80e509f2998c834a1ff6":
                raise RuntimeError("Fallback framework differs from the verified real 2.7.2 input; provide --framework explicitly")
            imports = set()
            for source in sources:
                imports.update(re.findall(r"^import (com\.immortaldlc\.[\w.]+);", source.read_text(encoding="utf-8"), re.M))
            with zipfile.ZipFile(framework) as archive:
                names = set(archive.namelist())
                missing = sorted(name for name in imports if name.replace(".", "/") + ".class" not in names)
                if missing:
                    raise RuntimeError("Framework lacks real API classes: " + ", ".join(missing))
                toml = archive.read("META-INF/mods.toml").decode("utf-8", "replace")
                match = re.search(r'(?m)^version\s*=\s*"(\d+\.\d+\.\d+)"', toml)
                if 'modId="immortal_dlc"' not in toml or not match:
                    raise RuntimeError("Framework identity/version cannot be verified")
                if tuple(map(int, match[1].split("."))) < (2, 7, 0):
                    raise RuntimeError("immortal_dlc >= 2.7.0 required, got " + match[1])
            meta["framework"] = describe(framework) | {"version": match[1], "requiredApiClasses": sorted(imports)}
            meta["core"] = describe(core)
            cp[0:0] = [core, framework]
            say("Real framework: " + str(framework) + " (" + match[1] + ")")
        meta["classpath"] = [describe(p) for p in cp]
        classes = build / "classes"
        classes.mkdir()
        arguments = ["-encoding", "UTF-8", "--release", "17", "-proc:none", "-implicit:none",
                     "-cp", quote(";".join(str(p) for p in cp)), "-d", quote(classes)]
        arguments += [quote(p.relative_to(ROOT)) for p in sources]
        # The argument-file path itself is ASCII. -J changes javac's default decoder before
        # it parses UTF-8 @file contents, including the Chinese source/output/core paths.
        argtext = "\n".join(arguments) + "\n"
        (build / "javac.args").write_text(argtext, encoding="utf-8", newline="\n")
        with tempfile.TemporaryDirectory(prefix="vangogh-javac-", dir="D:/tmp") as temporary:
            argfile = Path(temporary) / "javac.args"
            argfile.write_text(argtext, encoding="utf-8", newline="\n")
            command = [str(javac), "-J-Dfile.encoding=UTF-8", "@" + str(argfile)]
            meta["javacCommand"] = command
            say("Compiling " + str(len(sources)) + " real source files in " + args.mode + " mode")
            proc = subprocess.run(command, cwd=ROOT, stdout=subprocess.PIPE, stderr=subprocess.STDOUT)
            output = proc.stdout.decode("utf-8", "replace")
            (build / "javac.log").write_text(output, encoding="utf-8", newline="\n")
            if output:
                say(output.rstrip())
            meta["javacExitCode"] = proc.returncode
            if proc.returncode:
                raise RuntimeError("javac failed; no JAR produced by this attempt")
        compiled = sorted(classes.rglob("*.class"))
        for recorded in meta["sources"]:
            if sha(Path(recorded["path"])) != recorded["sha256"]:
                raise RuntimeError("Source changed during compilation; rebuild after edits finish: " + recorded["path"])
        for path in compiled:
            data = path.read_bytes()
            if data[:4] != b"\xca\xfe\xba\xbe" or int.from_bytes(data[6:8], "big") != 61:
                raise RuntimeError("Non-Java17 class: " + str(path))
        meta["compiledClasses"] = [describe(p) for p in compiled]
        if not args.compile_only:
            entries = {p.relative_to(classes).as_posix(): p.read_bytes() for p in compiled}
            resources = ROOT / "src/main/resources"
            for path in sorted(resources.rglob("*")):
                if not path.is_file():
                    continue
                name = path.relative_to(resources).as_posix()
                if (name == "assets/vangogh/textures/vfx/brush_atlas.png"
                        or name.startswith("assets/vangogh/textures/vfx/oils/")):
                    continue  # Historical source sheets are not runtime assets.
                if args.mode == "full" or name.startswith("assets/vangogh/") or name == "pack.mcmeta":
                    entries[name] = path.read_bytes()
            mixins = "vangogh.mixins.json"
            if args.mode == "lab":
                for path in sorted((ROOT / "tools/lab-resources").rglob("*")):
                    if path.is_file():
                        entries[path.relative_to(ROOT / "tools/lab-resources").as_posix()] = path.read_bytes()
                mixins = "vgstarrylab.mixins.json"
                forbidden = [n for n in entries if n.endswith(".class") and
                             not ("/vfx/" in n or n.endswith("/StarrySoundEngineMixin.class") or "/lab/" in n)]
                if forbidden:
                    raise RuntimeError("Unexpected non-VFX lab classes: " + repr(forbidden))
            required_resources = ["assets/vangogh/textures/vfx/knife_mask.png", "assets/vangogh/textures/vfx/oil_atlas.png", "assets/vangogh/textures/vfx/oil_atlas.png.mcmeta",
                                  "assets/vangogh/textures/vfx/easter/naiwa_night.png", "assets/vangogh/textures/vfx/easter/naiwa_day.png", "assets/vangogh/sounds.json",
                                  "META-INF/mods.toml", mixins]
            required_resources += ["assets/vangogh/shaders/core/starry_canvas.fsh"]
            required_resources += ["assets/vangogh/shaders/core/starry_pigment." + suffix for suffix in ("json", "vsh", "fsh")]
            required_resources += ["assets/vangogh/shaders/core/starry_post_" + name for name in (
                "emission.json", "emission.vsh", "emission.fsh", "fullscreen.vsh", "light.fsh", "blur.fsh", "composite.fsh")]
            cues = ("brush", "inhale", "crack", "village", "galaxy", "settle", "idle", "exit")
            required_resources += ["assets/vangogh/sounds/starry/" + cue + ".ogg" for cue in cues]
            missing = [name for name in required_resources if name not in entries]
            if missing:
                raise RuntimeError("Required VFX resources missing; no new JAR produced: " + ", ".join(missing))
            oil = entries["assets/vangogh/textures/vfx/oil_atlas.png"]
            if oil[:8] != b"\x89PNG\r\n\x1a\n" or (int.from_bytes(oil[16:20], "big"), int.from_bytes(oil[20:24], "big")) != (2048, 2048):
                raise RuntimeError("oil_atlas.png must be a real 2048 x 2048 PNG")
            config = json.loads(entries[mixins].decode("utf-8-sig"))
            if "StarrySoundEngineMixin" not in config.get("client", []):
                raise RuntimeError("StarrySoundEngineMixin must be in the client array of " + mixins)
            for cue in cues:
                if not entries["assets/vangogh/sounds/starry/" + cue + ".ogg"].startswith(b"OggS"):
                    raise RuntimeError("Invalid Ogg container for cue " + cue)
            manifest = ("Manifest-Version: 1.0\r\nImplementation-Title: " + ("vangogh-starry-vfx-lab" if args.mode == "lab" else "vangogh")
                        + "\r\nImplementation-Version: " + VERSION + "\r\nMixinConfigs: " + mixins + "\r\n\r\n")
            entries["META-INF/MANIFEST.MF"] = manifest.encode("utf-8")
            entries["META-INF/starry-vfx-build.json"] = json.dumps({"mode": args.mode, "namespace": "SRG", "java": 17,
                "frameworkSha256": meta.get("framework", {}).get("sha256"), "sourceHashes": {
                    str(p.relative_to(ROOT)).replace("\\", "/"): sha(p) for p in sources}}, indent=2).encode("utf-8")
            artifact = ROOT / "dist" / ("vangogh-starry-vfx-lab-" + VERSION + ".jar" if args.mode == "lab" else "vangogh-" + VERSION + ".jar")
            artifact.parent.mkdir(exist_ok=True)
            # Fixed ZIP metadata makes repeated builds from identical inputs reproducible.
            with zipfile.ZipFile(artifact, "w", compression=zipfile.ZIP_DEFLATED, compresslevel=9) as archive:
                for name, data in sorted(entries.items()):
                    info = zipfile.ZipInfo(name, (2026, 12, 7, 0, 0, 0))
                    info.compress_type = zipfile.ZIP_DEFLATED
                    archive.writestr(info, data)
            with zipfile.ZipFile(artifact) as archive:
                if archive.testzip() is not None:
                    raise RuntimeError("JAR integrity check failed")
            meta["artifact"] = describe(artifact)
            meta["jarEntries"] = len(entries)
            meta["resourceHashes"] = {n: hashlib.sha256(v).hexdigest() for n, v in entries.items() if not n.endswith(".class")}
            artifact.with_suffix(".jar.sha256").write_text(sha(artifact) + "  " + artifact.name + "\n", encoding="ascii")
            say("Built: " + str(artifact))
            say("SHA-256: " + sha(artifact))
        meta["status"] = "success"
        say("SUCCESS: Java17/SRG compile verified; no game launch or deployment")
        return 0
    except (OSError, RuntimeError, ValueError, zipfile.BadZipFile, subprocess.SubprocessError) as error:
        meta["status"] = "failed"
        meta["error"] = str(error)
        say("FAILED: " + str(error))
        return 1
    finally:
        meta["completedUtc"] = datetime.now(timezone.utc).isoformat()
        (build / "metadata.json").write_text(json.dumps(meta, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
        say("Metadata: " + str(build / "metadata.json"))
        log.close()


if __name__ == "__main__":
    raise SystemExit(main())
