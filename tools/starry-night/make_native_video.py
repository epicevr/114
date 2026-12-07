"""Encode existing framebuffer captures at their 4-tick sampling rate; no frame synthesis."""
from pathlib import Path
import hashlib
import json
import subprocess
import sys
import os

ROOT = Path(__file__).resolve().parents[2]
BASE = Path(os.environ.get('STARRY_ART_OUTPUT', str(ROOT / 'out/starry-overhaul')))
OUT = BASE / 'visual'
sys.path.insert(0, str(ROOT / "out/starry-visual/vendor"))
import imageio_ffmpeg


def main():
    native = BASE / 'native'
    # Archived failed runs may sort after "captures". Never silently encode an older run.
    folder = native / "captures"
    if not all((folder / f"stage{s}-t{t:03d}.png").is_file()
               for s in (1, 2) for t in range(0, 300, 4)):
        raise RuntimeError("Latest native capture sequence is incomplete; archived frames are not substitutes")
    evidence = {"source": str(folder), "type": "actual Minecraft framebuffer samples",
                "fps": 5, "tickStep": 4, "interpolatedFrames": False,
                "audio": "silent; no microphone or sound-engine recording", "videos": []}
    evidence["runResultSha256"] = hashlib.sha256((native / "run-result.json").read_bytes()).hexdigest()
    ffmpeg = imageio_ffmpeg.get_ffmpeg_exe()
    for stage, quality in ((1, "standard"), (2, "low")):
        paths = [folder / f"stage{stage}-t{t:03d}.png" for t in range(0, 300, 4)]
        concat = OUT / f"native-{quality}-frames.txt"
        # ffconcat uses its own quoted file format; reject unusual quotes rather than shell-escape.
        if any("'" in str(p) for p in paths):
            raise ValueError("Capture paths with apostrophes are unsupported")
        concat.write_text("ffconcat version 1.0\n" + "".join(
            "file '" + p.as_posix() + "'\nduration 0.2\n" for p in paths), encoding="utf-8")
        video = OUT / f"minecraft-{quality}-5fps-sampled.mp4"
        with (OUT / f"native-{quality}-encode.log").open("wb") as log:
            subprocess.run([ffmpeg, "-y", "-f", "concat", "-safe", "0", "-i", str(concat),
                            "-r", "5", "-frames:v", "75", "-an", "-c:v", "libx264", "-crf", "18",
                            "-pix_fmt", "yuv420p", "-movflags", "+faststart", str(video)],
                           check=True, stdout=subprocess.DEVNULL, stderr=log)
        frames, duration = imageio_ffmpeg.count_frames_and_secs(str(video))
        if frames != 75 or abs(duration - 15.0) > .02:
            raise RuntimeError("Unexpected decoded native video timeline")
        evidence["videos"].append({"file": video.name, "frames": frames, "seconds": duration,
                                    "sha256": hashlib.sha256(video.read_bytes()).hexdigest(),
                                    "captureSha256": [hashlib.sha256(p.read_bytes()).hexdigest() for p in paths]})
    (OUT / "native-capture-video.json").write_text(json.dumps(evidence, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps({"videos": [{"file": x["file"], "frames": x["frames"], "seconds": x["seconds"]}
                                for x in evidence["videos"]]}, ensure_ascii=False, indent=2))


if __name__ == "__main__":
    main()
