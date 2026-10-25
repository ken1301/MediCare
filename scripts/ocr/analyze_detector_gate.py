#!/usr/bin/env python3
"""Analyze detector false positives/negatives on the isolated VAIPe gate set."""

from __future__ import annotations

import argparse
import json
from collections import Counter, defaultdict
from pathlib import Path

import cv2
import numpy as np


def as_box(value):
    points = value.tolist() if hasattr(value, "tolist") else value
    if not isinstance(points, list) or len(points) < 4:
        return None
    xs = [float(point[0]) for point in points]
    ys = [float(point[1]) for point in points]
    return [min(xs), min(ys), max(xs), max(ys)]


def as_dict(page):
    if isinstance(page, dict):
        return page
    value = getattr(page, "json", None)
    if callable(value):
        value = value()
    return json.loads(value) if isinstance(value, str) else value


def iou(left, right):
    x1 = max(left[0], right[0])
    y1 = max(left[1], right[1])
    x2 = min(left[2], right[2])
    y2 = min(left[3], right[3])
    intersection = max(0.0, x2 - x1) * max(0.0, y2 - y1)
    left_area = max(0.0, left[2] - left[0]) * max(0.0, left[3] - left[1])
    right_area = max(0.0, right[2] - right[0]) * max(0.0, right[3] - right[1])
    denominator = left_area + right_area - intersection
    return intersection / denominator if denominator else 0.0


def summarize(records):
    ground_truth = sum(item["gt"] for item in records)
    predicted = sum(item["pred"] for item in records)
    true_positive = sum(item["tp"] for item in records)
    false_positive = sum(item["fp"] for item in records)
    false_negative = sum(item["fn"] for item in records)
    return {
        "images": len(records),
        "gt": ground_truth,
        "pred": predicted,
        "tp": true_positive,
        "fp": false_positive,
        "fn": false_negative,
        "precision": true_positive / (true_positive + false_positive)
        if true_positive + false_positive
        else 0,
        "recall": true_positive / (true_positive + false_negative)
        if true_positive + false_negative
        else 0,
        "f1": 2 * true_positive / (2 * true_positive + false_positive + false_negative)
        if 2 * true_positive + false_positive + false_negative
        else 0,
    }


def grouped(records, key):
    groups = defaultdict(list)
    for record in records:
        groups[key(record)].append(record)
    return {name: summarize(items) for name, items in groups.items()}


class JitDetector:
    """Run a Paddle JIT DB detector without requiring PaddleX/PaddleOCR wheel."""

    def __init__(self, model_dir, paddleocr_src, limit_side_len, thresh, box_thresh, unclip_ratio):
        import sys

        sys.path.insert(0, str(paddleocr_src.resolve()))
        import paddle
        from ppocr.postprocess import DBPostProcess

        self.paddle = paddle
        self.model = paddle.jit.load(str(model_dir.resolve() / "inference"))
        self.model.eval()
        self.limit_side_len = limit_side_len
        self.postprocess = DBPostProcess(
            thresh=thresh,
            box_thresh=box_thresh,
            max_candidates=1000,
            unclip_ratio=unclip_ratio,
        )

    def predict(self, image):
        src_h, src_w = image.shape[:2]
        ratio = 1.0
        if max(src_h, src_w) > self.limit_side_len:
            ratio = float(self.limit_side_len) / max(src_h, src_w)
        resize_h = max(int(round(src_h * ratio / 32) * 32), 32)
        resize_w = max(int(round(src_w * ratio / 32) * 32), 32)
        # TextDetector receives OpenCV BGR images and normalizes them without
        # a channel swap, matching PaddleOCR's predict_det.py path.
        resized = cv2.resize(image, (resize_w, resize_h))
        normalized = resized.astype("float32") / np.float32(255.0)
        normalized = (
            normalized - np.asarray([0.485, 0.456, 0.406], dtype="float32")
        ) / np.asarray([0.229, 0.224, 0.225], dtype="float32")
        tensor = self.paddle.to_tensor(normalized.transpose(2, 0, 1)[None, ...])
        with self.paddle.no_grad():
            output = self.model(tensor)
        if isinstance(output, (list, tuple)):
            output = output[0]
        result = self.postprocess(
            {"maps": output},
            [[src_h, src_w, resize_h / src_h, resize_w / src_w]],
        )[0]
        return result.get("points", [])


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--research-root", required=True, type=Path)
    parser.add_argument("--crop-root", required=True, type=Path)
    parser.add_argument("--output", required=True, type=Path)
    parser.add_argument("--iou", type=float, default=0.5)
    parser.add_argument("--thresh", type=float, default=0.12)
    parser.add_argument("--box-thresh", type=float, default=0.20)
    parser.add_argument("--unclip-ratio", type=float, default=2.0)
    parser.add_argument("--model-dir", type=Path)
    parser.add_argument("--jit-dir", type=Path)
    parser.add_argument("--paddleocr-src", type=Path)
    args = parser.parse_args()

    external = args.research_root / "dataset/external/vaipe-p/public_train"
    manifest = args.crop_root / "paddleocr/rec_gt_test.txt"
    rows = []
    for raw in manifest.read_bytes().splitlines():
        parts = raw.decode("utf-8").split("\t", 1)
        if len(parts) == 2:
            rows.append(parts)
    stems = sorted({Path(relative).stem.rsplit("_", 1)[0] for relative, _ in rows})

    if args.jit_dir:
        if not args.paddleocr_src:
            parser.error("--paddleocr-src is required with --jit-dir")
        detector = JitDetector(
            args.jit_dir,
            args.paddleocr_src,
            1536,
            args.thresh,
            args.box_thresh,
            args.unclip_ratio,
        )
    else:
        from paddleocr import TextDetection

        detector_args = {
            "device": "cpu",
            "limit_side_len": 1536,
            "thresh": args.thresh,
            "box_thresh": args.box_thresh,
            "unclip_ratio": args.unclip_ratio,
            "model_name": "PP-OCRv5_mobile_det",
        }
        if args.model_dir:
            detector_args["model_dir"] = str(args.model_dir.resolve())
        detector = TextDetection(**detector_args)
    records = []
    false_negative_sizes = Counter()
    false_positive_sizes = Counter()
    false_negative_labels = Counter()

    for stem in stems:
        image_path = external / "image" / f"{stem}.png"
        label_path = external / "label" / f"{stem}.json"
        image = cv2.imread(str(image_path), cv2.IMREAD_COLOR)
        height, width = image.shape[:2]
        ground_truth = []
        for item in json.loads(label_path.read_text(encoding="utf-8")):
            box = item.get("box")
            if box and len(box) == 4:
                ground_truth.append({"box": [float(value) for value in box], "label": item.get("label", "other")})

        predicted = []
        if args.jit_dir:
            polygons = detector.predict(image)
            for polygon in polygons:
                box = as_box(polygon)
                if box:
                    predicted.append(box)
        else:
            for page in detector.predict(str(image_path)):
                for polygon in as_dict(page).get("dt_polys", []):
                    box = as_box(polygon)
                    if box:
                        predicted.append(box)

        candidates = []
        for ground_index, ground in enumerate(ground_truth):
            for predicted_index, prediction in enumerate(predicted):
                candidates.append((iou(ground["box"], prediction), ground_index, predicted_index))
        candidates.sort(reverse=True)
        matched_ground = set()
        matched_predicted = set()
        true_positives = []
        for score, ground_index, predicted_index in candidates:
            if score < args.iou or ground_index in matched_ground or predicted_index in matched_predicted:
                continue
            matched_ground.add(ground_index)
            matched_predicted.add(predicted_index)
            true_positives.append((ground_index, predicted_index, score))

        false_negatives = [item for index, item in enumerate(ground_truth) if index not in matched_ground]
        false_positives = [item for index, item in enumerate(predicted) if index not in matched_predicted]
        for item in false_negatives:
            box = item["box"]
            min_dimension = min(box[2] - box[0], box[3] - box[1])
            false_negative_sizes["<12" if min_dimension < 12 else "12-20" if min_dimension < 20 else ">=20"] += 1
            false_negative_labels[item["label"]] += 1
        for box in false_positives:
            min_dimension = min(box[2] - box[0], box[3] - box[1])
            false_positive_sizes["<12" if min_dimension < 12 else "12-20" if min_dimension < 20 else ">=20"] += 1

        records.append(
            {
                "image": stem,
                "width": width,
                "height": height,
                "gt": len(ground_truth),
                "pred": len(predicted),
                "tp": len(true_positives),
                "fp": len(false_positives),
                "fn": len(false_negatives),
                "gt_count": "<=25" if len(ground_truth) <= 25 else "26-40" if len(ground_truth) <= 40 else ">40",
                "orientation": "portrait" if height > width else "landscape_or_square",
            }
        )

    result = {
        "config": {
            "model": "PP-OCRv5_mobile_det",
            "backend": "paddle_jit" if args.jit_dir else "paddlex",
            "thresh": args.thresh,
            "box_thresh": args.box_thresh,
            "unclip_ratio": args.unclip_ratio,
            "iou": args.iou,
        },
        "images": len(records),
        "aggregate": summarize(records),
        "by_gt_count": grouped(records, lambda item: item["gt_count"]),
        "by_orientation": grouped(records, lambda item: item["orientation"]),
        "false_negative_by_min_dimension": dict(false_negative_sizes),
        "false_positive_by_min_dimension": dict(false_positive_sizes),
        "false_negative_by_label": dict(false_negative_labels),
        "top_fn_images": sorted(records, key=lambda item: (item["fn"], item["fp"]), reverse=True)[:20],
        "top_fp_images": sorted(records, key=lambda item: (item["fp"], item["fn"]), reverse=True)[:20],
    }
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(result, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps(result["aggregate"], ensure_ascii=False))


if __name__ == "__main__":
    main()
