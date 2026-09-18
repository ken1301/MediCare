import unittest
from pathlib import Path


BACKUP_SCRIPT = Path(__file__).resolve().parent / "backup.sh"


class BlobBackupContractTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.script = BACKUP_SCRIPT.read_text(encoding="utf-8")

    def test_blob_target_uses_managed_identity_and_encrypted_archive(self):
        script = self.script

        self.assertIn("BACKUP_BLOB_URL_FILE", script)
        self.assertIn("BACKUP_BLOB_REQUIRED", script)
        self.assertIn("blob.core.windows.net", script)
        self.assertIn("AZCOPY_AUTO_LOGIN_TYPE=MSI", script)
        self.assertIn("azcopy copy", script)
        self.assertIn("postgres.dump.age", script)
        self.assertIn("media.tar.age", script)
        self.assertNotIn("AZCOPY_SPA_CLIENT_SECRET", script)
        self.assertNotIn("SAS_TOKEN", script)

    def test_blob_upload_occurs_after_local_archive_is_finalized(self):
        script = self.script

        upload_at = script.index("azcopy copy")
        archive_move_at = script.index('mv "$staging_dir" "$final_dir"')
        self.assertLess(archive_move_at, upload_at)
        self.assertIn('"$BACKUP_SECONDARY_DIR" || -n "$BACKUP_BLOB_URL_FILE"', script)
        self.assertIn("BACKUP_BLOB_REQUIRED=true", script)


if __name__ == "__main__":
    unittest.main()
