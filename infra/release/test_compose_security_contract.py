import unittest
from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]
BACKEND_COMPOSE = ROOT / "apps" / "backend" / "docker-compose.yml"
DEV_APPLICATION = ROOT / "apps" / "backend" / "src" / "main" / "resources" / "application-dev.yml"


class ComposeSecurityContractTest(unittest.TestCase):
    def test_legacy_backend_compose_requires_database_and_redis_secrets(self):
        compose = BACKEND_COMPOSE.read_text(encoding="utf-8")

        self.assertIn("${POSTGRES_PASSWORD:?POSTGRES_PASSWORD must be set}", compose)
        self.assertIn("${REDIS_PASSWORD:?REDIS_PASSWORD must be set}", compose)
        self.assertIn("--requirepass ${REDIS_PASSWORD:?REDIS_PASSWORD must be set}", compose)
        self.assertNotIn("change-me-postgres-password", compose)
        self.assertIn('redis-cli", "-a", "${REDIS_PASSWORD', compose)

    def test_dev_profile_requires_an_external_jwt_secret(self):
        config = DEV_APPLICATION.read_text(encoding="utf-8")

        self.assertIn("${JWT_SECRET}", config)
        self.assertNotIn("medicare-256-bit-secret-key-for-dev-environment-only-change-in-prod", config)


if __name__ == "__main__":
    unittest.main()
