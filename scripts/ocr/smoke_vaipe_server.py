"""Exercise the real VAIPe adapter on a synthetic image, without provider calls."""
import argparse
import base64
import subprocess
import sys
import tempfile
from pathlib import Path
from types import SimpleNamespace
from unittest.mock import patch


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--research-root", required=True)
    parser.add_argument("--python", required=True)
    parser.add_argument("--device", default="cpu")
    parser.add_argument("--diagnostics", action="store_true")
    args = parser.parse_args()
    sys.path.insert(0, str(Path(__file__).resolve().parents[2] / "apps/ai"))
    from vaipe_client import recognize_image

    with tempfile.TemporaryDirectory(prefix="medicare-synthetic-") as directory:
        image = Path(directory) / "synthetic.png"
        subprocess.run([args.python, "-c",
                        "from PIL import Image,ImageDraw,ImageFont; import sys; "
                        "image=Image.new('RGB',(1000,240),'white'); "
                        "draw=ImageDraw.Draw(image); "
                        "font=ImageFont.truetype('arial.ttf',48); "
                        "draw.text((40,70),'Paracetamol 500mg',font=font,fill='black'); "
                        "image.save(sys.argv[1])", str(image)], check=True)
        run = subprocess.run
        def run_worker(*command, **kwargs):
            if args.diagnostics:
                kwargs["stderr"] = None
            return run(*command, **kwargs)
        with patch("vaipe_client.subprocess.run", side_effect=run_worker):
            result = recognize_image(base64.b64encode(image.read_bytes()).decode(), SimpleNamespace(
                ocr_enabled=True, vaipe_enabled=True, vaipe_research_root=args.research_root,
                vaipe_python=args.python, vaipe_device=args.device))
        if not result["rawText"].strip():
            raise RuntimeError("VAIPe returned no text for the synthetic image")
        print(result)


if __name__ == "__main__":
    main()
