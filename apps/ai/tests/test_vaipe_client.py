import base64
import subprocess
import tempfile
import unittest
from pathlib import Path
from types import SimpleNamespace
from unittest.mock import patch

from fastapi import HTTPException
from vaipe_client import recognize_image, _inference_slot


class VaipeClientTest(unittest.TestCase):
    def setUp(self):
        self.directory = tempfile.TemporaryDirectory()
        self.addCleanup(self.directory.cleanup)
        root = Path(self.directory.name)
        for name in ["python.exe", "scripts/ocr-single-image.py", "dataset/processed/vaipe-ocr-crops/paddleocr/fine-tune-rec64/inference-best/inference.json", "dataset/processed/vaipe-ocr-crops/paddleocr/fine-tune-rec64/inference-best/inference.pdiparams"]:
            path = root / name
            path.parent.mkdir(parents=True, exist_ok=True)
            path.touch()
        self.settings = SimpleNamespace(ocr_enabled=True, vaipe_enabled=True, vaipe_research_root=str(root), vaipe_python=str(root / "python.exe"), vaipe_device="cpu")
        self.image = base64.b64encode(b"\xff\xd8\xffsynthetic").decode()

    def assert_status(self, code, image=None):
        with self.assertRaises(HTTPException) as error:
            recognize_image(image if image is not None else self.image, self.settings)
        self.assertEqual(error.exception.status_code, code)

    def test_disabled_and_missing_runtime_do_not_run(self):
        with patch("vaipe_client.subprocess.run") as run:
            self.settings.vaipe_enabled = False
            self.assert_status(503)
            self.settings.vaipe_enabled = True
            self.settings.vaipe_python = ""
            self.assert_status(503)
            run.assert_not_called()

    def test_rejects_invalid_encoding_type_and_size(self):
        self.assert_status(400, "!bad!")
        self.assert_status(400, base64.b64encode(b"not an image").decode())
        self.assert_status(413, base64.b64encode(b"\xff\xd8\xff" + b"a" * 1048576).decode())

    def test_runs_existing_script_and_cleans_image_and_output(self):
        paths = []
        def run(command, **kwargs):
            image_path = Path(command[command.index("--image") + 1])
            paths.append(image_path.parent)
            self.assertTrue(image_path.is_file())
            self.assertEqual(image_path.suffix, ".jpg")
            self.assertEqual(kwargs["timeout"], 90)
            self.assertNotIn("shell", kwargs)
            kwargs["stdout"].write(b'log\n{"text":"Synthetic medicine"}\n')
        with patch("vaipe_client.subprocess.run", side_effect=run):
            self.assertEqual(recognize_image(self.image, self.settings), {"rawText": "Synthetic medicine", "engine": "vaipe-rec64"})
        self.assertFalse(paths[0].exists())

    def test_timeout_and_worker_errors_are_sanitized_and_release_slot(self):
        for error, status in [(subprocess.TimeoutExpired("private path", 90), 504), (subprocess.CalledProcessError(1, "patient data"), 502)]:
            with patch("vaipe_client.subprocess.run", side_effect=error):
                self.assert_status(status)
            self.assertTrue(_inference_slot.acquire(blocking=False))
            _inference_slot.release()

    def test_busy_does_not_start_second_worker(self):
        _inference_slot.acquire()
        try:
            with patch("vaipe_client.subprocess.run") as run:
                self.assert_status(503)
                run.assert_not_called()
        finally:
            _inference_slot.release()

    def test_invalid_output_is_not_returned(self):
        with patch("vaipe_client.subprocess.run"):
            self.assert_status(502)
