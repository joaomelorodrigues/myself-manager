#!/usr/bin/env python3
"""
Builds the exercise catalogue the app ships for "Criar o meu plano".

Source: the public exercises-dataset (https://github.com/hasaneyldrm/exercises-dataset).
The data (names, body parts, equipment, muscles, steps) is MIT; the media (thumbnails and GIFs)
is (c) Gym visual - https://gymvisual.com/ and is used at 180x180 with that credit on every use.

Get the dataset without its 123 MB of GIFs (they are downloaded by the app when needed):

    git clone --depth 1 --filter=blob:none --sparse \
        https://github.com/hasaneyldrm/exercises-dataset.git /tmp/exercises-dataset
    git -C /tmp/exercises-dataset sparse-checkout set data images

Then, from the repository root:

    python3 tools/catalog/build_catalog.py /tmp/exercises-dataset

It writes, under modules/workout/src/commonMain/composeResources/files/catalog/:
  - exercises.json : one entry per exercise, only what the app reads (English text).
  - thumbs/<media>.jpg : the dataset's 180x180 thumbnail of each exercise, copied as is.

The GIF of an exercise is "<media>.gif", both in the dataset's videos/ folder and among the
GIFs the app already bundles (files/gifs/), so no GIF name is stored separately.
"""

import argparse
import json
import re
import shutil
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / "modules" / "workout" / "src" / "commonMain" / "composeResources" / "files" / "catalog"
MEDIA = re.compile(r"^[0-9A-Za-z_-]+$")
MAX_SIDE = 180


def jpeg_size(data: bytes):
    """Width and height from a JPEG's SOF marker, or None."""
    i = 2
    while i + 9 < len(data):
        if data[i] != 0xFF:
            i += 1
            continue
        marker = data[i + 1]
        if marker in (0xC0, 0xC1, 0xC2, 0xC3, 0xC5, 0xC6, 0xC7, 0xC9, 0xCA, 0xCB, 0xCD, 0xCE, 0xCF):
            height = (data[i + 5] << 8) | data[i + 6]
            width = (data[i + 7] << 8) | data[i + 8]
            return width, height
        length = (data[i + 2] << 8) | data[i + 3]
        i += 2 + length
    return None


def clean(text: str) -> str:
    # A few names carry "45в°", a UTF-8/CP1251 mix-up of "45°".
    return re.sub(r"\s+", " ", (text or "").replace("в°", "°")).strip()


def media_of(record) -> str:
    gif = record["gif_url"].split("/")[-1]
    image = record["image"].split("/")[-1]
    base = gif.rsplit(".", 1)[0]
    if image.rsplit(".", 1)[0] != base:
        raise ValueError(f"{record['id']}: GIF {gif} and image {image} do not share a name")
    if not MEDIA.match(base):
        raise ValueError(f"{record['id']}: unexpected media name {base!r}")
    return base


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("dataset", type=Path, help="checkout of exercises-dataset with data/ and images/")
    parser.add_argument("--out", type=Path, default=OUT, help="output folder (default: Workout's composeResources)")
    args = parser.parse_args()

    source = args.dataset / "data" / "exercises.json"
    images = args.dataset / "images"
    records = json.loads(source.read_text(encoding="utf-8"))

    thumbs = args.out / "thumbs"
    if thumbs.exists():
        shutil.rmtree(thumbs)
    thumbs.mkdir(parents=True)

    exercises = []
    total_bytes = 0
    for record in sorted(records, key=lambda r: r["id"]):
        media = media_of(record)
        steps = [clean(step) for step in record.get("instruction_steps", {}).get("en", []) if clean(step)]
        if not steps:
            steps = [clean(s) + "." for s in clean(record.get("instructions", {}).get("en", "")).split(". ") if clean(s)]
        exercises.append({
            "id": record["id"],
            "name": clean(record["name"]),
            "bodyPart": clean(record["body_part"]),
            "equipment": clean(record["equipment"]),
            "target": clean(record["target"]),
            "secondary": [clean(m) for m in record.get("secondary_muscles", []) if clean(m)],
            "steps": steps,
            "media": media,
        })
        image = images / f"{media}.jpg"
        data = image.read_bytes()
        size = jpeg_size(data)
        if size is None or max(size) > MAX_SIDE:
            raise ValueError(f"{image.name}: expected a JPEG of at most {MAX_SIDE}x{MAX_SIDE}, got {size}")
        (thumbs / image.name).write_bytes(data)
        total_bytes += len(data)

    catalogue = {
        "source": "https://github.com/hasaneyldrm/exercises-dataset",
        "license": "Data: MIT. Media: (c) Gym visual - https://gymvisual.com/ (180x180, credit on every use).",
        "mediaBase": "https://raw.githubusercontent.com/hasaneyldrm/exercises-dataset/main/videos/",
        "exercises": exercises,
    }
    text = json.dumps(catalogue, ensure_ascii=False, separators=(",", ":"))
    (args.out / "exercises.json").write_text(text + "\n", encoding="utf-8")
    print(f"{len(exercises)} exercises, exercises.json {len(text.encode('utf-8')) / 1024:.0f} KB, "
          f"{len(exercises)} thumbnails {total_bytes / 1024 / 1024:.1f} MB -> {args.out}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
