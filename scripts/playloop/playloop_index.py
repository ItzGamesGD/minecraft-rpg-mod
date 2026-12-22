#!/usr/bin/env python3
"""Build the play loop index and one contact sheet from a PlayLoopClientCapture run (decision 0010).

Usage: playloop_index.py <client.log> <screenshot dir> <out dir>
Writes <out>/index.tsv, <out>/index.md and <out>/contact-sheet.png (when Pillow is available).
Exits non-zero when a started step never finished, a logged screenshot is missing, or the loop did not complete.
It only arranges files and checks that steps ran; it judges nothing about the game.
"""
import os
import re
import sys

SHOT = re.compile(r"RPG_PLAYLOOP_SHOT (\S+) (\S+\.png)")
START = re.compile(r"RPG_PLAYLOOP_STEP_START (\S+) ?(.*)")
OK = re.compile(r"RPG_PLAYLOOP_STEP_OK (\S+) (\d+)")
COMPLETE = re.compile(r"RPG_PLAYLOOP_COMPLETE steps=(\d+) shots=(\d+)")


def parse(log_path):
    steps, shots, complete = [], [], None
    with open(log_path, encoding="utf-8", errors="replace") as log:
        for line in log:
            if m := START.search(line):
                steps.append({"id": m.group(1), "description": m.group(2).strip(), "ms": None})
            elif m := OK.search(line):
                for step in reversed(steps):
                    if step["id"] == m.group(1) and step["ms"] is None:
                        step["ms"] = int(m.group(2))
                        break
            elif m := SHOT.search(line):
                shots.append((m.group(1), m.group(2)))
            elif m := COMPLETE.search(line):
                complete = (int(m.group(1)), int(m.group(2)))
    return steps, shots, complete


def write_index(out, steps, rows):
    os.makedirs(out, exist_ok=True)
    with open(os.path.join(out, "index.tsv"), "w", encoding="utf-8") as f:
        f.write("n\tstep\tfile\tpresent\n")
        for i, (step, name, present) in enumerate(rows, 1):
            f.write(f"{i}\t{step}\t{name}\t{'yes' if present else 'no'}\n")
    with open(os.path.join(out, "index.md"), "w", encoding="utf-8") as f:
        f.write("# Play loop capture\n\n## Steps\n\n| step | what | result | ms |\n|---|---|---|---|\n")
        for step in steps:
            result = "ok" if step["ms"] is not None else "did not finish"
            f.write(f"| {step['id']} | {step['description']} | {result} | {step['ms'] if step['ms'] is not None else ''} |\n")
        f.write("\n## Screenshots\n\n| # | step | file |\n|---|---|---|\n")
        for i, (step, name, present) in enumerate(rows, 1):
            f.write(f"| {i} | {step} | `{name}`{'' if present else ' (missing)'} |\n")


def contact_sheet(out, shots_dir, rows):
    try:
        from PIL import Image, ImageDraw
    except ImportError:
        print("Pillow missing: no contact sheet")
        return
    present = [r for r in rows if r[2]]
    if not present:
        return
    tw, th, cols, label = 480, 270, 4, 22
    height = ((len(present) + cols - 1) // cols) * (th + label)
    sheet = Image.new("RGB", (cols * tw, height), (24, 24, 24))
    draw = ImageDraw.Draw(sheet)
    for i, (step, name, _) in enumerate(present):
        img = Image.open(os.path.join(shots_dir, name)).convert("RGB")
        img.thumbnail((tw, th))
        x, y = (i % cols) * tw, (i // cols) * (th + label)
        sheet.paste(img, (x, y + label))
        draw.text((x + 4, y + 4), f"{i + 1}. {name[len('playloop-'):-4][:60]}", fill=(255, 255, 255))
    sheet.save(os.path.join(out, "contact-sheet.png"))
    print(f"contact sheet: {len(present)} shots")


def main(argv):
    if len(argv) != 4:
        sys.exit(__doc__)
    log_path, shots_dir, out = argv[1], argv[2], argv[3]
    steps, shots, complete = parse(log_path)
    rows = [(step, name, os.path.isfile(os.path.join(shots_dir, name))) for step, name in shots]
    write_index(out, steps, rows)
    contact_sheet(out, shots_dir, rows)
    problems = []
    if not steps:
        problems.append("no RPG_PLAYLOOP_STEP_START line in the log")
    problems += [f"step {s['id']} started but did not finish" for s in steps if s["ms"] is None]
    problems += [f"screenshot {name} was logged but not found" for _, name, present in rows if not present]
    if complete is None:
        problems.append("no RPG_PLAYLOOP_COMPLETE line in the log")
    print(f"steps: {len(steps)}, screenshots: {len(rows)}, missing: {sum(1 for r in rows if not r[2])}")
    for problem in problems:
        print("PROBLEM:", problem)
    return 1 if problems else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
