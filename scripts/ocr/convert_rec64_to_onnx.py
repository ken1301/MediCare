#!/usr/bin/env python3
"""Convert the VAIPe-P Rec64 Paddle export for an isolated Android OCR spike.

This script deliberately does not install dependencies, download model files,
or place artifacts inside the app repository. Run it in a dedicated Python
environment containing Paddle2ONNX, ONNX Runtime, and NumPy.
"""

from __future__ import annotations

import argparse
import hashlib
import json
import os
import shutil
import subprocess
import sys
from datetime import datetime, timezone
from pathlib import Path
from typing import Any


REPOSITORY_ROOT = Path(__file__).resolve().parents[2]
MODEL_FILES = ("inference.json", "inference.pdiparams", "inference.yml")
DEFAULT_OPSET = 17


def parse_args() -> argparse.Namespace:
    parser = argparse.ArgumentParser(
        description=(
            "Export a research recognizer to ONNX and verify that ONNX Runtime "
            "can execute it on CPU. This is not an end-to-end prescription OCR pipeline."
        )
    )
    parser.add_argument("--model-dir", required=True, type=Path)
    parser.add_argument("--dictionary", required=True, type=Path)
    parser.add_argument(
        "--output-dir",
        required=True,
        type=Path,
        help="Must be outside the MediCare repository; no model is copied into the app.",
    )
    parser.add_argument("--paddle2onnx", default="paddle2onnx")
    parser.add_argument("--opset-version", type=int, default=DEFAULT_OPSET)
    parser.add_argument(
        "--force",
        action="store_true",
        help="Allow replacing only vaipe_rec64.onnx and its manifest in output-dir.",
    )
    return parser.parse_args()


def ensure_outside_repository(path: Path) -> Path:
    resolved = path.expanduser().resolve()
    try:
        resolved.relative_to(REPOSITORY_ROOT)
    except ValueError:
        return resolved
    raise ValueError(
        f"Output must be outside the repository to prevent accidental app packaging: {resolved}"
    )


def sha256_file(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as source:
        for chunk in iter(lambda: source.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def find_converter(executable: str) -> str:
    converter = shutil.which(executable)
    if converter is None and Path(executable).is_file():
        converter = str(Path(executable).resolve())
    if converter is None:
        raise RuntimeError(
            "paddle2onnx was not found in PATH. Activate the dedicated conversion "
            "environment first; this script does not install packages."
        )
    return converter


def run_onnxruntime_cpu_smoke(model_path: Path) -> dict[str, Any]:
    smoke_code = r"""
import json
import sys
import numpy as np
import onnxruntime as ort

model_path = sys.argv[1]
session = ort.InferenceSession(model_path, providers=["CPUExecutionProvider"])
inputs = session.get_inputs()
if len(inputs) != 1:
    raise RuntimeError(f"Expected one recognizer input, found {len(inputs)}")

model_input = inputs[0]
fallback = (1, 3, 48, 320)
shape = [
    dimension if isinstance(dimension, int) and dimension > 0 else fallback[index]
    for index, dimension in enumerate(model_input.shape)
]
if len(shape) != 4:
    raise RuntimeError(f"Expected NCHW recognizer input, got {model_input.shape}")

outputs = session.run(None, {model_input.name: np.zeros(shape, dtype=np.float32)})
output_metadata = []
for index, output in enumerate(outputs):
    array = np.asarray(output)
    if array.size == 0:
        raise RuntimeError(f"Output {index} is empty")
    if np.issubdtype(array.dtype, np.number) and not np.isfinite(array).all():
        raise RuntimeError(f"Output {index} contains NaN or infinity")
    output_metadata.append({"shape": list(array.shape), "dtype": str(array.dtype)})

print(json.dumps({
    "onnxruntime_version": ort.__version__,
    "providers": session.get_providers(),
    "input": {"name": model_input.name, "shape": shape, "dtype": model_input.type},
    "outputs": output_metadata,
}, ensure_ascii=False))
"""
    result = subprocess.run(
        [sys.executable, "-c", smoke_code, str(model_path)],
        check=True,
        capture_output=True,
        text=True,
        encoding="utf-8",
    )
    return json.loads(result.stdout)


def main() -> int:
    args = parse_args()
    model_dir = args.model_dir.expanduser().resolve()
    dictionary = args.dictionary.expanduser().resolve()
    output_dir = ensure_outside_repository(args.output_dir)

    if not model_dir.is_dir():
        raise ValueError(f"Model directory does not exist: {model_dir}")
    missing = [name for name in MODEL_FILES if not (model_dir / name).is_file()]
    if missing:
        raise ValueError(f"Missing expected Paddle model files: {', '.join(missing)}")
    if not dictionary.is_file():
        raise ValueError(f"Recognition dictionary does not exist: {dictionary}")

    model_path = output_dir / "vaipe_rec64.onnx"
    manifest_path = output_dir / "vaipe_rec64.manifest.json"
    existing = [path.name for path in (model_path, manifest_path) if path.exists()]
    if existing and not args.force:
        raise FileExistsError(
            f"Refusing to overwrite {', '.join(existing)}. Use --force to replace only these outputs."
        )

    converter = find_converter(args.paddle2onnx)
    output_dir.mkdir(parents=True, exist_ok=True)
    command = [
        converter,
        "--model_dir",
        str(model_dir),
        "--model_filename",
        "inference.json",
        "--params_filename",
        "inference.pdiparams",
        "--opset_version",
        str(args.opset_version),
        "--save_file",
        str(model_path),
    ]
    print("Exporting research recognizer to ONNX (no application files are changed).")
    subprocess.run(command, check=True)
    if not model_path.is_file() or model_path.stat().st_size == 0:
        raise RuntimeError("Paddle2ONNX completed without producing a non-empty model.")

    runtime_report = run_onnxruntime_cpu_smoke(model_path)
    version = subprocess.run(
        [converter, "--version"],
        check=False,
        capture_output=True,
        text=True,
        encoding="utf-8",
    )
    converter_version = (version.stdout or version.stderr).strip() or "unreported"
    source_hashes = {name: sha256_file(model_dir / name) for name in MODEL_FILES}
    manifest = {
        "format": "medicare-ocr-spike-manifest-v1",
        "model": "VAIPe-P Rec64 recognition-only model",
        "research_repository": "https://github.com/ken1301/NCKH_Mediacare-",
        "research_commit": "9564318a33dc9cff825c192a9696f3b719926c1d",
        "role": "recognizer_only_requires_detector_generated_line_crops",
        "created_utc": datetime.now(timezone.utc).isoformat(),
        "conversion": {
            "paddle2onnx": converter_version,
            "opset_version": args.opset_version,
            "onnxruntime_cpu_smoke": runtime_report,
        },
        "artifacts": {
            "paddle_source_sha256": source_hashes,
            "dictionary_sha256": sha256_file(dictionary),
            "onnx_file": model_path.name,
            "onnx_sha256": sha256_file(model_path),
            "onnx_bytes": model_path.stat().st_size,
        },
        "limitations": [
            "CPU smoke with a zero tensor proves loadability, not OCR accuracy.",
            "Preprocessing, dictionary decoding, detector crops, and text parity remain separate gates.",
            "Do not ship this artifact in MediCare until numerical and on-device parity tests pass.",
        ],
    }
    manifest_path.write_text(
        json.dumps(manifest, ensure_ascii=False, indent=2) + os.linesep,
        encoding="utf-8",
    )
    print(f"ONNX model: {model_path}")
    print(f"Manifest:   {manifest_path}")
    print("CPU smoke passed. This does not yet qualify the model for app integration.")
    return 0


if __name__ == "__main__":
    try:
        raise SystemExit(main())
    except (FileExistsError, RuntimeError, ValueError, subprocess.CalledProcessError) as error:
        print(f"ERROR: {error}", file=sys.stderr)
        raise SystemExit(2) from error
