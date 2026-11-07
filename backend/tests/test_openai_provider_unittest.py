import unittest
from unittest.mock import patch
from types import SimpleNamespace

from ramia.providers import AIProvider


class OpenAIProviderTests(unittest.TestCase):
    def test_only_allowlisted_actions_are_normalized(self):
        action = AIProvider._normalize_action("open_settings", '{"section":"wifi"}')
        self.assertEqual("phone.settings.open", action["action"])
        self.assertTrue(action["requires_confirmation"] is False)
        self.assertIsNone(AIProvider._normalize_action("unlisted_tool", "{}"))
        self.assertIsNone(AIProvider._normalize_action("open_web", '{"url":"http://example.com"}'))

    def test_unconfigured_key_fails_before_any_network_request(self):
        provider = AIProvider()
        with patch("urllib.request.urlopen") as urlopen:
            with patch("ramia.providers.settings", SimpleNamespace(openai_api_key="")):
                with self.assertRaisesRegex(RuntimeError, "OPENAI_API_KEY_NOT_CONFIGURED"):
                    provider._request("responses", {})
        urlopen.assert_not_called()


if __name__ == "__main__":
    unittest.main()
