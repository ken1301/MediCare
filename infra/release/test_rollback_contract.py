import unittest
from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]
ROLLBACK_SCRIPT = ROOT / "infra" / "release" / "rollback.sh"
RELEASE_COMPOSE = ROOT / "infra" / "compose" / "docker-compose.release.yml"


class RollbackContractTest(unittest.TestCase):
    def test_rollback_requires_immutable_artifacts_and_explicit_confirmation(self):
        script = ROLLBACK_SCRIPT.read_text(encoding="utf-8")
        self.assertIn('CONFIRM_ROLLBACK:?Set CONFIRM_ROLLBACK=YES', script)
        self.assertIn('ROLLBACK_SCHEMA_VERSION:?Set ROLLBACK_SCHEMA_VERSION', script)
        self.assertIn(r"sha256:[0-9a-f]{64}", script)
        self.assertIn("flyway_schema_history", script)
        self.assertIn("schema_version > ROLLBACK_SCHEMA_VERSION", script)
        self.assertIn("--no-build", script)
        self.assertIn("--pull never", script)
        self.assertNotIn("repair", script.lower())
        self.assertNotIn("down", script)

    def test_release_override_disables_builds(self):
        compose = RELEASE_COMPOSE.read_text(encoding="utf-8")
        self.assertIn("ROLLBACK_BACKEND_IMAGE", compose)
        self.assertIn("ROLLBACK_AI_IMAGE", compose)
        self.assertEqual(compose.count("build: null"), 2)


if __name__ == "__main__":
    unittest.main()
