import unittest
from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]
ROLLBACK_SCRIPT = ROOT / "infra" / "release" / "rollback.sh"
DISTRIBUTED_ROLLBACK_SCRIPT = ROOT / "infra" / "release" / "rollback-distributed.sh"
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

    def test_distributed_rollback_uses_external_database_and_supports_read_only_preflight(self):
        script = DISTRIBUTED_ROLLBACK_SCRIPT.read_text(encoding="utf-8")

        self.assertIn("--preflight-only", script)
        self.assertIn("docker-compose.distributed.yml", script)
        self.assertIn("docker-compose.proxy.yml", script)
        self.assertIn("docker-compose.proxy.release.yml", script)
        self.assertIn("postgres:16-alpine", script)
        self.assertIn("SPRING_DATASOURCE_URL", script)
        self.assertIn("ROLLBACK_PROXY_IMAGE", script)
        self.assertIn("flyway_schema_history", script)
        self.assertIn("--no-build", script)
        self.assertIn("--pull never", script)
        self.assertIn("medicare-proxy", script)
        self.assertIn("CONFIRM_ROLLBACK=YES", script)
        self.assertNotIn("medicare-db", script)
        self.assertNotIn("docker compose down", script)
        self.assertNotIn("repair", script.lower())


if __name__ == "__main__":
    unittest.main()
