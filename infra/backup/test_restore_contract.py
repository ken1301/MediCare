import unittest
from pathlib import Path


RESTORE_SCRIPT = Path(__file__).resolve().parent / "restore.sh"


class RestoreContractTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.script = RESTORE_SCRIPT.read_text(encoding="utf-8")

    def test_restore_requires_explicit_confirmation_and_verified_inputs(self):
        script = self.script

        self.assertIn('CONFIRM_RESTORE:-', script)
        self.assertIn('CONFIRM_RESTORE=YES', script)
        self.assertIn('AGE_IDENTITY_FILE:', script)
        self.assertIn('sha256sum --check SHA256SUMS', script)
        self.assertIn('pg_restore --list /restore/postgres.dump', script)
        self.assertIn('BACKUP_DATABASE_PASSWORD_FILE', script)
        self.assertIn('MANAGE_APPLICATION_SERVICES', script)

    def test_payload_validation_precedes_service_stop_and_restore(self):
        script = self.script

        validate_at = script.index("# Validate both decrypted payloads")
        stop_at = script.index('docker compose') if False else script.index(
            '"${compose[@]}" stop medicare-backend medicare-ai'
        )
        database_restore_at = script.index("pg_restore --clean --if-exists")

        self.assertLess(validate_at, stop_at)
        self.assertLess(stop_at, database_restore_at)
        self.assertIn('application services remain stopped for operator review', script)

    def test_media_archive_is_limited_to_regular_files_and_directories(self):
        script = self.script

        self.assertIn('Unsafe media archive entry type', script)
        self.assertIn('Unsafe media archive path', script)
        self.assertIn('tar -C "$stage" -xf /restore/media.tar', script)
        self.assertIn('stage=/target/.restore-staging', script)
        self.assertIn('docker volume rm "$restore_volume"', script)


if __name__ == "__main__":
    unittest.main()
