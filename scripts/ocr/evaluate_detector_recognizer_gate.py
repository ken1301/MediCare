#!/usr/bin/env python3
"""Evaluate fine-tuned detector boxes with the isolated ONNX recognizer."""

from __future__ import annotations

import argparse
import json
import sys
from pathlib import Path

import cv2
import numpy as np

from analyze_detector_gate import JitDetector, as_box, iou


def levenshtein(left, right):
    previous = list(range(len(right) + 1))
    for left_index, left_char in enumerate(left, 1):
        current = [left_index]
        for right_index, right_char in enumerate(right, 1):
            current.append(
                min(
                    current[-1] + 1,
                    previous[right_index] + 1,
                    previous[right_index - 1] + (left_char != right_char),
                )
            )
        previous = current
    return previous[-1]


def normalize(text):
    return " ".join(str(text or "").replace("\r", " ").split()).lower()


def crop_quad(image, points, padding):
    points = np.asarray(points, dtype="float32")
    rect = np.zeros((4, 2), dtype="float32")
    sums = points.sum(axis=1)
    rect[0] = points[np.argmin(sums)]
    rect[2] = points[np.argmax(sums)]
    remaining = np.delete(points, (np.argmin(sums), np.argmax(sums)), axis=0)
    differences = np.diff(remaining, axis=1)
    rect[1] = remaining[np.argmin(differences)]
    rect[3] = remaining[np.argmax(differences)]
    points = rect
    points[:, 0] = np.clip(points[:, 0], 0, image.shape[1] - 1)
    points[:, 1] = np.clip(points[:, 1], 0, image.shape[0] - 1)
    width = max(int(np.linalg.norm(points[0] - points[1])), int(np.linalg.norm(points[2] - points[3])))
    height = max(int(np.linalg.norm(points[0] - points[3])), int(np.linalg.norm(points[1] - points[2])))
    width = max(width, 1)
    height = max(height, 1)
    target = np.float32([[0, 0], [width, 0], [width, height], [0, height]])
    transform = cv2.getPerspectiveTransform(points, target)
    crop = cv2.warpPerspective(
        image,
        transform,
        (width, height),
        borderMode=cv2.BORDER_REPLICATE,
        flags=cv2.INTER_CUBIC,
    )
    if crop.shape[0] / max(crop.shape[1], 1) >= 1.5:
        crop = np.rot90(crop)
    # The recognizer training crops were generated with four source-pixel
    # padding on every side; keep that preprocessing contract for this gate.
    return cv2.copyMakeBorder(crop, padding, padding, padding, padding, cv2.BORDER_REPLICATE)


class OnnxRecognizer:
    def __init__(self, model_path, dictionary_path, paddleocr_src, input_width=320):
        import onnxruntime as ort

        sys.path.insert(0, str(paddleocr_src.resolve()))
        from ppocr.postprocess import CTCLabelDecode

        self.session = ort.InferenceSession(str(model_path), providers=["CPUExecutionProvider"])
        self.input_name = self.session.get_inputs()[0].name
        # The research recognizer was trained with use_space_char=true. The
        # dictionary file already contains its leading blank entry, so the
        # extra space added by PaddleOCR yields the model's 178 CTC classes.
        self.decoder = CTCLabelDecode(
            character_dict_path=str(dictionary_path), use_space_char=True
        )
        self.input_width = input_width

    def preprocess(self, crop):
        image_height, image_width = crop.shape[:2]
        resized_width = min(self.input_width, int(np.ceil(48 * image_width / max(image_height, 1))))
        resized_width = max(resized_width, 1)
        resized = cv2.resize(crop, (resized_width, 48), interpolation=cv2.INTER_LINEAR)
        normalized = resized.astype("float32") / np.float32(255.0)
        normalized = (normalized - np.float32(0.5)) / np.float32(0.5)
        result = np.zeros((3, 48, self.input_width), dtype="float32")
        result[:, :, :resized_width] = normalized.transpose(2, 0, 1)
        return result

    def predict(self, crops, batch_size=64):
        predictions = []
        for start in range(0, len(crops), batch_size):
            batch = np.stack([self.preprocess(crop) for crop in crops[start : start + batch_size]])
            output = self.session.run(None, {self.input_name: batch})[0]
            decoded = self.decoder(output)
            predictions.extend(item[0] for item in decoded)
        return predictions


class PaddleJitRecognizer:
    def __init__(self, model_dir, dictionary_path, paddleocr_src, input_width):
        import paddle

        sys.path.insert(0, str(paddleocr_src.resolve()))
        from ppocr.postprocess import CTCLabelDecode

        self.paddle = paddle
        self.model = paddle.jit.load(str(model_dir.resolve() / "inference"))
        self.model.eval()
        self.decoder = CTCLabelDecode(
            character_dict_path=str(dictionary_path), use_space_char=True
        )
        self.input_width = input_width

    def preprocess(self, crop):
        image_height, image_width = crop.shape[:2]
        resized_width = min(self.input_width, int(np.ceil(48 * image_width / max(image_height, 1))))
        resized_width = max(resized_width, 1)
        resized = cv2.resize(crop, (resized_width, 48), interpolation=cv2.INTER_LINEAR)
        normalized = resized.astype("float32") / np.float32(255.0)
        normalized = (normalized - np.float32(0.5)) / np.float32(0.5)
        result = np.zeros((3, 48, self.input_width), dtype="float32")
        result[:, :, :resized_width] = normalized.transpose(2, 0, 1)
        return result

    def predict(self, crops, batch_size=32):
        predictions = []
        with self.paddle.no_grad():
            for start in range(0, len(crops), batch_size):
                batch = np.stack([self.preprocess(crop) for crop in crops[start : start + batch_size]])
                output = self.model(self.paddle.to_tensor(batch))
                decoded = self.decoder(output)
                predictions.extend(item[0] for item in decoded)
        return predictions


def merge_chunk_predictions(predictions):
    merged = predictions[0] if predictions else ""
    for right in predictions[1:]:
        overlap = 0
        for size in range(min(32, len(merged), len(right)), 1, -1):
            if merged[-size:] == right[:size]:
                overlap = size
                break
        merged += right[overlap:]
    return merged


def expand_long_crops(crops, enabled):
    expanded = []
    groups = []
    for crop in crops:
        if not enabled or crop.shape[1] <= crop.shape[0] * 6:
            groups.append([len(expanded)])
            expanded.append(crop)
            continue
        window = max(int(crop.shape[0] * 6), 1)
        step = max(int(window * 0.8), 1)
        indices = []
        start = 0
        while start < crop.shape[1]:
            end = min(start + window, crop.shape[1])
            indices.append(len(expanded))
            expanded.append(crop[:, start:end])
            if end == crop.shape[1]:
                break
            start += step
        groups.append(indices)
    return expanded, groups


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--research-root", required=True, type=Path)
    parser.add_argument("--crop-root", required=True, type=Path)
    parser.add_argument("--jit-dir", required=True, type=Path)
    parser.add_argument("--paddleocr-src", required=True, type=Path)
    recognizer_group = parser.add_mutually_exclusive_group(required=True)
    recognizer_group.add_argument("--recognizer-onnx", type=Path)
    recognizer_group.add_argument("--recognizer-jit", type=Path)
    parser.add_argument(
        "--fallback-onnx",
        type=Path,
        help="Use the ONNX recognizer for crops below --wide-aspect-ratio.",
    )
    parser.add_argument(
        "--wide-aspect-ratio",
        type=float,
        default=8.0,
        help="Route crops with width/height at or above this ratio to the primary recognizer.",
    )
    parser.add_argument(
        "--recognizer-width",
        type=int,
        default=320,
        help="Input width for the primary ONNX recognizer.",
    )
    parser.add_argument("--dictionary", required=True, type=Path)
    parser.add_argument("--output", required=True, type=Path)
    parser.add_argument("--iou", type=float, default=0.5)
    parser.add_argument("--thresh", type=float, default=0.12)
    parser.add_argument("--box-thresh", type=float, default=0.30)
    parser.add_argument("--unclip-ratio", type=float, default=2.0)
    parser.add_argument("--ground-truth-boxes", action="store_true")
    parser.add_argument("--padding", type=int, default=4)
    parser.add_argument("--chunk-long-lines", action="store_true")
    parser.add_argument("--min-reference-length", type=int)
    parser.add_argument("--max-reference-length", type=int)
    args = parser.parse_args()

    manifest = args.crop_root / "paddleocr/rec_gt_test.txt"
    stems = sorted(
        {
            Path(line.decode("utf-8").split("\t", 1)[0]).stem.rsplit("_", 1)[0]
            for line in manifest.read_bytes().splitlines()
            if b"\t" in line
        }
    )
    detector = None
    if not args.ground_truth_boxes:
        detector = JitDetector(
            args.jit_dir,
            args.paddleocr_src,
            1536,
            args.thresh,
            args.box_thresh,
            args.unclip_ratio,
        )
    if args.recognizer_jit:
        recognizer = PaddleJitRecognizer(
            args.recognizer_jit, args.dictionary, args.paddleocr_src, 640
        )
    else:
        recognizer = OnnxRecognizer(
            args.recognizer_onnx,
            args.dictionary,
            args.paddleocr_src,
            args.recognizer_width,
        )
    fallback_recognizer = (
        OnnxRecognizer(args.fallback_onnx, args.dictionary, args.paddleocr_src, 320)
        if args.fallback_onnx
        else None
    )

    matches = []
    detector_totals = {"gt": 0, "pred": 0, "tp": 0, "fp": 0, "fn": 0}
    records = []
    for stem in stems:
        image_path = args.research_root / "dataset/external/vaipe-p/public_train/image" / f"{stem}.png"
        label_path = args.research_root / "dataset/external/vaipe-p/public_train/label" / f"{stem}.json"
        image = cv2.imread(str(image_path), cv2.IMREAD_COLOR)
        ground_truth = json.loads(label_path.read_text(encoding="utf-8"))
        ground_truth = [
            {"box": [float(value) for value in item["box"]], "text": item.get("text", "")}
            for item in ground_truth
            if item.get("box") and len(item["box"]) == 4
        ]
        if args.ground_truth_boxes:
            points = [
                np.float32(
                    [[item["box"][0], item["box"][1]], [item["box"][2], item["box"][1]],
                     [item["box"][2], item["box"][3]], [item["box"][0], item["box"][3]]]
                )
                for item in ground_truth
            ]
        else:
            points = detector.predict(image)
        predicted = [{"points": np.asarray(point, dtype="float32"), "box": as_box(point)} for point in points]
        predicted = [item for item in predicted if item["box"]]
        candidates = sorted(
            (iou(gt["box"], pred["box"],), gt_index, pred_index)
            for gt_index, gt in enumerate(ground_truth)
            for pred_index, pred in enumerate(predicted)
        )[::-1]
        matched_ground = set()
        matched_predicted = set()
        image_matches = []
        for score, gt_index, pred_index in candidates:
            if score < args.iou or gt_index in matched_ground or pred_index in matched_predicted:
                continue
            matched_ground.add(gt_index)
            matched_predicted.add(pred_index)
            image_matches.append((ground_truth[gt_index], predicted[pred_index], score))
        matches.extend((image_path, item) for item in image_matches)
        detector_totals["gt"] += len(ground_truth)
        detector_totals["pred"] += len(predicted)
        detector_totals["tp"] += len(image_matches)
        detector_totals["fp"] += len(predicted) - len(image_matches)
        detector_totals["fn"] += len(ground_truth) - len(image_matches)
        records.append({"image": stem, "gt": len(ground_truth), "pred": len(predicted), "matched": len(image_matches)})

    if args.min_reference_length is not None:
        matches = [item for item in matches if len(normalize(item[1][0]["text"])) >= args.min_reference_length]
    if args.max_reference_length is not None:
        matches = [item for item in matches if len(normalize(item[1][0]["text"])) <= args.max_reference_length]

    crops = [
        crop_quad(
            cv2.imread(str(image_path), cv2.IMREAD_COLOR), item[1]["points"], args.padding
        )
        for image_path, item in matches
    ]
    expanded_crops, crop_groups = expand_long_crops(crops, args.chunk_long_lines)
    if fallback_recognizer is None:
        expanded_hypotheses = recognizer.predict(expanded_crops)
    else:
        primary_indices = [
            index
            for index, crop in enumerate(expanded_crops)
            if crop.shape[1] / max(crop.shape[0], 1) >= args.wide_aspect_ratio
        ]
        fallback_indices = [
            index for index in range(len(expanded_crops)) if index not in set(primary_indices)
        ]
        expanded_hypotheses = [""] * len(expanded_crops)
        for indices, model in (
            (primary_indices, recognizer),
            (fallback_indices, fallback_recognizer),
        ):
            if indices:
                predictions = model.predict([expanded_crops[index] for index in indices])
                for index, prediction in zip(indices, predictions):
                    expanded_hypotheses[index] = prediction
    hypotheses = [
        merge_chunk_predictions([expanded_hypotheses[index] for index in group])
        for group in crop_groups
    ]
    char_errors = 0
    chars = 0
    exact = 0
    groups = {
        "<=25": {"count": 0, "char_errors": 0, "chars": 0, "exact": 0},
        "26-40": {"count": 0, "char_errors": 0, "chars": 0, "exact": 0},
        ">40": {"count": 0, "char_errors": 0, "chars": 0, "exact": 0},
    }
    for (_, (ground, _, _)), hypothesis in zip(matches, hypotheses):
        reference = normalize(ground["text"])
        hypothesis = normalize(hypothesis)
        errors = levenshtein(reference, hypothesis)
        char_errors += errors
        chars += len(reference)
        exact += int(reference == hypothesis)
        group = "<=25" if len(reference) <= 25 else "26-40" if len(reference) <= 40 else ">40"
        groups[group]["count"] += 1
        groups[group]["char_errors"] += errors
        groups[group]["chars"] += len(reference)
        groups[group]["exact"] += int(reference == hypothesis)
    for group in groups.values():
        group["cer"] = group["char_errors"] / group["chars"] if group["chars"] else 0
        group["exact_match"] = group["exact"] / group["count"] if group["count"] else 0
    aggregate = {
        **detector_totals,
        "precision": detector_totals["tp"] / (detector_totals["tp"] + detector_totals["fp"]),
        "recall": detector_totals["tp"] / (detector_totals["tp"] + detector_totals["fn"]),
        "f1": 2 * detector_totals["tp"] / (2 * detector_totals["tp"] + detector_totals["fp"] + detector_totals["fn"]),
    }
    result = {
        "images": len(records),
        "detector": aggregate,
        "recognition_on_iou_matched_boxes": {
            "count": len(matches),
            "cer": char_errors / chars if chars else 0,
            "exact_match": exact / len(matches) if matches else 0,
            "by_length": groups,
        },
        "config": {
            "iou": args.iou,
            "thresh": args.thresh,
            "box_thresh": args.box_thresh,
            "unclip_ratio": args.unclip_ratio,
            "padding": args.padding,
            "chunk_long_lines": args.chunk_long_lines,
            "fallback_onnx": str(args.fallback_onnx) if args.fallback_onnx else None,
            "wide_aspect_ratio": args.wide_aspect_ratio if args.fallback_onnx else None,
            "min_reference_length": args.min_reference_length,
            "max_reference_length": args.max_reference_length,
        },
    }
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(result, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps(result, ensure_ascii=False))


if __name__ == "__main__":
    main()
