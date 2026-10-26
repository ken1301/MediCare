#!/usr/bin/env python3
"""Create a recognizer manifest focused on long text lines for the wide spike."""

import argparse
from pathlib import Path


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--source", required=True, type=Path)
    parser.add_argument("--output", required=True, type=Path)
    parser.add_argument("--min-length", type=int, default=41)
    parser.add_argument("--max-length", type=int)
    args = parser.parse_args()

    source = args.source
    target = args.output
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
        rows.append(line)
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_text("\n".join(rows) + "\n", encoding="utf-8")
    print({"rows": len(rows), "output": str(target)})


if __name__ == "__main__":
    main()
