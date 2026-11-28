import unittest
from desktop import target

class Routes(unittest.TestCase):
    def test_allowed(self):
        self.assertEqual(target("/api/gemini/gemini-3.1-flash-lite:streamGenerateContent?alt=sse"),
                         "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.1-flash-lite:streamGenerateContent?alt=sse")
        self.assertTrue(target("/api/cf/" + "a"*32 + "/ai/run/@cf/black-forest-labs/flux-2-klein-9b"))
    def test_denied(self):
        for path in ("/api/gemini/../../secret", "/api/gemini/a:generateContent?url=x",
                     "/api/cf/abc/ai/run/evil", "/api/gemini/a:generateContent/extra", "/"):
            self.assertIsNone(target(path))
