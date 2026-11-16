"""Isolated runner using the research environment, not the AI service venv."""
import argparse
import importlib.util
from functools import partial
import sys
import warnings
from pathlib import Path


def main():
    from PIL import Image

    parser = argparse.ArgumentParser()
    parser.add_argument("--research-root", required=True)
    parser.add_argument("--image", required=True)
    parser.add_argument("--device", default="cpu")
    args = parser.parse_args()
    Image.MAX_IMAGE_PIXELS = 16_000_000
    with warnings.catch_warnings():
        warnings.simplefilter("error", Image.DecompressionBombWarning)
        with Image.open(args.image) as image:
            if image.format not in {"JPEG", "PNG"} or image.width * image.height > 16_000_000:
                raise ValueError("Unsupported image")
            image.verify()
    root = Path(args.research_root).resolve()
    script = root / "scripts" / "ocr-single-image.py"
    model = root / "dataset/processed/vaipe-ocr-crops/paddleocr/fine-tune-rec64/inference-best"
    sys.argv = [str(script), "--image", args.image, "--model-dir", str(model), "--device", args.device]
    spec = importlib.util.spec_from_file_location("medicare_research_ocr", script)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    # Paddle 3.3.1's Windows oneDNN detector path fails on PIR attributes.
    # Override only the documented detector option, leaving research weights intact.
    if args.device == "cpu":
        module.TextDetection = partial(module.TextDetection, enable_mkldnn=False)
    module.main()


if __name__ == "__main__":
    main()
