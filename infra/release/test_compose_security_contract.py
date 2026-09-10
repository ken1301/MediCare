import unittest
from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]
BACKEND_COMPOSE = ROOT / "apps" / "backend" / "docker-compose.yml"
MEDICARE_COMPOSE = ROOT / "infra" / "compose" / "docker-compose.yml"
ENV_EXAMPLE = ROOT / ".env.example"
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

    def test_medicare_compose_uses_new_volume_defaults_with_explicit_legacy_opt_in(self):
        compose = MEDICARE_COMPOSE.read_text(encoding="utf-8")
        env_example = ENV_EXAMPLE.read_text(encoding="utf-8")

        self.assertIn("${POSTGRES_VOLUME_NAME:-medicare_postgres_data}", compose)
        self.assertIn("${REDIS_VOLUME_NAME:-medicare_redis_data}", compose)
        self.assertNotIn(":-carenest_postgres_data", compose)
        self.assertNotIn(":-carenest_redis_data", compose)
        self.assertIn("POSTGRES_VOLUME_NAME=medicare_postgres_data", env_example)
        self.assertIn("REDIS_VOLUME_NAME=medicare_redis_data", env_example)


if __name__ == "__main__":
    unittest.main()
