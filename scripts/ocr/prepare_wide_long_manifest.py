#!/usr/bin/env python3
"""Create a recognizer manifest focused on long text lines for the wide spike."""

import argparse
from pathlib import Path


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument(
        "--source",
        default=r"D:/HocTap/Projects/NCKH-Medicare/dataset/processed/vaipe-ocr-crops/paddleocr/rec_gt_train.txt",
    )
    parser.add_argument(
        "--output",
        default=r"D:/HocTap/Projects/MediCare/ocr-spike/rec_gt_train_long.txt",
    )
    parser.add_argument("--min-length", type=int, default=41)
    parser.add_argument("--max-length", type=int, default=None)
    args = parser.parse_args()

    source = Path(args.source)
    target = Path(args.output)
    rows = []
    for line in source.read_text(encoding="utf-8").splitlines():
        parts = line.split("\t", 1)
        if len(parts) != 2:
            continue
        length = len(parts[1])
        if length < args.min_length:
            continue
        if args.max_length is not None and length > args.max_length:
            continue
        if len(parts) == 2:
            rows.append(line)
    target.write_text("\n".join(rows) + "\n", encoding="utf-8")
    print({"rows": len(rows), "output": str(target)})


if __name__ == "__main__":
    main()
