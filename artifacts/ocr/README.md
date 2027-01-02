# OCR inference artifacts

These files are recognition-only ONNX artifacts. The Android integration must provide detector-generated line crops and use the same preprocessing as the offline evaluator.

## Files

- `vaipe_rec64.onnx`: standard recognizer, input `[1,3,48,320]`.
- `vaipe_rec64_wide.onnx`: long-line recognizer, input `[1,3,48,640]` and output `[1,80,178]`.
- `vaipe_vietnamese_dict.txt`: CTC dictionary used by both models.

## Bundled with the Android app

`app/ocr/` is packed into the APK as assets and read by `GroupOcrEngine.kt`:

- `vaipe_rec48.onnx`: the recognizer after five rounds of fine-tuning, one model for every line length, input `[N,3,48,W]`, 231 output classes. Lines are straightened from the detector's four corners without extra padding, resized to height 48 at their own aspect ratio (at most 1280 wide) and padded with zeros to a multiple of 32, at least 320.
- `ppocrv5_mobile_det.onnx`: PaddleOCR's stock PP-OCRv5_mobile_det detector (Apache-2.0), converted with paddle2onnx 2.1.0.
- `vaipe_vietnamese_dict.txt`: the dictionary for this model: the 176 entries below, in the same order, plus 53 characters the older models could not write. It must stay paired with `vaipe_rec48.onnx`.

Round five learned from B-MOD (non-commercial research) and VinText (research and education only, no redistribution). Their images are not in this repository. Use this model for research and coursework only; review both licences before any commercial release.

It is the app's only OCR engine on Android: ML Kit was removed on 2027-01-02. Scanning itself is still switched on with `RN_FEATURE_OCR_ENABLED`. The models are Git LFS files; the build stops when they are only pointers. Results: `evals/reports/ocr-real-photos-2027-01-02.md` (current model), `evals/reports/ocr-hard-photos-2027-01-02.md` (round 4), `evals/reports/ocr-vaipe-finetune-2027-01-02.md` and `evals/reports/ocr-group-model-android-2027-01-02.md` (round 3). The two models below are the earlier versions, kept for comparison.

## Routing prototype

Use `vaipe_rec64_wide.onnx` when `crop_width / crop_height >= 10`; otherwise use `vaipe_rec64.onnx`.

Preprocessing contract:

- crop with four-pixel replicated padding;
- resize to height 48 and preserve aspect ratio;
- normalize `float32 / 255`, then `(x - 0.5) / 0.5`;
- pad the remaining tensor width with normalized zero values, matching the evaluator and PaddleOCR recognition preprocessing;
- keep the same BGR channel order used by the evaluator;
- decode with CTC using `vaipe_vietnamese_dict.txt` and the space character.

## Reproducing the wide experiment

Run the commands from the MediCare repository root. Pass local paths explicitly; no script assumes the original author's drive layout.

```powershell
python scripts/ocr/prepare_wide_long_manifest.py --source "D:\path\to\NCKH_Mediacare-\dataset\processed\vaipe-ocr-crops\paddleocr\rec_gt_train.txt" --output "ocr-spike\rec_gt_train_long_41_79.txt" --min-length 41 --max-length 79
python scripts/ocr/prepare_wide_training_config.py --research-root "D:\path\to\NCKH_Mediacare-" --train-manifest "ocr-spike\rec_gt_train_long_41_79.txt" --pretrained-model "ocr-spike\train64-full-b8\latest" --save-model-dir "ocr-spike\train64-wide-long-fixed" --output "ocr-spike\recognizer_wide.local.yml"
python D:\path\to\PaddleOCR\tools\train.py -c ocr-spike\recognizer_wide.local.yml
```

The generated config points to the committed CTC dictionary, the supplied research dataset, and the supplied checkpoint/output paths. `recognizer_wide.yml` is a historical failed trial; use `recognizer_wide_corrected.yml` through the config generator. The corrected wide model requires the local PaddleOCR `wide_rec` source patch described in the NO-GO report. That patch is not included here, so the training recipe is not yet fully reproducible from this repository alone.

To inspect one batch before training:

```powershell
python scripts/ocr/diagnose_wide_ctc.py --paddleocr-src "D:\path\to\PaddleOCR" --config "ocr-spike\recognizer_wide.local.yml" --device gpu
```

Latency and memory on a real phone, real camera photos of prescriptions and the VAIPE-P licensing review remain open.
