import unittest
from pathlib import Path


ROOT = Path(__file__).resolve().parent
SERVICE = ROOT / "medicare-backup.service"
TIMER = ROOT / "medicare-backup.timer"


class BackupSystemdContractTest(unittest.TestCase):
    def test_service_requires_external_database_and_secondary_copy(self):
        service = SERVICE.read_text(encoding="utf-8")

        self.assertIn("Type=oneshot", service)
        self.assertIn("User=medicare", service)
        self.assertIn("Group=docker", service)
        self.assertIn("EnvironmentFile=/etc/medicare/backup.env", service)
        self.assertIn("Environment=BACKUP_SECONDARY_REQUIRED=true", service)
        self.assertIn("Environment=BACKUP_DATABASE_REQUIRED_EXTERNAL=true", service)
        self.assertIn("ExecStart=/opt/medicare/infra/backup/backup.sh", service)
        self.assertIn("NoNewPrivileges=true", service)
        self.assertIn("ProtectSystem=strict", service)

    def test_timer_is_persistent_and_daily(self):
        timer = TIMER.read_text(encoding="utf-8")

        self.assertIn("OnCalendar=*-*-* 02:00:00 UTC", timer)
        self.assertIn("Persistent=true", timer)
        self.assertIn("RandomizedDelaySec=15m", timer)
        self.assertIn("AccuracySec=1m", timer)
        self.assertIn("Unit=medicare-backup.service", timer)


if __name__ == "__main__":
    unittest.main()
