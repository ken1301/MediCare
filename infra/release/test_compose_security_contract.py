import unittest
from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]
BACKEND_COMPOSE = ROOT / "apps" / "backend" / "docker-compose.yml"
MEDICARE_COMPOSE = ROOT / "infra" / "compose" / "docker-compose.yml"
DISTRIBUTED_COMPOSE = ROOT / "infra" / "compose" / "docker-compose.distributed.yml"
DISTRIBUTED_PROXY_COMPOSE = ROOT / "infra" / "compose" / "docker-compose.proxy.yml"
DISTRIBUTED_PROXY_RELEASE_COMPOSE = ROOT / "infra" / "compose" / "docker-compose.proxy.release.yml"
DISTRIBUTED_ENV_EXAMPLE = ROOT / "infra" / "compose" / "distributed.env.example"
DEPENDENCY_PREFLIGHT = ROOT / "scripts" / "verify-distributed-dependencies.sh"
DISTRIBUTED_RELEASE_PREFLIGHT = ROOT / "scripts" / "verify-distributed-release.sh"
ENV_EXAMPLE = ROOT / ".env.example"
DEV_APPLICATION = ROOT / "apps" / "backend" / "src" / "main" / "resources" / "application-dev.yml"
PROD_APPLICATION = ROOT / "apps" / "backend" / "src" / "main" / "resources" / "application-prod.yml"
BASE_APPLICATION = ROOT / "apps" / "backend" / "src" / "main" / "resources" / "application.yml"
AI_CONFIG = ROOT / "apps" / "ai" / "config.py"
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
        self.assertIn("enabled: false", config)
        self.assertIn("baseline-on-migrate: false", config)
        self.assertIn("ai-chat-enabled: false", config)
        self.assertIn("ocr-enabled: false", config)
        self.assertIn("ocr:\n    enabled: false", config)
        self.assertIn("ddl-auto: validate", config)
        self.assertIn("allowed-origins: ${CORS_ALLOWED_ORIGINS:}", config)
        self.assertIn("enabled: ${SPRINGDOC_API_DOCS_ENABLED:false}", config)
        self.assertIn("enabled: ${SPRINGDOC_SWAGGER_UI_ENABLED:false}", config)

    def test_ai_and_ocr_default_to_disabled_across_backend_and_ai_service(self):
        config = BASE_APPLICATION.read_text(encoding="utf-8")
        ai_config = AI_CONFIG.read_text(encoding="utf-8")

        self.assertIn("ai-chat-enabled: ${APP_FEATURE_AI_CHAT_ENABLED:false}", config)
        self.assertIn("ocr-enabled: ${APP_FEATURE_OCR_ENABLED:false}", config)
        self.assertIn("enabled: ${OCR_ENABLED:false}", config)
        self.assertIn('ai_enabled=_as_bool(os.getenv("AI_ENABLED"), False)', ai_config)
        self.assertIn('ocr_enabled=_as_bool(os.getenv("OCR_ENABLED"), False)', ai_config)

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

    def test_distributed_compose_requires_external_state_and_keeps_state_private(self):
        compose = DISTRIBUTED_COMPOSE.read_text(encoding="utf-8")

        self.assertIn("SPRING_DATASOURCE_URL:?SPRING_DATASOURCE_URL must be set", compose)
        self.assertIn("SPRING_DATASOURCE_USERNAME:?SPRING_DATASOURCE_USERNAME must be set", compose)
        self.assertIn("SPRING_DATASOURCE_PASSWORD:?SPRING_DATASOURCE_PASSWORD must be set", compose)
        self.assertIn("SPRING_DATA_REDIS_HOST:?SPRING_DATA_REDIS_HOST must be set", compose)
        self.assertIn("SPRING_DATA_REDIS_PASSWORD:?SPRING_DATA_REDIS_PASSWORD must be set", compose)
        self.assertIn("SPRING_DATA_REDIS_SSL_ENABLED:-true", compose)
        self.assertIn('"127.0.0.1:${BACKEND_PORT:-8080}:8080"', compose)
        self.assertNotIn("medicare-db:", compose)
        self.assertNotIn("medicare-redis:", compose)
        self.assertNotIn('"5432:', compose)
        self.assertNotIn('"6379:', compose)
        self.assertIn("AI_SERVICE_BASE_URL: ${AI_SERVICE_BASE_URL:-http://medicare-ai:8000}", compose)
        self.assertIn("METRICS_SCRAPE_TOKEN_FILE: /run/secrets/metrics_scrape_token", compose)

    def test_production_profile_supports_external_redis_tls_and_username(self):
        config = PROD_APPLICATION.read_text(encoding="utf-8")

        self.assertIn("username: ${SPRING_DATA_REDIS_USERNAME:}", config)
        self.assertIn("enabled: ${SPRING_DATA_REDIS_SSL_ENABLED:false}", config)

    def test_distributed_env_template_contains_no_populated_secrets(self):
        env_example = DISTRIBUTED_ENV_EXAMPLE.read_text(encoding="utf-8")

        self.assertIn("SPRING_DATASOURCE_URL=jdbc:postgresql://<postgres-host>/", env_example)
        self.assertIn("SPRING_DATA_REDIS_HOST=<redis-host>", env_example)
        self.assertIn("# SPRING_DATASOURCE_PASSWORD=<secret-manager-injected-value>", env_example)
        self.assertIn("# SPRING_DATA_REDIS_PASSWORD=<secret-manager-injected-value>", env_example)
        self.assertIn("# JWT_SECRET=<secret-manager-injected-value>", env_example)
        self.assertIn("# AI_SERVICE_TOKEN=<secret-manager-injected-value>", env_example)
        self.assertNotIn("actual-", env_example)
        self.assertNotIn("change-me", env_example.lower())

    def test_distributed_dependency_preflight_is_bounded_and_secret_safe(self):
        script = DEPENDENCY_PREFLIGHT.read_text(encoding="utf-8")

        self.assertIn("set -Eeuo pipefail", script)
        self.assertIn("--config-only", script)
        self.assertIn("docker-compose.distributed.yml", script)
        self.assertIn("postgres:16-alpine", script)
        self.assertIn("redis:7-alpine", script)
        self.assertIn("PGPASSWORD=$SPRING_DATASOURCE_PASSWORD", script)
        self.assertIn("REDISCLI_AUTH=$SPRING_DATA_REDIS_PASSWORD", script)
        self.assertIn("redis_args+=(--tls)", script)
        self.assertIn('[[ "$redis_response" == "PONG" ]]', script)
        self.assertNotIn("set -x", script)
        self.assertNotIn("printenv", script)
        self.assertNotIn("env |", script)

    def test_distributed_proxy_is_the_only_public_edge_and_release_pins_its_image(self):
        proxy = DISTRIBUTED_PROXY_COMPOSE.read_text(encoding="utf-8")
        release = DISTRIBUTED_PROXY_RELEASE_COMPOSE.read_text(encoding="utf-8")
        caddyfile = (ROOT / "infra" / "proxy" / "Caddyfile").read_text(encoding="utf-8")

        self.assertIn("medicare-backend:8080", caddyfile)
        self.assertIn("reverse_proxy", caddyfile)
        self.assertIn("TLS_CONTACT_EMAIL", caddyfile)
        self.assertIn("../proxy/Caddyfile:/etc/caddy/Caddyfile:ro", proxy)
        self.assertNotIn("./infra/proxy/Caddyfile", proxy)
        self.assertIn('"${PROXY_HTTP_BIND:-0.0.0.0}:${PROXY_HTTP_PORT:-80}:80"', proxy)
        self.assertIn('"${PROXY_HTTPS_BIND:-0.0.0.0}:${PROXY_HTTPS_PORT:-443}:443"', proxy)
        self.assertIn("medicare-backend", proxy)
        self.assertIn("condition: service_healthy", proxy)
        self.assertNotIn("SPRING_DATASOURCE_PASSWORD", proxy)
        self.assertNotIn("SPRING_DATA_REDIS_PASSWORD", proxy)
        self.assertIn("PROXY_IMAGE:?PROXY_IMAGE must be an immutable digest", release)

    def test_backend_image_build_uses_maven_cache_and_excludes_local_artifacts(self):
        dockerfile = BACKEND_DOCKERFILE.read_text(encoding="utf-8")
        dockerignore = BACKEND_DOCKERIGNORE.read_text(encoding="utf-8")

        self.assertIn("# syntax=docker/dockerfile:1.7", dockerfile)
        self.assertIn("--mount=type=cache,target=/root/.m2/repository", dockerfile)
        self.assertIn("target", dockerignore)
        self.assertIn(".secrets", dockerignore)
        self.assertIn(".env", dockerignore)

    def test_distributed_release_preflight_is_config_only_and_covers_the_public_edge(self):
        script = DISTRIBUTED_RELEASE_PREFLIGHT.read_text(encoding="utf-8")

        self.assertIn("set -Eeuo pipefail", script)
        self.assertIn("--config-only", script)
        self.assertIn("docker-compose.distributed.yml", script)
        self.assertIn("docker-compose.proxy.yml", script)
        self.assertIn("docker-compose.release.yml", script)
        self.assertIn("docker-compose.proxy.release.yml", script)
        self.assertIn("PROXY_IMAGE", script)
        self.assertIn("MEDICARE_API_DOMAIN", script)
        self.assertIn('config --quiet', script)
        self.assertNotIn(' compose up ', script)
        self.assertNotIn(' compose down ', script)
        self.assertNotIn("printenv", script)
        self.assertNotIn("env |", script)


if __name__ == "__main__":
    unittest.main()
