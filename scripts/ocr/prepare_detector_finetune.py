#!/usr/bin/env python3
"""Prepare VAIPE public-train boxes for PaddleOCR DB detector fine-tuning."""

from __future__ import annotations

import argparse
import json
from pathlib import Path


def gate_stems(manifest: Path) -> set[str]:
    stems = set()
    for raw in manifest.read_bytes().splitlines():
        parts = raw.decode("utf-8").split("\t", 1)
        if len(parts) == 2:
            stems.add(Path(parts[0]).stem.rsplit("_", 1)[0])
    return stems


def paddle_label(label_path: Path) -> str:
    items = json.loads(label_path.read_text(encoding="utf-8"))
    annotations = []
    for item in items:
        box = item.get("box")
        if not box or len(box) != 4:
            continue
        x1, y1, x2, y2 = [float(value) for value in box]
        annotations.append(
            {
                "transcription": item.get("text") or "text",
                "points": [[x1, y1], [x2, y1], [x2, y2], [x1, y2]],
            }
        )
    return json.dumps(annotations, ensure_ascii=False)


def write_manifest(stems, image_dir: Path, label_dir: Path, output: Path) -> int:
    box_count = 0
    lines = []
    for stem in sorted(stems):
        image = image_dir / f"{stem}.png"
        label = label_dir / f"{stem}.json"
        if not image.is_file() or not label.is_file():
            continue
        encoded = paddle_label(label)
        box_count += len(json.loads(encoded))
        lines.append(f"{image.resolve()}\t{encoded}")
    output.write_text("\n".join(lines) + "\n", encoding="utf-8")
    return box_count


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--research-root", required=True, type=Path)
    parser.add_argument("--gate-manifest", required=True, type=Path)
    parser.add_argument("--output-dir", required=True, type=Path)
    args = parser.parse_args()

    public_train = args.research_root / "dataset/external/vaipe-p/public_train"
    image_dir = public_train / "image"
    label_dir = public_train / "label"
    all_stems = {path.stem for path in image_dir.glob("*.png")}
    eval_stems = gate_stems(args.gate_manifest)
    train_stems = all_stems - eval_stems
    args.output_dir.mkdir(parents=True, exist_ok=True)
    train_boxes = write_manifest(train_stems, image_dir, label_dir, args.output_dir / "train.txt")
    eval_boxes = write_manifest(eval_stems, image_dir, label_dir, args.output_dir / "eval.txt")
    summary = {
        "all_images": len(all_stems),
        "train_images": len(train_stems),
        "eval_images": len(eval_stems),
        "train_boxes": train_boxes,
        "eval_boxes": eval_boxes,
        "train_manifest": str((args.output_dir / "train.txt").resolve()),
        "eval_manifest": str((args.output_dir / "eval.txt").resolve()),
    }
    (args.output_dir / "summary.json").write_text(
        json.dumps(summary, ensure_ascii=False, indent=2) + "\n", encoding="utf-8"
    )
    print(json.dumps(summary, ensure_ascii=False))


if __name__ == "__main__":
    main()
