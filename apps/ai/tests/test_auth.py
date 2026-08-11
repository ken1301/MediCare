import unittest
from types import SimpleNamespace
from unittest.mock import patch

from fastapi import HTTPException

import auth
import main


class AuthTest(unittest.TestCase):
    def test_missing_service_token_fails_closed(self):
        with patch.object(auth, "settings", SimpleNamespace(ai_service_token=None)):
            with self.assertRaisesRegex(HTTPException, "AI service authentication is not configured") as raised:
                auth.require_service_token(None)
        self.assertEqual(raised.exception.status_code, 503)

    def test_wrong_service_token_is_rejected(self):
        with patch.object(auth, "settings", SimpleNamespace(ai_service_token="expected")):
            with self.assertRaisesRegex(HTTPException, "Invalid AI service credentials") as raised:
                auth.require_service_token("Bearer wrong")
        self.assertEqual(raised.exception.status_code, 401)

    def test_correct_service_token_is_accepted(self):
        with patch.object(auth, "settings", SimpleNamespace(ai_service_token="expected")):
            self.assertIsNone(auth.require_service_token("Bearer expected"))

    def test_root_route_requires_service_token(self):
        root_route = next(
            route for route in main.app.routes if getattr(route, "path", None) == "/"
        )
        guarded_dependencies = {dependency.call for dependency in root_route.dependant.dependencies}
        self.assertIn(auth.require_service_token, guarded_dependencies)


if __name__ == "__main__":
    unittest.main()
