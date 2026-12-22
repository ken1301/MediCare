"""Small client for the local MediCare backend, shared by the live evals.

The QA password is read from .env.rn-local and never printed, logged or put
into an exception message.
"""

import json
import pathlib
import time
import urllib.error
import urllib.request
import uuid

ROOT = pathlib.Path(__file__).resolve().parents[1]
DEFAULT_BASE = "http://127.0.0.1:8080/api/v1"
PATIENT_EMAIL = "patient@rn-local.example.test"


class ApiError(Exception):
    def __init__(self, status: int, path: str, code: str | None = None):
        super().__init__(f"{path} -> HTTP {status}" + (f" ({code})" if code else ""))
        self.status = status
        self.path = path
        self.code = code


def qa_password(env_file: pathlib.Path = ROOT / ".env.rn-local") -> str:
    for line in env_file.read_text(encoding="utf-8").splitlines():
        key, sep, value = line.partition("=")
        if sep and key.strip() == "APP_SEED_QA_DEMO_DEFAULT_PASSWORD":
            return value.strip().strip('"').strip("'")
    raise RuntimeError("APP_SEED_QA_DEMO_DEFAULT_PASSWORD is missing from .env.rn-local")


class LocalApi:
    def __init__(self, base: str = DEFAULT_BASE, timeout: float = 40.0):
        self.base = base.rstrip("/")
        self.timeout = timeout
        self.token: str | None = None
        self.session: dict = {}

    def request(self, method: str, path: str, body=None, idempotent: bool = False, family_id=None):
        headers = {"Accept": "application/json"}
        data = None
        if body is not None:
            headers["Content-Type"] = "application/json"
            data = json.dumps(body).encode("utf-8")
        if self.token:
            headers["Authorization"] = f"Bearer {self.token}"
        if idempotent:
            headers["X-Idempotency-Key"] = str(uuid.uuid4())
        if family_id:
            headers["X-Family-Id"] = str(family_id)
        req = urllib.request.Request(self.base + path, data=data, method=method, headers=headers)
        try:
            with urllib.request.urlopen(req, timeout=self.timeout) as response:
                raw = response.read().decode("utf-8")
        except urllib.error.HTTPError as error:
            code = None
            try:
                code = json.loads(error.read().decode("utf-8")).get("code")
            except Exception:  # the body is not needed beyond the error code
                pass
            raise ApiError(error.code, path, code) from None
        payload = json.loads(raw) if raw else None
        if isinstance(payload, dict) and "data" in payload:
            return payload["data"]
        return payload

    def login(self, email: str = PATIENT_EMAIL) -> dict:
        session = self.request("POST", "/auth/login", {"email": email, "password": qa_password()})
        self.token = session["accessToken"]
        self.session = session
        return session

    def timed(self, method: str, path: str, body=None, family_id=None, rate_limit_wait: float = 60.0):
        """One idempotent call, timed; a 429 waits once and tries again."""
        for attempt in (1, 2):
            started = time.monotonic()
            try:
                result = self.request(method, path, body, idempotent=True, family_id=family_id)
                return result, time.monotonic() - started
            except ApiError as error:
                if error.status != 429 or attempt == 2:
                    raise
                time.sleep(rate_limit_wait)
        raise AssertionError("unreachable")
