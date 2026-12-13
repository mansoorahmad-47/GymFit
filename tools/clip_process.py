"""Turns raw AI-generated clips (Muse, Flow/Veo) into small looping exercise clips for the app.

Usage:  python tools/clip_process.py <raw dir> [--ffmpeg path] [--sheets dir]

<raw dir> holds downloaded clips named <exercise id>.mp4. For each one this:
  1. if the clip shows several repetitions, keeps the longest stretch that ends exactly where it
     began (same pose, moving the same way), so it loops seamlessly at normal speed;
  2. otherwise trims the still ends and cuts at the frame where the pose returns to the start,
     or plays the movement forward then backward (sped up if one direction is over 3.5 s),
     so it always loops seamlessly,
  3. scales to 480p, drops the audio and compresses it (H.264, no B-frame tricks),
and writes app/src/main/res/raw/clip_<id>.mp4. With --sheets it also writes a contact sheet
(8 frames) per clip for checking the form by eye.
"""
import argparse
import json
import shutil
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "app/src/main/res/raw"
W, H = 64, 36  # size of the frames used to measure motion


def run(cmd: list[str], **kw) -> subprocess.CompletedProcess:
    return subprocess.run(cmd, check=True, capture_output=True, **kw)


def probe_fps(ffprobe: str, path: Path) -> float:
    rate = run([ffprobe, "-v", "error", "-select_streams", "v:0", "-show_entries", "stream=r_frame_rate",
                "-of", "csv=p=0", str(path)], text=True).stdout.strip()
    num, _, den = rate.partition("/")
    return float(num) / float(den or 1)


def gray_frames(ffmpeg: str, path: Path) -> list[bytes]:
    raw = run([ffmpeg, "-v", "error", "-i", str(path), "-vf", f"scale={W}:{H},format=gray",
               "-f", "rawvideo", "-"]).stdout
    size = W * H
    return [raw[i:i + size] for i in range(0, len(raw) - size + 1, size)]


def diff(a: bytes, b: bytes) -> float:
    return sum(abs(x - y) for x, y in zip(a, b)) / len(a)


def repeat_loop(frames: list[bytes], fps: float) -> tuple[float, float] | None:
    """(start, end) in seconds of the longest stretch that ends where it began, for clips that show
    several repetitions: the frames around the end match the frames around the start (same pose,
    moving the same way), so playing it on repeat has no visible jump. None if there is no such point."""
    n = len(frames)
    base = frames[0]
    span = max(diff(f, base) for f in frames)
    if n < fps * 4 or span <= 0:
        return None

    def mismatch(i: int, j: int) -> float:
        return sum(diff(frames[i + k], frames[j + k]) for k in (-2, 0, 2)) / 3

    min_len = int(fps * 2.0)
    starts = range(2, min(n // 3, int(fps * 2.0)))
    scored = [(mismatch(i, j), i, j) for i in starts for j in range(i + min_len, n - 2)]
    if not scored:
        return None
    best = min(s for s, _, _ in scored)
    if best > span * 0.2:
        return None
    # Of the near-perfect joins, take the longest stretch, so the loop holds as many full reps as it can.
    _, i, j = max((j - i, i, j) for s, i, j in scored if s <= max(best * 1.15, best + 0.3))
    return i / fps, j / fps


def plan(frames: list[bytes], fps: float) -> tuple[float, float, bool]:
    """(start, end, ping_pong) in seconds. Loops at a natural return-to-start point when the clip has one."""
    steps = [diff(frames[i], frames[i - 1]) for i in range(1, len(frames))]
    if not steps or max(steps) < 0.3:
        return 0.0, len(frames) / fps, False  # (almost) still, e.g. a plank: loop as is
    if loop := repeat_loop(frames, fps):
        return loop[0], loop[1], False
    moving = [i for i, d in enumerate(steps) if d >= max(steps) * 0.15]
    pad = int(fps * 0.15)
    first = max(0, moving[0] - pad)
    last = min(len(frames) - 1, moving[-1] + 1 + pad)
    base = frames[first]
    far = [diff(frames[i], base) for i in range(first, last + 1)]
    span = max(far)
    earliest = first + int(fps * 2.5)
    if span > 0 and earliest < last:
        best = min(range(earliest, last + 1), key=lambda i: diff(frames[i], base))
        # Back at the start pose, after having moved well away from it: a full repetition.
        if diff(frames[best], base) < span * 0.12 and max(far[: best - first + 1]) > span * 0.6:
            return first / fps, best / fps, False
    return first / fps, (last + 1) / fps, True


def process(ffmpeg: str, ffprobe: str, src: Path, sheets: Path | None) -> Path:
    fps = probe_fps(ffprobe, src)
    start, end, ping_pong = plan(gray_frames(ffmpeg, src), fps)
    length = end - start
    # One slow movement (played forward and back): keep each direction at a realistic 2-3.5 s.
    speed = max(1.0, length / 3.5) if ping_pong else 1.0
    out = OUT / f"clip_{src.stem}.mp4"
    base = (f"[0:v]trim=start={start:.3f}:end={end:.3f},setpts=(PTS-STARTPTS)/{speed:.3f},"
            "scale=854:480:flags=lanczos,fps=30,format=yuv420p")
    graph = base + (",split[f][r0];[r0]reverse[r];[f][r]concat=n=2:v=1:a=0[v]" if ping_pong else "[v]")
    run([ffmpeg, "-y", "-v", "error", "-i", str(src), "-filter_complex", graph, "-map", "[v]", "-an",
         "-c:v", "libx264", "-preset", "slow", "-crf", "28", "-profile:v", "main", "-pix_fmt", "yuv420p",
         "-metadata", "comment=AI-generated exercise video", "-movflags", "+faststart", str(out)])
    dur = length / speed * (2 if ping_pong else 1)
    if sheets:
        sheets.mkdir(parents=True, exist_ok=True)
        run([ffmpeg, "-y", "-v", "error", "-i", str(out), "-vf",
             f"fps={8 / dur:.4f},scale=320:-1,tile=4x2", "-frames:v", "1", str(sheets / f"{src.stem}.jpg")])
    mode = "forward+back" if ping_pong else "natural loop"
    print(f"{src.stem}: {start:.2f}-{end:.2f}s, {mode}, x{speed:.2f}, {dur:.1f}s, {out.stat().st_size // 1024} KB")
    return out


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("raw", type=Path)
    ap.add_argument("--ffmpeg", default=shutil.which("ffmpeg") or "ffmpeg")
    ap.add_argument("--sheets", type=Path)
    a = ap.parse_args()
    ffprobe = str(Path(a.ffmpeg).with_name("ffprobe" + Path(a.ffmpeg).suffix))
    exercises = json.loads((ROOT / "app/src/main/assets/exercises.json").read_text(encoding="utf-8"))["exercises"]
    ids = {e["id"] for e in exercises}
    for src in sorted(a.raw.glob("*.mp4")):
        if src.stem not in ids:
            print(f"skip {src.name}: not an exercise id", file=sys.stderr)
            continue
        process(a.ffmpeg, ffprobe, src, a.sheets)


if __name__ == "__main__":
    main()
