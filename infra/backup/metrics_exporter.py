#!/usr/bin/env python3
"""Expose bounded backup freshness metrics from a local status file."""

from __future__ import annotations

import os
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path


STATUS_FILE = Path(os.environ.get("BACKUP_STATUS_FILE", "/var/lib/medicare-backup/status.env"))
LISTEN_HOST = os.environ.get("BACKUP_METRICS_HOST", "0.0.0.0")
LISTEN_PORT = int(os.environ.get("BACKUP_METRICS_PORT", "9108"))
COMPONENT = "postgresql_media"


def read_status() -> dict[str, str]:
    values: dict[str, str] = {}
    try:
        for raw_line in STATUS_FILE.read_text(encoding="utf-8").splitlines():
            key, separator, value = raw_line.partition("=")
            if separator and key in {"last_success_timestamp_seconds", "last_attempt_timestamp_seconds", "last_secondary_success_timestamp_seconds", "secondary_required"}:
                try:
                    float(value)
                except ValueError:
                    continue
                values[key] = value
    except (OSError, UnicodeError):
        pass
    return values


def render_metrics() -> bytes:
    values = read_status()
    success = float(values.get("last_success_timestamp_seconds", "0"))
    attempt = float(values.get("last_attempt_timestamp_seconds", "0"))
    secondary_success = float(values.get("last_secondary_success_timestamp_seconds", "0"))
    secondary_required = 1 if float(values.get("secondary_required", "0")) >= 1 else 0
    secondary_age = max(0.0, time.time() - secondary_success) if secondary_success > 0 else 0.0
    secondary_available = 1 if secondary_success > 0 else 0
    age = max(0.0, time.time() - success) if success > 0 else 0.0
    available = 1 if success > 0 else 0
    body = "\n".join(
        (
            "# HELP medicare_backup_last_success_timestamp_seconds Unix timestamp of the last successful encrypted backup.",
            "# TYPE medicare_backup_last_success_timestamp_seconds gauge",
            f'medicare_backup_last_success_timestamp_seconds{{component="{COMPONENT}"}} {success:.3f}',
            "# HELP medicare_backup_last_attempt_timestamp_seconds Unix timestamp of the last backup attempt.",
            "# TYPE medicare_backup_last_attempt_timestamp_seconds gauge",
            f'medicare_backup_last_attempt_timestamp_seconds{{component="{COMPONENT}"}} {attempt:.3f}',
            "# HELP medicare_backup_age_seconds Seconds since the last successful encrypted backup.",
            "# TYPE medicare_backup_age_seconds gauge",
            f'medicare_backup_age_seconds{{component="{COMPONENT}"}} {age:.3f}',
            "# HELP medicare_backup_available Whether a successful backup has been recorded.",
            "# TYPE medicare_backup_available gauge",
            f'medicare_backup_available{{component="{COMPONENT}"}} {available}',
            "",
            "# HELP medicare_backup_secondary_success_timestamp_seconds Unix timestamp of the last successful secondary backup copy.",
            "# TYPE medicare_backup_secondary_success_timestamp_seconds gauge",
            f'medicare_backup_secondary_success_timestamp_seconds{{component="{COMPONENT}"}} {secondary_success:.3f}',
            "# HELP medicare_backup_secondary_age_seconds Seconds since the last successful secondary backup copy.",
            "# TYPE medicare_backup_secondary_age_seconds gauge",
            f'medicare_backup_secondary_age_seconds{{component="{COMPONENT}"}} {secondary_age:.3f}',
            "# HELP medicare_backup_secondary_available Whether a successful secondary copy has been recorded.",
            "# TYPE medicare_backup_secondary_available gauge",
            f'medicare_backup_secondary_available{{component="{COMPONENT}"}} {secondary_available}',
            "# HELP medicare_backup_secondary_required Whether the deployment requires a secondary copy.",
            "# TYPE medicare_backup_secondary_required gauge",
            f'medicare_backup_secondary_required{{component="{COMPONENT}"}} {secondary_required}',
        )
    )
    return body.encode("utf-8")


class MetricsHandler(BaseHTTPRequestHandler):
    def do_GET(self) -> None:  # noqa: N802 - stdlib handler API
        if self.path != "/metrics":
            self.send_error(404)
            return
        payload = render_metrics()
        self.send_response(200)
        self.send_header("Content-Type", "text/plain; version=0.0.4; charset=utf-8")
        self.send_header("Content-Length", str(len(payload)))
        self.end_headers()
        self.wfile.write(payload)

    def log_message(self, _format: str, *_args: object) -> None:
        return


if __name__ == "__main__":
    ThreadingHTTPServer((LISTEN_HOST, LISTEN_PORT), MetricsHandler).serve_forever()
