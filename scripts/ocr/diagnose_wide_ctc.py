#!/usr/bin/env python3
"""Inspect one wide recognizer batch before spending time on training."""

import sys
from pathlib import Path

import paddle
import yaml


PADDLEOCR_SRC = Path(r"D:/HocTap/Projects/NCKH-Medicare/runtime/PaddleOCR-src")
CONFIG = Path(r"D:/HocTap/Projects/MediCare/scripts/ocr/recognizer_wide_corrected.yml")

sys.path.insert(0, str(PADDLEOCR_SRC))

from ppocr.data import build_dataloader  # noqa: E402
from ppocr.losses import build_loss  # noqa: E402
from ppocr.metrics import build_metric  # noqa: E402
from ppocr.modeling.architectures import build_model  # noqa: E402
from ppocr.postprocess import build_post_process  # noqa: E402
from ppocr.utils.logging import get_logger  # noqa: E402
from ppocr.utils.save_load import load_model  # noqa: E402


def main():
    config = yaml.safe_load(CONFIG.read_text(encoding="utf-8"))
    logger = get_logger()
    paddle.set_device("gpu")

    post_process = build_post_process(config["PostProcess"], config["Global"])
    char_num = len(post_process.character)
    config["Architecture"]["Head"]["out_channels_list"] = {
        "CTCLabelDecode": char_num,
        "NRTRLabelDecode": char_num + 3,
    }

    loader = build_dataloader(config, "Train", "gpu", logger)
    model = build_model(config["Architecture"])
    load_model(config, model, model_type="rec")
    loss_func = build_loss(config["Loss"])
    model.train()

    batch = next(iter(loader))
    images = batch[0]
    predicts = model(images, data=batch[1:])
    ctc = predicts["ctc"]
    gtc = predicts["gtc"]
    print({
        "batch_shapes": [list(x.shape) for x in batch if hasattr(x, "shape")],
        "batch_dtypes": [str(x.dtype) for x in batch if hasattr(x, "dtype")],
        "gtc_shape": list(gtc.shape),
    })
    losses = loss_func(predicts, batch)
    if isinstance(ctc, (list, tuple)):
        ctc_shapes = [list(x.shape) for x in ctc]
    else:
        ctc_shapes = [list(ctc.shape)]

    lengths = batch[3].numpy().tolist()
    labels = batch[1].numpy()
    print({
        "images": list(images.shape),
        "ctc_shapes": ctc_shapes,
        "label_shape": list(labels.shape),
        "label_lengths": lengths,
        "max_label_length": max(lengths),
        "ctc_loss": float(losses["CTCLoss"]),
        "nrtr_loss": float(losses["NRTRLoss"]),
        "total_loss": float(losses["loss"]),
    })


if __name__ == "__main__":
    main()
