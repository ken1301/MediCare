import unittest
from pathlib import Path


FETCH_SCRIPT = Path(__file__).resolve().parent / "fetch-azure-blob-backup.sh"


class BlobRestoreFetchContractTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.script = FETCH_SCRIPT.read_text(encoding="utf-8")

    def test_fetch_is_explicit_managed_identity_and_checksum_verified(self):
        script = self.script

        self.assertIn("CONFIRM_BACKUP_FETCH=YES", script)
        self.assertIn("BACKUP_TIMESTAMP", script)
        self.assertIn("AZCOPY_AUTO_LOGIN_TYPE=MSI", script)
        self.assertIn("postgres.dump.age", script)
        self.assertIn("media.tar.age", script)
        self.assertIn("SHA256SUMS", script)
        self.assertIn("sha256sum --check SHA256SUMS", script)
        self.assertNotIn("SAS_TOKEN", script)
        self.assertNotIn("rm -rf \"$BACKUP_DIR\"", script)

    def test_fetch_does_not_decrypt_or_restore(self):
        script = self.script

        self.assertNotIn("age --decrypt", script)
        self.assertNotIn("pg_restore", script)
        self.assertNotIn("docker compose", script)


if __name__ == "__main__":
    unittest.main()
