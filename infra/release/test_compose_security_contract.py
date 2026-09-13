import unittest
from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]
BACKEND_COMPOSE = ROOT / "apps" / "backend" / "docker-compose.yml"
MEDICARE_COMPOSE = ROOT / "infra" / "compose" / "docker-compose.yml"
ENV_EXAMPLE = ROOT / ".env.example"
DEV_APPLICATION = ROOT / "apps" / "backend" / "src" / "main" / "resources" / "application-dev.yml"
PROD_APPLICATION = ROOT / "apps" / "backend" / "src" / "main" / "resources" / "application-prod.yml"
BACKEND_DOCKERFILE = ROOT / "apps" / "backend" / "Dockerfile"
BACKEND_DOCKERIGNORE = ROOT / "apps" / "backend" / ".dockerignore"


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

    def test_production_profile_fails_closed_by_default(self):
        config = PROD_APPLICATION.read_text(encoding="utf-8")

        self.assertIn("secret: ${JWT_SECRET}", config)
        self.assertIn("ddl-auto: validate", config)
        self.assertIn("allowed-origins: ${CORS_ALLOWED_ORIGINS:}", config)
        self.assertIn("enabled: ${SPRINGDOC_API_DOCS_ENABLED:false}", config)
        self.assertIn("enabled: ${SPRINGDOC_SWAGGER_UI_ENABLED:false}", config)

    def test_medicare_compose_uses_new_volume_defaults_with_explicit_legacy_opt_in(self):
        compose = MEDICARE_COMPOSE.read_text(encoding="utf-8")
        env_example = ENV_EXAMPLE.read_text(encoding="utf-8")

        self.assertIn("${POSTGRES_VOLUME_NAME:-medicare_postgres_data}", compose)
        self.assertIn("${REDIS_VOLUME_NAME:-medicare_redis_data}", compose)
        self.assertNotIn(":-carenest_postgres_data", compose)
        self.assertNotIn(":-carenest_redis_data", compose)
        self.assertIn("POSTGRES_VOLUME_NAME=medicare_postgres_data", env_example)
        self.assertIn("REDIS_VOLUME_NAME=medicare_redis_data", env_example)

    def test_metrics_scrape_uses_one_file_backed_secret_for_backend_and_monitoring(self):
        compose = MEDICARE_COMPOSE.read_text(encoding="utf-8")
        monitoring = (ROOT / "infra" / "compose" / "docker-compose.monitoring.yml").read_text(encoding="utf-8")
        env_example = ENV_EXAMPLE.read_text(encoding="utf-8")

        self.assertIn("METRICS_SCRAPE_TOKEN_FILE: /run/secrets/metrics_scrape_token", compose)
        self.assertIn("    secrets:\n      - metrics_scrape_token", compose)
        self.assertIn("metrics_scrape_token:", compose)
        self.assertNotIn("METRICS_SCRAPE_TOKEN: ${METRICS_SCRAPE_TOKEN", compose)
        self.assertIn("- metrics_scrape_token", monitoring)
        self.assertNotIn("metrics_scrape_token:\n    file:", monitoring)
        self.assertIn("METRICS_SCRAPE_TOKEN_FILE=../../.secrets/metrics_scrape_token", env_example)

    def test_backend_image_build_uses_maven_cache_and_excludes_local_artifacts(self):
        dockerfile = BACKEND_DOCKERFILE.read_text(encoding="utf-8")
        dockerignore = BACKEND_DOCKERIGNORE.read_text(encoding="utf-8")

        self.assertIn("# syntax=docker/dockerfile:1.7", dockerfile)
        self.assertIn("--mount=type=cache,target=/root/.m2/repository", dockerfile)
        self.assertIn("target", dockerignore)
        self.assertIn(".secrets", dockerignore)
        self.assertIn(".env", dockerignore)


if __name__ == "__main__":
    unittest.main()
