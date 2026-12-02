"""Lab3 HTTP regressions: legacy request and urgency transport, no external AI."""

import json
from pathlib import Path
import sys
import unittest
from unittest.mock import Mock, patch

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

from fastapi.testclient import TestClient

from config import Settings, get_settings
from main import app


class Lab3UrgencyRegressionTests(unittest.TestCase):
    def setUp(self):
        self.previous_overrides = app.dependency_overrides.copy()
        app.dependency_overrides.clear()
        app.dependency_overrides[get_settings] = lambda: Settings(api_key="synthetic-test-key")
        self.client = TestClient(app, raise_server_exceptions=False)
        self.result = {
            "category": "інше",
            "explanation": "Синтетичний результат перевірки контракту.",
        }

    def tearDown(self):
        self.client.close()
        app.dependency_overrides.clear()
        app.dependency_overrides.update(self.previous_overrides)

    def provider_reply(self, value):
        reply = Mock()
        reply.json.return_value = {"choices": [{"message": {"content": json.dumps(value)}}]}
        return reply

    def test_legacy_description_preserves_all_three_urgency_levels_over_http(self):
        for urgency in ("звичайне", "увага", "терміново"):
            with self.subTest(urgency=urgency):
                with patch("ai_service.requests.post", return_value=self.provider_reply({**self.result, "urgency": urgency})) as post:
                    response = self.client.post("/analyze-symptom", json={"description": "Синтетичний опис"})
                self.assertEqual(200, response.status_code)
                body = response.json()
                self.assertEqual(urgency, body["urgency"])
                self.assertEqual(self.result["category"], body["category"])
                self.assertEqual(self.result["explanation"], body["explanation"])
                self.assertTrue(body["disclaimer"])
                self.assertFalse(body["context_used"])
                self.assertFalse(body["details_used"])
                post.assert_called_once()

    def test_invalid_or_missing_urgency_is_503_without_silent_normal_fallback(self):
        for value in ({**self.result, "urgency": "невідомий рівень"}, self.result):
            with self.subTest(missing="urgency" not in value):
                with patch("ai_service.requests.post", return_value=self.provider_reply(value)) as post:
                    response = self.client.post("/analyze-symptom", json={"description": "Синтетичний опис"})
                self.assertEqual(503, response.status_code)
                self.assertEqual({"detail"}, set(response.json()))
                self.assertTrue(response.json()["detail"])
                self.assertNotIn("synthetic-test-key", response.text)
                self.assertNotIn("невідомий рівень", response.text)
                post.assert_called_once()


if __name__ == "__main__":
    unittest.main()
