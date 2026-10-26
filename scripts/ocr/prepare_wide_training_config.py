#!/usr/bin/env python3
"""Create a machine-local PaddleOCR config from the wide-recognizer template."""

from __future__ import annotations

import argparse
from pathlib import Path

import yaml


REPO_ROOT = Path(__file__).resolve().parents[2]
DEFAULT_TEMPLATE = REPO_ROOT / "scripts/ocr/recognizer_wide_corrected.yml"
DEFAULT_OUTPUT = REPO_ROOT / "ocr-spike/recognizer_wide.local.yml"
DICTIONARY = REPO_ROOT / "artifacts/ocr/vaipe_vietnamese_dict.txt"


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--template", type=Path, default=DEFAULT_TEMPLATE)
    parser.add_argument("--research-root", required=True, type=Path)
    parser.add_argument("--train-manifest", required=True, type=Path)
    parser.add_argument("--pretrained-model", required=True, type=Path)
    parser.add_argument("--save-model-dir", required=True, type=Path)
    parser.add_argument("--validation-manifest", type=Path)
    parser.add_argument("--output", type=Path, default=DEFAULT_OUTPUT)
    args = parser.parse_args()

    template = args.template.resolve()
    research_root = args.research_root.resolve()
    crop_root = research_root / "dataset/processed/vaipe-ocr-crops"
    train_manifest = args.train_manifest.resolve()
    validation_manifest = (
        args.validation_manifest.resolve()
        if args.validation_manifest
        else crop_root / "paddleocr/rec_gt_validation.txt"
    )

    missing = [
        path
        for path in (template, DICTIONARY, crop_root, train_manifest, validation_manifest)
        if not path.exists()
    ]
    if missing:
        parser.error("required path does not exist: " + ", ".join(str(path) for path in missing))

    config = yaml.safe_load(template.read_text(encoding="utf-8"))
    config["Global"]["character_dict_path"] = str(DICTIONARY.resolve())
    config["Global"]["pretrained_model"] = str(args.pretrained_model.resolve())
    config["Global"]["save_model_dir"] = str(args.save_model_dir.resolve())

    for section, manifest in (("Train", train_manifest), ("Eval", validation_manifest)):
        dataset = config[section]["dataset"]
        dataset["data_dir"] = str(crop_root.resolve())
        dataset["label_file_list"] = [str(manifest)]

    output = args.output.resolve()
    output.parent.mkdir(parents=True, exist_ok=True)
    output.write_text(
        yaml.safe_dump(config, allow_unicode=True, sort_keys=False),
        encoding="utf-8",
        newline="\n",
    )
    print({"config": str(output), "dataset": str(crop_root.resolve())})


if __name__ == "__main__":
    main()
