"""Makes one picture per instruction step for the exercise page's "Steps" view, from AI-generated storyboard grids
(Muse, or Nano Banana in Google Flow) or, for exercises without a grid, from frames of the exercise's video.

Usage:  python tools/step_pictures.py <grid dir or image> [--videos <video dir or file>] [--only id,id]
            [--ffmpeg path] [--panels 1,2,3,5,6] [--cols 3] [--rows 2] [--size 640x480] [--sheet out.png]

<grid dir> holds downloaded grids named <exercise id>.png (or .jpg/.webp). A grid holds equal
panels in reading order (left to right, top row first) separated by dark gutters, panel N showing
instruction step N of the exercise (extra panels are ignored). For each step this finds the
panel's exact edges (the gutters drift a few pixels), trims the gutter, fits it to 4:3 and writes
app/src/main/res/drawable-nodpi/step_<exercise id>_<step>.webp. A square panel is widened by
fading its sides into the studio background rather than cropped, so the whole body and the
equipment stay in the picture. Pictures for higher step numbers left from before are removed.

<video dir> holds the raw exercise videos <exercise id>.mp4 (the clips start and end in the
starting position and show 2 reps). An exercise with a video but no grid gets its pictures from
three frames of the first rep: the starting position, the far end of the rep and halfway back. Which one
each step shows is read from the order of its steps (setup steps, then the movement, then the way
back), and the frame is cropped to 4:3 around the man and his equipment.

tools/step_pictures.json fixes individual exercises after checking them by eye:
  {"<exercise id>": {"panels": [1, 2, 3, 5, 6], "flip": [3], "grid": [2, 3], "phases": "SSFFM", "frames": [0.3, 1.8]}}
"panels" picks the grid panel for each step (default 1, 2, 3, …); "flip" mirrors those steps'
pictures (by step number) when the generator drew one facing the other way; "grid" gives the
columns and rows of a grid that was not drawn 3 across and 2 down; "crop" gives the left and right
edge (0 to 1) of the part of a wide panel to keep, which is then heightened to 4:3 if it is wider
than that (without it the middle of a wide panel is kept); for videos, "phases"
sets each step's position (S start, F far end, M halfway back) and "frames" sets each step's frame
in seconds. --panels overrides "panels" for a single grid.
"""
import argparse
import json
import re
import subprocess
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "app/src/main/res/drawable-nodpi"
EXERCISES = ROOT / "app/src/main/assets/exercises.json"
OVERRIDES = Path(__file__).with_name("step_pictures.json")
IMAGES = (".png", ".jpg", ".jpeg", ".webp")


def gray(ffmpeg: str, image: Path) -> tuple[int, int, bytes]:
    probe = subprocess.run([ffmpeg, "-hide_banner", "-i", str(image)], capture_output=True, text=True).stderr
    w, h = map(int, re.search(r", (\d{2,5})x(\d{2,5})", probe).groups())
    raw = subprocess.run([ffmpeg, "-v", "error", "-i", str(image), "-f", "rawvideo", "-pix_fmt", "gray", "-"],
                         capture_output=True, check=True).stdout
    return w, h, raw


def spans(profile: list[float], count: int, length: int) -> list[tuple[int, int]]:
    """First and last pixel of each of `count` panels along one axis, from the mean brightness per line."""
    edges = []
    for k in range(count + 1):
        guess = round(length * k / count)
        lo, hi = max(0, guess - length // 20), min(length, guess + length // 20)
        if k in (0, count):
            # outer edge: skip a black border if there is one
            rng = range(0, hi) if k == 0 else range(length - 1, lo - 1, -1)
            pos = next((i for i in rng if profile[i] > 6), 0 if k == 0 else length - 1)
            edges.append((pos, pos))
            continue
        dark = [i for i in range(lo, hi) if profile[i] < 12]
        if not dark:
            edges.append((guess, guess - 1))
            continue
        runs, run = [], [dark[0]]
        for i in dark[1:]:
            if i == run[-1] + 1:
                run.append(i)
            else:
                runs.append(run); run = [i]
        runs.append(run)
        best = min(runs, key=lambda r: abs((r[0] + r[-1]) / 2 - guess))  # the gutter nearest the even split
        edges.append((best[0], best[-1]))
    out = []
    for k in range(count):
        start = edges[k][1] + (0 if k == 0 else 1)
        end = edges[k + 1][0] - (0 if k + 1 == count else 1)
        out.append((start + 2, end - 2))  # lose the anti-aliased gutter edge
    return out


def to_4x3(ffmpeg: str, grid: Path, box: tuple[int, int, int, int], dest: Path, size: tuple[int, int], quality: int,
           flip: bool = False, pad_wide: bool = False) -> None:
    x, y, w, h = box
    ow, oh = size
    # RGB first: cropping a 4:2:0 picture (a JPEG grid) rounds odd sizes down, which breaks the edge crops below
    crop = f"format=rgb24,crop={w}:{h}:{x}:{y}" + (",hflip" if flip else "")
    if pad_wide and w * oh // ow - h >= 16:  # a pixel or two over 4:3 is cropped off: too thin to blur
        # too wide to crop without cutting the body off (a video frame of someone lying down): heighten it with the
        # frame's own top and bottom rows, blurred, and fade the frame into them
        pad = (w * oh // ow - h + 1) // 2
        fade = max(24, pad * 2 // 3)
        fc = (f"[0]{crop},format=rgba,split=3[p][t][b];"
              f"[t]crop={w}:6:0:0,scale={w}:{pad},gblur=sigma=24[tb];"
              f"[b]crop={w}:6:0:{h - 6},scale={w}:{pad},gblur=sigma=24[bb];"
              f"[tb][p][bb]vstack=3,format=rgb24[bg];"
              f"[0]{crop},format=rgba,geq=r='r(X,Y)':g='g(X,Y)':b='b(X,Y)':a='255*min(1,min(Y,H-1-Y)/{fade})'[fg];"
              f"[bg][fg]overlay=0:{pad},scale={ow}:{oh}:flags=lanczos")
        args = ["-filter_complex", fc]
    elif w * oh >= h * ow:
        # wide enough: crop the middle to 4:3
        nw = h * ow // oh
        vf = f"{crop},crop={nw}:{h}:{(w - nw) // 2}:0,scale={ow}:{oh}:flags=lanczos"
        args = ["-vf", vf]
    elif h * ow // oh - w < 16:
        # a pixel or two under 4:3: too thin to widen with a blur, so crop the height instead
        nh = w * oh // ow
        args = ["-vf", f"{crop},crop={w}:{nh}:0:{(h - nh) // 2},scale={ow}:{oh}:flags=lanczos"]
    else:
        # too tall (square panels): widen with the panel's own edges, blurred, and fade the panel into them
        pad = (h * ow // oh - w + 1) // 2
        fade = max(24, pad * 2 // 3)
        fc = (f"[0]{crop},format=rgba,split=3[p][l][r];"
              f"[l]crop=6:{h}:0:0,scale={pad}:{h},gblur=sigma=24[lb];"
              f"[r]crop=6:{h}:{w - 6}:0,scale={pad}:{h},gblur=sigma=24[rb];"
              f"[lb][p][rb]hstack=3,format=rgb24[bg];"
              f"[0]{crop},format=rgba,geq=r='r(X,Y)':g='g(X,Y)':b='b(X,Y)':a='255*min(1,min(X,W-1-X)/{fade})'[fg];"
              f"[bg][fg]overlay={pad}:0,scale={ow}:{oh}:flags=lanczos")
        args = ["-filter_complex", fc]
    subprocess.run([ffmpeg, "-v", "error", "-y", "-i", str(grid), *args,
                    "-c:v", "libwebp", "-quality", str(quality), "-compression_level", "6", str(dest)], check=True)


def remove_extra(exercise: str, count: int) -> None:
    for old in OUT.glob(f"step_{exercise}_*.webp"):
        # only this exercise's own files: "lying_leg_raise" also matches step_lying_leg_raise_hip_lift_5
        n = old.stem.removeprefix(f"step_{exercise}_")
        if n.isdigit() and int(n) > count:
            old.unlink()


def cut(ffmpeg: str, grid: Path, exercise: str, panels: list[int], cols: int, rows: int,
        size: tuple[int, int], quality: int, flip: frozenset[int] = frozenset(),
        keep: list[float] | None = None) -> list[Path]:
    w, h, px = gray(ffmpeg, grid)
    col_profile = [sum(px[y * w + x] for y in range(0, h, 2)) / (h / 2) for x in range(w)]
    row_profile = [sum(px[y * w + x] for x in range(0, w, 2)) / (w / 2) for y in range(h)]
    xs, ys = spans(col_profile, cols, w), spans(row_profile, rows, h)
    OUT.mkdir(parents=True, exist_ok=True)
    written = []
    for step, panel in enumerate(panels, start=1):
        r, c = divmod(panel - 1, cols)
        (x0, x1), (y0, y1) = xs[c], ys[r]
        if keep:
            width = x1 - x0 + 1
            x0, x1 = x0 + round(width * keep[0]), x0 + round(width * keep[1]) - 1
        dest = OUT / f"step_{exercise}_{step}.webp"
        to_4x3(ffmpeg, grid, (x0, y0, x1 - x0 + 1, y1 - y0 + 1), dest, size, quality, flip=step in flip,
               pad_wide=keep is not None)
        written.append(dest)
    remove_extra(exercise, len(panels))
    return written


# Reading a step's text to tell where in the rep its picture belongs: S = the clip's starting position, F = the far end
# of the rep, M = halfway back from the far end.
SETUP = re.compile(r"^(set|adjust|attach|select|load|grab|grip|hold|stand|sit|lie|kneel|place|start|step|hang|position|"
                   r"get|hook|rest|choose|put|plant|begin|unrack|straddle|face|loop|anchor|secure|wrap|tilt|release)\b")
CUE = re.compile(r"^(keep|brace|breathe|exhale|inhale|look|don't|do not|avoid|engage|maintain|retract|tuck|pull your shoulder"
                 r"|set your shoulder|squeeze your (glutes|core|abs)|stay|finish|repeat|switch|alternate|control)\b")
MOVE = re.compile(r"\b(lower|bend|sink|descend|squat|press|push|pull|raise|lift|curl|drive|extend|straighten|row|jump|kick|"
                  r"crunch|thrust|open|rise|rotate|twist|sweep|swing|step|reach|hinge|roll|bring|shrug|flex|rock|sit up|"
                  r"climb|march|hop|sprint|run|spread|squeeze)\b")
ENDPOINT = re.compile(r"\b(until|toward|towards|as high|as far|as low|as deep|parallel|all the way|over the bar|above|"
                      r"up to|down to|in front of|to (your|the) (chest|chin|shoulders?|hips?|ribs|sternum|forehead|floor|bar|"
                      r"knees?|thighs?|waist|stomach|ears|toes|glutes?|face|side|ceiling|handles?))\b")
PAUSE = re.compile(r"\b(pause|squeeze|hold|at the top|at the bottom|for a second|for 1|briefly|tracking)\b")
RETURN = re.compile(r"\b(return|lower|back (up|down|to)|come back|release|let|straighten|stand (back )?up|to the start|"
                    r"starting position|full hang|full extension|full stretch|reverse)\b")
VW, VH = 64, 36  # frame size used to measure how far the body has moved


def phases(steps: list[str]) -> str:
    """One letter per step (S, F or M) from the order of the steps: setup until the main movement, then the far end of
    the rep until the way back, then halfway back, then the start again."""
    texts = [t.lower().strip() for t in steps]
    moves = [i for i, t in enumerate(texts) if not SETUP.match(t) and not CUE.match(t) and MOVE.search(t)]
    # the main movement: the first moving step that says where it goes, else the first moving step
    main = next((i for i in moves if ENDPOINT.search(texts[i])), moves[0] if moves else len(texts))
    out, phase = [], "S"
    for i, t in enumerate(texts):
        if phase == "S":
            if i == main:
                phase = "F"
            out.append(phase)
        elif phase == "F":
            if CUE.match(t) or PAUSE.search(t) or not (RETURN.search(t) or MOVE.search(t)):
                out.append("F")
            else:
                phase = "R"
                out.append("M")
        else:
            out.append("S")
    return "".join(out)


def video_info(ffmpeg: str, video: Path) -> tuple[int, int, float]:
    probe = subprocess.run([ffmpeg, "-hide_banner", "-i", str(video)], capture_output=True, text=True).stderr
    w, h = map(int, re.search(r", (\d{2,5})x(\d{2,5})", probe).groups())
    fps = float(re.search(r"([\d.]+) fps", probe).group(1))
    return w, h, fps


def video_frames(ffmpeg: str, video: Path, w: int, h: int) -> list[bytes]:
    raw = subprocess.run([ffmpeg, "-v", "error", "-i", str(video), "-vf", f"scale={w}:{h},format=gray", "-f", "rawvideo", "-"],
                         capture_output=True, check=True).stdout
    return [raw[i:i + w * h] for i in range(0, len(raw) - w * h + 1, w * h)]


def pick_frames(frames: list[bytes], fps: float, letters: str) -> list[int]:
    """Frame numbers for steps marked S (start), F (far end of the first rep) or M (halfway back from it)."""
    def diff(a: bytes, b: bytes) -> float:
        return sum(abs(x - y) for x, y in zip(a, b)) / len(a)
    start = min(len(frames) - 1, round(fps * 0.25))  # skip the very first frames, sometimes still settling
    dist = [diff(f, frames[start]) for f in frames]
    window = range(start, max(start + 1, int(len(frames) * 0.55)))
    far = max(window, key=lambda i: dist[i])
    back = next((i for i in range(far, len(frames)) if dist[i] <= dist[far] / 2), far)
    return [{"S": start, "F": far, "M": back}[c] for c in letters]


def frame_box(ffmpeg: str, video: Path, picks: list[int], w: int, h: int, out_w: int, out_h: int) -> tuple[int, int, int, int]:
    """The 4:3 (or wider) box around the man and his equipment in all the picked frames."""
    sw, sh = 320, 180
    cols: set[int] = set()
    sel = "+".join(f"eq(n\\,{i})" for i in sorted(set(picks)))
    raw = subprocess.run([ffmpeg, "-v", "error", "-i", str(video), "-vf", f"select='{sel}',scale={sw}:{sh},format=gray",
                          "-fps_mode", "passthrough", "-f", "rawvideo", "-"], capture_output=True, check=True).stdout
    for k in range(0, len(raw) - sw * sh + 1, sw * sh):
        px = raw[k:k + sw * sh]
        border = sorted(px[y * sw + x] for y in range(sh) for x in (0, 1, sw - 2, sw - 1))
        bg = border[len(border) // 2]
        for x in range(sw):
            if sum(1 for y in range(0, sh - sh // 10) if px[y * sw + x] > bg + 30) >= 3:  # ignore the floor strip
                cols.add(x)
    if not cols:
        return 0, 0, w, h
    margin = sw // 25
    lo, hi = max(0, min(cols) - margin) * w // sw, min(sw, max(cols) + 1 + margin) * w // sw
    bw = min(w, max(hi - lo, h * out_w // out_h))
    x = min(max(0, (lo + hi) // 2 - bw // 2), w - bw)
    return x, 0, bw, h


def from_video(ffmpeg: str, video: Path, exercise: dict, size: tuple[int, int], quality: int,
               fix: dict, tmp: Path) -> list[Path]:
    w, h, fps = video_info(ffmpeg, video)
    steps = exercise["instructions"]
    letters = fix.get("phases") or phases(steps)
    if fix.get("frames"):
        picks = [min(round(t * fps), round(fps * 7.9)) for t in fix["frames"]]
    else:
        picks = pick_frames(video_frames(ffmpeg, video, VW, VH), fps, letters)
    box = frame_box(ffmpeg, video, picks, w, h, *size)
    OUT.mkdir(parents=True, exist_ok=True)
    written = []
    for step, n in enumerate(picks, start=1):
        still = tmp / f"{exercise['id']}_{step}.png"
        subprocess.run([ffmpeg, "-v", "error", "-y", "-i", str(video), "-vf", f"select='eq(n\\,{n})'",
                        "-fps_mode", "passthrough", "-frames:v", "1", str(still)], check=True)
        dest = OUT / f"step_{exercise['id']}_{step}.webp"
        to_4x3(ffmpeg, still, box, dest, size, quality, flip=step in fix.get("flip", []), pad_wide=True)
        still.unlink()
        written.append(dest)
    remove_extra(exercise["id"], len(picks))
    print(f"{exercise['id']}: frames at " + ", ".join(f"{n / fps:.2f}s" for n in picks)
          + ("" if fix.get("frames") else f" ({letters})"))
    return written


def sheet(ffmpeg: str, made: list[Path], dest: Path) -> None:
    """Rows of up to 6 thumbnails, one row per exercise."""
    by_ex: dict[str, list[Path]] = {}
    for f in made:
        by_ex.setdefault(f.stem.rsplit("_", 1)[0], []).append(f)
    inputs, chains, rows_out = [], [], []
    for ri, files in enumerate(by_ex.values()):
        first = len(inputs) // 2
        for f in files[:6]:
            chains.append(f"[{len(inputs) // 2}:v]scale=256:192[i{len(inputs) // 2}]")
            inputs += ["-i", str(f)]
        n = len(inputs) // 2 - first
        row = "".join(f"[i{first + k}]" for k in range(n)) + (f"hstack={n}," if n > 1 else "")
        chains.append(f"{row}pad=1536:192:0:0:black[r{ri}]")
        rows_out.append(f"[r{ri}]")
    fc = ";".join(chains) + (f";{''.join(rows_out)}vstack={len(rows_out)}" if len(rows_out) > 1 else "")
    subprocess.run([ffmpeg, "-v", "error", "-y", *inputs, "-filter_complex", fc,
                    *([] if len(rows_out) > 1 else ["-map", rows_out[0]]), "-frames:v", "1", str(dest)], check=True)
    print("sheet:", dest)


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("grids", type=Path)
    ap.add_argument("--ffmpeg", default="ffmpeg")
    ap.add_argument("--panels", help="comma-separated panel numbers for steps 1, 2, … (single grid only)")
    ap.add_argument("--cols", type=int, default=3)
    ap.add_argument("--rows", type=int, default=2)
    ap.add_argument("--size", default="640x480")
    ap.add_argument("--quality", type=int, default=72)
    ap.add_argument("--videos", type=Path, help="folder (or one file) of exercise videos <exercise id>.mp4: exercises "
                                                  "without a grid get their pictures from frames of their video")
    ap.add_argument("--only", help="comma-separated exercise ids to make pictures for")
    ap.add_argument("--sheet", type=Path, help="also write a contact sheet of every picture made, for checking by eye")
    a = ap.parse_args()
    size = tuple(map(int, a.size.split("x")))
    exercises = {e["id"]: e for e in json.loads(EXERCISES.read_text(encoding="utf-8"))["exercises"]}
    steps = {k: len(e["instructions"]) for k, e in exercises.items()}
    fixes = json.loads(OVERRIDES.read_text(encoding="utf-8")) if OVERRIDES.exists() else {}
    only = set(a.only.split(",")) if a.only else None

    all_grids = [a.grids] if a.grids.is_file() else sorted(p for p in a.grids.iterdir() if p.suffix.lower() in IMAGES)
    grids = [g for g in all_grids if only is None or g.stem in only]
    made = []
    for grid in grids:
        exercise = grid.stem
        if exercise not in steps:
            print(f"skip {grid.name}: no exercise with id {exercise}")
            continue
        fix = fixes.get(exercise, {})
        panels = [int(p) for p in a.panels.split(",")] if a.panels else fix.get("panels") or list(range(1, steps[exercise] + 1))
        if len(panels) != steps[exercise]:
            print(f"note {exercise}: {len(panels)} pictures for {steps[exercise]} steps")
        cols, rows = fix.get("grid", [a.cols, a.rows])
        files = cut(a.ffmpeg, grid, exercise, panels, cols, rows, size, a.quality, frozenset(fix.get("flip", [])),
                    fix.get("crop"))
        made += files
        print(f"{exercise}: {len(files)} pictures, {sum(f.stat().st_size for f in files) // 1024} KB")
    if a.videos:
        videos = [a.videos] if a.videos.is_file() else sorted(a.videos.glob("*.mp4"))
        have_grid = {g.stem for g in all_grids}
        with tempfile.TemporaryDirectory() as tmp:
            for video in videos:
                if video.stem not in exercises or video.stem in have_grid or (only is not None and video.stem not in only):
                    continue
                made += from_video(a.ffmpeg, video, exercises[video.stem], size, a.quality, fixes.get(video.stem, {}), Path(tmp))
    if a.sheet and made:
        sheet(a.ffmpeg, made, a.sheet)


if __name__ == "__main__":
    main()
