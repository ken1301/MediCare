# OCR Spike — NO-GO Report

> **Lưu ý cập nhật 2026-10-26:** Các số liệu dưới đây là kết quả lịch sử được ghi nhận từ môi trường spike; chúng chưa được tái lập đầy đủ trong lượt closeout hiện tại vì thiếu crop/detector images, wide-source patch và thiết bị Android. Repo hiện có hai artifact ONNX và smoke CPU đã qua, nhưng điều đó chưa đạt điều kiện tích hợp. App hiện dùng ML Kit làm engine OCR duy nhất; chưa có nhánh fallback ONNX→ML Kit. Xem [báo cáo đóng phase bằng tiếng Việt](OCR_PHASE_CLOSEOUT.md) để biết bằng chứng, trạng thái gate và điều kiện mở lại.

Date: 2026-10-24  
Scope: isolated on-device OCR conversion and recognizer retraining spike  
Research source: `ken1301/NCKH_Mediacare-`, commit `9564318a33dc9cff825c192a9696f3b719926c1d`

## Decision

**NO-GO for MediCare app integration.**

The recognizer can be trained, exported, and executed through ONNX Runtime with numerical parity. A detector fine-tune materially improves the isolated detector gate, but the complete detector-to-recognizer pipeline and Android/on-device runtime parity are not approved. Keep the existing ML Kit fallback unchanged.

## Evidence

### Recognizer training

- GPU: RTX 4050 Laptop, CUDA runtime 12.9.
- Training: 5 epochs, batch size 8, isolated temporary environment.
- Validation accuracy:
  - Existing checkpoint, re-evaluated: `0.8358`.
  - After 1 epoch: `0.8637`.
  - After 5 epochs: `0.8961`.
- Final validation normalized edit distance: `0.9469`.

### Crop-level test

ONNX Runtime evaluation over 5,941 eligible crops:

- CER: `0.0890`
- WER: `0.1625`
- Exact match: `89.68%`

The previous crop baseline was CER `0.0912`, WER `0.1626`, and exact match `89.93%`. CER/WER improved slightly, while exact match decreased slightly.

### Paddle → ONNX parity

- Output shape: `[3, 40, 178]`.
- Maximum absolute difference: `3.16e-6`.
- Mean absolute difference: `6.11e-9`.
- ONNX output finite: yes.

The final ONNX artifact was produced outside the app repository. The converter could not consume the new PIR export directly, so the validated conversion used the previously convertible static graph with the retrained weights. This remains a spike artifact, not a shipping artifact.

### End-to-end detector gate

Evaluation on 176 labeled source images at IoU 0.5:

- Precision: `64.47%`
- Recall: `71.76%`
- F1: `67.92%`
- Recognition on matched detector boxes: CER `0.0842`, exact match `68.42%`.

This detector performance is the blocking issue. Recognizer-only crop metrics cannot qualify the complete OCR pipeline.

### Detector error analysis and threshold sweep

The reproducible analysis is in [`analyze_detector_gate.py`](../../scripts/ocr/analyze_detector_gate.py).

At the baseline `box_thresh=0.20`, the errors are concentrated in dense pages:

- Images with 26–40 ground-truth boxes: F1 `65.05%`.
- Images with more than 40 ground-truth boxes: F1 `68.22%`.
- Images with at most 25 boxes: F1 `93.24%`.
- Most false negatives have a minimum box dimension of 12–20 px (`1,096` of `1,739`).
- Most false positives have a minimum box dimension of at least 20 px (`2,279` of `2,436`), so the issue is not only tiny text.

Threshold sweep on the same 176-image gate:

| `box_thresh` | Precision | Recall | F1 |
| ---: | ---: | ---: | ---: |
| 0.20 | 64.47% | 71.76% | 67.92% |
| 0.30 | 64.58% | 71.76% | 67.98% |
| 0.40 | 64.74% | 71.76% | 68.07% |
| 0.50 | 64.90% | 71.76% | 68.16% |
| 0.65 | 65.86% | 71.73% | 68.67% |
| 0.70 | 67.14% | 71.62% | 69.31% |
| 0.80 | 68.64% | 63.11% | 65.76% |

The baseline threshold sweep peaked at `box_thresh=0.70`, but threshold tuning alone did not close the gate. The detector fine-tune below uses the corrected PaddleOCR BGR inference preprocessing; its full threshold sweep still needs to be repeated with that corrected path.

### Detector fine-tune follow-up

The PP-OCRv5 mobile detector was fine-tuned for 5 epochs on 997 public-train images, with the 176-image gate held out. The training and export were run with Paddle GPU 3.5 on the RTX 4050. The local artifacts are under the ignored `ocr-spike/` directory on drive D and are not app/runtime changes.

Verified fine-tuned detector gate at IoU 0.5:

| `box_thresh` | Precision | Recall | F1 |
| ---: | ---: | ---: | ---: |
| 0.30 | **76.44%** | **92.06%** | **83.52%** |

This is a clear detector improvement over the baseline F1 of 67.92%, so detector fine-tuning is a **GO for the isolated detector experiment**. It is not a GO for app integration: matched-box recognition, crop/order/merge behavior, license review, and Android runtime parity remain open.

### Detector-to-recognizer gate

Using the fine-tuned detector at `box_thresh=0.30`, PaddleOCR-style perspective crops, four-pixel padding, and the validated ONNX Rec64 decoder:

- Detector matches: `5,670 / 6,159` ground-truth boxes; detector F1 `83.52%`.
- Recognition on IoU-matched detector boxes: CER `26.84%`, exact match `74.36%`.
- By reference length: `<=25` characters gives CER `3.91%` / exact `83.23%`; `26–40` gives CER `9.30%` / exact `38.43%`; `>40` gives CER `76.74%` / exact `0%`.
- A ground-truth-box crop sanity check with the same recognizer path gives exact match `85.68%` on the unfiltered gate; long labels are included.
- A prototype overlapping-window chunker reduces `>40` CER from `77.12%` to `15.80%` on ground-truth crops and to `17.20%` on matched detector crops, but exact match remains `0%` on detector crops because chunk-boundary merge is not reliable yet.

The sanity check confirms the ONNX recognizer path is loadable and decodes. The end-to-end result is not an acceptance result: the gate includes 482 long labels over 40 characters (216 over 64), while the current ONNX graph has 40 output timesteps. Four-pixel padding materially helps, but predicted-box geometry and long-line handling remain open. The reproducible evaluator is [`evaluate_detector_recognizer_gate.py`](../../scripts/ocr/evaluate_detector_recognizer_gate.py).

### Wide recognizer follow-up

The first wide trials exposed two separate issues. The recognizer configuration had an NRTR `max_text_length=64`, which rejected `895/2,126` long-manifest rows. More importantly, `PPLCNetV3` hard-coded `adaptive_avg_pool2d(..., [1,40])` while training, so a `3x48x640` input still produced only 40 CTC timesteps and `CTCLoss=0` for long labels.

A local research-source patch adds `wide_rec=true` to bypass that fixed training pool and use the same `[3,2]` average pool as inference. With `max_text_length=96`, 1,613 labels of length 41-79, and five epochs:

- Exported output shape: `[1,80,178]`.
- Ground-truth long slice (482 boxes): CER `18.85%`, exact `45.44%`.
- Fine-tuned-detector matched long slice (460 boxes): CER `19.66%`, exact `40.43%`.

This is a **GO for an isolated long-line specialist**, not a replacement recognizer. On the full detector gate, the long-only model regresses short text: overall CER `23.98%`, exact `11.66%`; the `<=25` group is CER `27.67%`, exact `9.13%`. Keep the standard Rec64 model for normal lines and do not integrate routing into the app until an aspect-ratio routing or mixed-data experiment proves short-line retention. The wide artifacts remain local under `ocr-spike/`.

An isolated aspect-ratio router was then evaluated with the wide specialist as the primary recognizer and the validated Rec64 ONNX model as fallback. At crop width/height threshold `10.0`, with four-pixel padding and detector `box_thresh=0.30`, the full gate reached CER `9.35%` / exact `77.23%` on 5,670 matched boxes:

- `<=25`: CER `3.81%`, exact `83.65%`.
- `26-40`: CER `11.51%`, exact `22.01%`.
- `>40`: CER `19.64%`, exact `40.43%`.

This is the best isolated pipeline result so far and a **GO for further routing validation**, not app integration. The evaluator now supports `--fallback-onnx` and `--wide-aspect-ratio`; the reproducible result is `ocr-spike/detector-recognizer-routing-10-full.json`.

### Wide ONNX conversion

The fixed wide specialist was re-exported with Paddle 3.0 and converted with Paddle2ONNX 2.1.0 to `ocr-spike/onnx-wide-long-fixed/vaipe_rec64_wide.onnx`:

- Input: dynamic `[N,3,48,W]`; tested at `[1,3,48,640]`.
- Output: `[N,80,178]`.
- ONNX Runtime CPU output: finite and loadable.
- Paddle-to-ONNX parity on the same random tensor: max absolute difference `3.22e-6`, mean absolute difference `2.25e-8`.
- CPU detector-matched long slice: CER `19.62%`, exact `40.43%`, matching the Paddle result within measurement noise.
- CPU full routing gate: CER `9.34%`, exact `77.23%`, with detector F1 `83.52%`.

This proves the wide specialist can be executed as an ONNX artifact on CPU. It is still not an Android acceptance result: the Android delegate, preprocessing implementation, latency, memory, and package integration have not been tested.

## Required next work

1. Validate the aspect-ratio router on held-out/real Android crops and compare CPU/Android preprocessing; do not silently truncate `>40` characters.
2. Re-run the corrected threshold sweep and retune unclip/crop padding jointly on the `<=40` acceptance slice.
3. Add Android runtime parity and packaging checks before any app integration.
4. Keep ML Kit as the production fallback until all gates pass.

## Repository impact

- No MediCare app/API/UI/Gradle changes were made.
- No OCR feature flag was enabled.
- Research data and generated model artifacts remain local-only under ignored `ocr-spike/`; no app artifact was added.
