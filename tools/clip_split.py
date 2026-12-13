"""Splits one long video of back-to-back exercise clips into one file per exercise.

Usage:  python tools/clip_split.py <video> <out dir> <id> [<id> ...] [--ffmpeg path] [--starts s1,s2,...]

The ids are the exercises in the order they appear. The cuts are found with ffmpeg's scene
detection: the (number of ids - 1) strongest hard cuts are used. If the video's maker gave the
start time of each clip, pass them with --starts instead. Each piece is written as <out dir>/<id>.mp4
(re-encoded at high quality, audio dropped), ready for tools/clip_process.py. A contact sheet of
each piece (8 frames) is written to <out dir>/sheets/ for checking which exercise it shows.
"""
import argparse
import re
import shutil
import subprocess
from pathlib import Path


def run(cmd: list[str]) -> subprocess.CompletedProcess:
    return subprocess.run(cmd, check=True, capture_output=True, text=True)


def duration(ffprobe: str, path: Path) -> float:
    out = run([ffprobe, "-v", "error", "-show_entries", "format=duration", "-of", "csv=p=0", str(path)])
    return float(out.stdout.strip())


def scene_cuts(ffmpeg: str, path: Path) -> list[tuple[float, float]]:
    """(time, score) of every frame whose scene-change score is above 0.2."""
    proc = subprocess.run([ffmpeg, "-hide_banner", "-i", str(path), "-vf",
                           "scale=320:-1,select='gt(scene,0.2)',metadata=print", "-an", "-f", "null", "-"],
                          capture_output=True, text=True)
    cuts, time = [], None
    for line in proc.stderr.splitlines():
        if m := re.search(r"pts_time:([0-9.]+)", line):
            time = float(m.group(1))
        elif (m := re.search(r"lavfi\.scene_score=([0-9.]+)", line)) and time is not None:
            cuts.append((time, float(m.group(1))))
    return cuts


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("video", type=Path)
    ap.add_argument("out", type=Path)
    ap.add_argument("ids", nargs="+")
    ap.add_argument("--ffmpeg", default=shutil.which("ffmpeg") or "ffmpeg")
    ap.add_argument("--starts", help="comma-separated start time (s) of each clip")
    a = ap.parse_args()
    ffprobe = str(Path(a.ffmpeg).with_name("ffprobe" + Path(a.ffmpeg).suffix))
    total = duration(ffprobe, a.video)
    n = len(a.ids)

    if a.starts:
        starts = [float(s) for s in a.starts.split(",")]
        if len(starts) != n:
            raise SystemExit(f"--starts has {len(starts)} times for {n} ids")
    else:
        found = scene_cuts(a.ffmpeg, a.video)
        # Keep the strongest cuts, at least 2 s apart, then use the n - 1 strongest.
        picked: list[tuple[float, float]] = []
        for t, s in sorted(found, key=lambda c: -c[1]):
            if all(abs(t - p) >= 2.0 for p, _ in picked) and 1.0 < t < total - 1.0:
                picked.append((t, s))
        if len(picked) < n - 1:
            raise SystemExit(f"found {len(picked)} cuts, need {n - 1}: pass --starts")
        cuts = sorted(picked[: n - 1])
        weakest = min(s for _, s in cuts)
        extra = picked[n - 1][1] if len(picked) > n - 1 else 0.0
        print(f"cuts: {', '.join(f'{t:.2f}s ({s:.2f})' for t, s in cuts)}")
        print(f"weakest cut used {weakest:.2f}, strongest unused {extra:.2f}")
        starts = [0.0] + [t for t, _ in cuts]

    a.out.mkdir(parents=True, exist_ok=True)
    sheets = a.out / "sheets"
    sheets.mkdir(exist_ok=True)
    ends = starts[1:] + [total]
    for clip_id, start, end in zip(a.ids, starts, ends):
        dest = a.out / f"{clip_id}.mp4"
        run([a.ffmpeg, "-y", "-v", "error", "-ss", f"{start:.3f}", "-to", f"{end:.3f}", "-i", str(a.video),
             "-an", "-c:v", "libx264", "-preset", "medium", "-crf", "16", "-pix_fmt", "yuv420p", str(dest)])
        length = end - start
        run([a.ffmpeg, "-y", "-v", "error", "-i", str(dest), "-vf",
             f"fps={8 / length:.4f},scale=320:-1,tile=4x2", "-frames:v", "1", str(sheets / f"{clip_id}.jpg")])
        print(f"{clip_id}: {start:.2f}-{end:.2f}s ({length:.1f}s)")


if __name__ == "__main__":
    main()
