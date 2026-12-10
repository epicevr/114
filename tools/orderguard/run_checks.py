"""Check the packaged adapter against actual OrderGuard, including the optional-absent case."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import subprocess
import tempfile
import zipfile


BASE = Path(__file__).resolve().parent
ROOT = BASE.parents[1]
parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("--metadata", type=Path, required=True, help="Successful full build metadata.json")
parser.add_argument("--orderguard", type=Path, required=True, help="Installed OrderGuard 0.4.6 JAR")
parser.add_argument("--dcr", type=Path, required=True, help="Installed stellaraxis DCR carrier JAR")
parser.add_argument("--out", type=Path, default=ROOT / "out/orderguard-compat")
args = parser.parse_args()
meta = json.loads(args.metadata.read_text(encoding="utf-8"))
assert meta["status"] == "success" and meta["mode"] == "full" and "artifact" in meta
jar = Path(meta["artifact"]["path"])
assert hashlib.sha256(jar.read_bytes()).hexdigest() == meta["artifact"]["sha256"]
out = args.out.resolve()
classes = out / "classes"
classes.mkdir(parents=True, exist_ok=True)
java_bin = Path(meta["javac"]["path"]).parent
base = [classes, jar, *(Path(p["path"]) for p in meta["classpath"])]
client_srg = next(path for path in base if path.name.startswith("client-1.20.1-") and path.name.endswith("-srg.jar"))
base.append(client_srg.with_name(client_srg.name.replace("-srg.jar", "-extra.jar")).resolve(strict=True))
with_manager = [*base, args.orderguard.resolve(strict=True), args.dcr.resolve(strict=True)]
# The core's world-time check uses an API added by the installed Forge patch jar.
forge = next(path for path in base if path.name.startswith("forge-") and path.name.endswith("-universal.jar"))
forge_patch = out / "forge-patched"
resource_location = "net/minecraft/resources/ResourceLocation.class"
(forge_patch / resource_location).parent.mkdir(parents=True, exist_ok=True)
with zipfile.ZipFile(forge.with_name(forge.name.replace("-universal.jar", "-client.jar"))) as archive:
    (forge_patch / resource_location).write_bytes(archive.read(resource_location))


def classpath(paths):
    return os.pathsep.join(map(str, paths))


def run(label, command):
    result = subprocess.run(list(map(str, command)), cwd=out, stdout=subprocess.PIPE, stderr=subprocess.STDOUT)
    log = out / (label + ".log")
    log.write_bytes(result.stdout)
    print(result.stdout.decode("utf-8", "replace").strip(), flush=True)
    if result.returncode:
        raise SystemExit(f"{label} failed; see {log}")


with tempfile.TemporaryDirectory(prefix="vg-orderguard-", dir="D:/tmp") as temporary:
    options = Path(temporary) / "javac.args"
    options.write_text("\n".join('"' + str(value).replace("\\", "/") + '"' for value in (
        "--release", "17", "-encoding", "UTF-8", "-proc:none", "-cp", classpath(with_manager),
        "-d", classes, *sorted(BASE.glob("*.java")))) + "\n", encoding="utf-8")
    run("compile", [java_bin / "javac.exe", "-J-Dfile.encoding=UTF-8", "@" + str(options)])

for side in ("SERVER", "CLIENT"):
    for presence, cp in (("absent", base), ("present", with_manager)):
        transformed = out / side.lower()
        run(f"mixin-{side.lower()}-{presence}", [java_bin / "java.exe", "-Dfile.encoding=UTF-8", "-cp", classpath(cp),
            "VgMixinCheck", side, presence, transformed])

for presence, cp in (("absent", base), ("no-backend", [out / "server", *base, args.orderguard.resolve()]),
                     ("present", [forge_patch, out / "server", *with_manager])):
    run(f"dcr-{presence}", [java_bin / "java.exe", "-Dfile.encoding=UTF-8", "-Xverify:all", "-cp", classpath(cp),
        "com.immortaladdon.vangogh.VgOrderGuardCheck", presence, out])
