# OCR inference artifacts

These files are recognition-only ONNX artifacts. The Android integration must provide detector-generated line crops and use the same preprocessing as the spike.

## Files

- `vaipe_rec64.onnx`: standard recognizer, input `[1,3,48,320]`.
- `vaipe_rec64_wide.onnx`: long-line recognizer, input `[1,3,48,640]` and output `[1,80,178]`.
- `vaipe_vietnamese_dict.txt`: CTC dictionary used by both models.

## Routing prototype

Use `vaipe_rec64_wide.onnx` when `crop_width / crop_height >= 10`; otherwise use `vaipe_rec64.onnx`.

Preprocessing contract:

- crop with four-pixel replicated padding;
- resize to height 48 and preserve aspect ratio, padding the remaining width with replicated pixels;
- normalize `float32 / 255`, then `(x - 0.5) / 0.5`;
- keep the same BGR channel order used by the evaluator;
- decode with CTC using `vaipe_vietnamese_dict.txt` and the space character.

Validation is offline only. Android latency, memory, delegate behavior, and app integration remain to be tested.
