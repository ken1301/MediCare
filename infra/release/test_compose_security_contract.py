import unittest
from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]
BACKEND_COMPOSE = ROOT / "apps" / "backend" / "docker-compose.yml"


class ComposeSecurityContractTest(unittest.TestCase):
    def test_legacy_backend_compose_requires_database_and_redis_secrets(self):
        compose = BACKEND_COMPOSE.read_text(encoding="utf-8")

        self.assertIn("${POSTGRES_PASSWORD:?POSTGRES_PASSWORD must be set}", compose)
        self.assertIn("${REDIS_PASSWORD:?REDIS_PASSWORD must be set}", compose)
        self.assertIn("--requirepass ${REDIS_PASSWORD:?REDIS_PASSWORD must be set}", compose)
        self.assertNotIn("change-me-postgres-password", compose)
        self.assertIn('redis-cli", "-a", "${REDIS_PASSWORD', compose)


if __name__ == "__main__":
    unittest.main()
