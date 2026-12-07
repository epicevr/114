"""Collect the fixed candidates and existing evidence; never build or touch Minecraft."""
from __future__ import annotations

import hashlib
import json
from pathlib import Path
import shutil
import subprocess
import zipfile

ROOT = Path(__file__).resolve().parents[2]
DELIVERY = ROOT.parents[1] / "交付/星夜画师-星月夜降临特效-20261207"


def digest(path: Path) -> str:
    return hashlib.sha256(path.read_bytes()).hexdigest()


def put(source: Path, relative: str) -> None:
    target = DELIVERY / relative
    target.parent.mkdir(parents=True, exist_ok=True)
    shutil.copy2(source, target)


def main() -> None:
    DELIVERY.mkdir(parents=True, exist_ok=True)
    builds = {}
    for mode, name in (("full", "vangogh-0.1.0.jar"),
                       ("lab", "vangogh-starry-vfx-lab-0.1.0.jar")):
        artifact = ROOT / "dist" / name
        checksum = digest(artifact)
        candidates = sorted((ROOT / "out/local-builds").glob(f"*-{mode}/metadata.json"), reverse=True)
        metadata_path = next(p for p in candidates
                             if json.loads(p.read_text("utf-8")).get("artifact", {}).get("sha256") == checksum)
        metadata = json.loads(metadata_path.read_text("utf-8"))
        for source in metadata["sources"]:
            if digest(Path(source["path"])) != source["sha256"]:
                raise RuntimeError("Source changed after fixed build: " + source["path"])
        # Match every production resource against the actual JAR, including textures/audio.
        with zipfile.ZipFile(artifact) as archive:
            for path in (ROOT / "src/main/resources").rglob("*"):
                if not path.is_file():
                    continue
                key = path.relative_to(ROOT / "src/main/resources").as_posix()
                if mode == "lab" and not (key.startswith("assets/vangogh/") or key == "pack.mcmeta"):
                    continue
                if archive.read(key) != path.read_bytes():
                    raise RuntimeError("Resource differs from fixed JAR: " + key)
        put(artifact, "候选包/" + name)
        put(artifact.with_suffix(".jar.sha256"), "候选包/" + name + ".sha256")
        put(metadata_path, "验证/" + mode + "-build-metadata.json")
        builds[mode] = {"file": "候选包/" + name, "bytes": artifact.stat().st_size, "sha256": checksum}

    visual = ROOT / "out/starry-visual"
    production_scene = ROOT / "src/main/java/com/immortaladdon/vangogh/vfx/StarryScene.java"
    evidence = json.loads((visual / "preview-evidence.json").read_text("utf-8"))
    if digest(production_scene) != evidence["sourceSha256"]:
        raise RuntimeError("Preview uses a different production scene")
    for name in ("starry-night-720p20-audio-offline.mp4", "starry-night-720p20-offline.mp4"):
        put(visual / name, "预览/" + name)
    for name in ("minecraft-standard-5fps-sampled.mp4", "minecraft-low-5fps-sampled.mp4"):
        put(visual / name, "预览/" + name)
    for name in ("preview-evidence.json", "audio-mix-evidence.json", "workbench-check.json",
                 "workbench-changed-check.json", "native-capture-video.json"):
        put(visual / name, "验证/" + name)
    workbench = visual / "workbench"
    for name in ("index.html", "workbench.js", "brush_atlas.png", "terrain.bin", "sky-backdrop.bin",
                 "standard.bin.gz", "low.bin.gz", "README.md"):
        put(workbench / name, "工作台/" + name)

    native = ROOT / "out/starry-native-run"
    native_result = json.loads((native / "run-result.json").read_text("utf-8"))
    full_result = json.loads((native / "attempt2-full-sequence-shutdown-bug/probe-result.json").read_text("utf-8"))
    if not native_result.get("restored") or not native_result.get("passed") or not full_result.get("passed"):
        raise RuntimeError("Full sequence, shutdown lifecycle or environment restoration is not verified")
    for path in native.iterdir():
        if path.is_file() and path.name in {
            "run-result.json", "probe-result.json", "probe-events.log", "frames.csv", "frame-statistics.json",
            "runtime-before.json", "runtime-after.json", "minecraft-latest.log", "launch.log",
            "runtime-settings.json", "shutdown-evidence.json",
        }:
            put(path, "验证/原生最终/" + path.name)
        elif path.is_dir() and path.name.startswith("attempt"):
            for child in path.rglob("*"):
                if child.is_file() and child.suffix in (".json", ".log", ".csv", ".txt"):
                    put(child, "验证/" + child.relative_to(native).as_posix())
    # Preserve the actual framebuffer captures without opening or interpreting images.
    for folder in native.iterdir():
        if folder.is_dir() and (folder.name == "captures" or folder.name.startswith("captures-previous-")):
            for path in folder.glob("*.png"):
                put(path, "验证/原生截图/" + folder.name + "/" + path.name)

    for name in ("ribbon-seams-checks.log", "landscape-rise-checks.log"):
        put(ROOT / "out/starry-preview" / name, "验证/" + name)
    put(ROOT / "out/starry-network-checks/checks.log", "验证/network-checks.log")
    for path in (ROOT / "docs/starry-night-vfx").glob("*.md"):
        put(path, "技术说明/" + path.name)

    tracked = subprocess.check_output(["git", "ls-files", "-z", "--cached", "--others", "--exclude-standard"],
                                      cwd=ROOT).decode("utf-8").split("\0")
    source_archive = DELIVERY / "源码快照.zip"
    with zipfile.ZipFile(source_archive, "w", zipfile.ZIP_DEFLATED) as archive:
        for relative in sorted(set(filter(None, tracked))):
            path = ROOT / relative
            if path.is_file():
                archive.write(path, "星夜画师-114-协作开发/" + relative)
    baseline = subprocess.check_output(["git", "rev-parse", "HEAD"], cwd=ROOT, text=True).strip()
    branch = subprocess.check_output(["git", "branch", "--show-current"], cwd=ROOT, text=True).strip()
    source_state = {"upstream": "https://github.com/epicevr/114", "baseline": baseline,
                    "branch": branch, "changesCommitted": False, "pushed": False,
                    "sourceArchive": source_archive.name, "sourceArchiveSha256": digest(source_archive)}
    (DELIVERY / "源码状态.json").write_text(json.dumps(source_state, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    manifest = {"artifacts": builds, "nativeFinal": native_result,
                "previewSourceSha256": evidence["sourceSha256"], "files": []}
    for path in sorted(DELIVERY.rglob("*")):
        if path.is_file() and path.name != "manifest.json":
            manifest["files"].append({"path": path.relative_to(DELIVERY).as_posix(),
                                      "bytes": path.stat().st_size, "sha256": digest(path)})
    (DELIVERY / "manifest.json").write_text(json.dumps(manifest, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps({"delivery": str(DELIVERY), "builds": builds,
                      "files": len(manifest["files"]), "nativePassed": native_result.get("passed")},
                     ensure_ascii=False, indent=2))


if __name__ == "__main__":
    main()
