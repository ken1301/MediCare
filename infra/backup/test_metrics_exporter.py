import tempfile
import time
import unittest
from pathlib import Path

import metrics_exporter


class MetricsExporterTest(unittest.TestCase):
    def test_missing_status_is_not_reported_as_available(self):
        with tempfile.TemporaryDirectory() as directory:
            metrics_exporter.STATUS_FILE = Path(directory) / "status.env"
            body = metrics_exporter.render_metrics().decode("utf-8")

        self.assertIn('medicare_backup_available{component="postgresql_media"} 0', body)
        self.assertIn('medicare_backup_secondary_available{component="postgresql_media"} 0', body)
        self.assertIn('medicare_backup_last_success_timestamp_seconds{component="postgresql_media"} 0.000', body)

    def test_valid_status_reports_attempt_success_and_freshness(self):
        with tempfile.TemporaryDirectory() as directory:
            status_file = Path(directory) / "status.env"
            status_file.write_text(
                "last_attempt_timestamp_seconds=200\n"
                "last_success_timestamp_seconds=190\n"
                "last_secondary_success_timestamp_seconds=180\n"
                "secondary_required=1\n",
                encoding="utf-8",
            )
            metrics_exporter.STATUS_FILE = status_file
            before = time.time() - 190
            body = metrics_exporter.render_metrics().decode("utf-8")
            after = time.time() - 190

        self.assertIn('medicare_backup_available{component="postgresql_media"} 1', body)
        self.assertIn('medicare_backup_secondary_available{component="postgresql_media"} 1', body)
        self.assertIn('medicare_backup_secondary_required{component="postgresql_media"} 1', body)
        self.assertIn('medicare_backup_last_attempt_timestamp_seconds{component="postgresql_media"} 200.000', body)
        # The exporter intentionally renders age to milliseconds; allow the
        # rounded sample to be just below the nanosecond-resolution bound.
        self.assertGreaterEqual(_metric_value(body, "medicare_backup_age_seconds") + 0.01, before)
        self.assertLessEqual(_metric_value(body, "medicare_backup_age_seconds"), after + 1)


def _metric_value(body: str, metric_name: str) -> float:
    for line in body.splitlines():
        if line.startswith(metric_name + "{"):
            return float(line.rsplit(" ", 1)[1])
    raise AssertionError(f"metric not found: {metric_name}")


if __name__ == "__main__":
    unittest.main()
