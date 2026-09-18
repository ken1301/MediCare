import unittest
from pathlib import Path


ROOT = Path(__file__).resolve().parent
SERVICE = ROOT / "medicare-backup.service"
TIMER = ROOT / "medicare-backup.timer"
GITATTRIBUTES = ROOT.parent.parent / ".gitattributes"


class BackupSystemdContractTest(unittest.TestCase):
    def test_service_requires_external_database_and_secondary_copy(self):
        service = SERVICE.read_text(encoding="utf-8")

        self.assertIn("Type=oneshot", service)
        self.assertIn("User=medicare", service)
        self.assertIn("Group=docker", service)
        self.assertIn("EnvironmentFile=/etc/medicare/backup.env", service)
        self.assertIn("Environment=BACKUP_SECONDARY_REQUIRED=true", service)
        self.assertIn("Environment=BACKUP_DATABASE_REQUIRED_EXTERNAL=true", service)
        self.assertIn("Environment=BACKUP_BLOB_REQUIRED=true", service)
        self.assertIn("ExecStart=/opt/medicare/infra/backup/backup.sh", service)
        self.assertIn("NoNewPrivileges=true", service)
        self.assertIn("ProtectSystem=strict", service)

    def test_timer_is_persistent_and_meets_fifteen_minute_rpo(self):
        timer = TIMER.read_text(encoding="utf-8")

        self.assertIn("OnCalendar=*-*-* *:00/15:00 UTC", timer)
        self.assertIn("Persistent=true", timer)
        self.assertNotIn("RandomizedDelaySec=", timer)
        self.assertIn("AccuracySec=1s", timer)
        self.assertIn("Unit=medicare-backup.service", timer)

    def test_shell_scripts_are_checked_out_with_linux_line_endings(self):
        attributes = GITATTRIBUTES.read_text(encoding="utf-8")

        self.assertIn("*.sh text eol=lf", attributes)


if __name__ == "__main__":
    unittest.main()
