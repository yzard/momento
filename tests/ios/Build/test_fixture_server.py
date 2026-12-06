import runpy
import unittest
from pathlib import Path
from unittest.mock import patch


class FixtureServerTests(unittest.TestCase):
    def test_loopback_bind_skips_dns(self):
        fixture = runpy.run_path(str(Path(__file__).resolve().parents[1] / "UI" / "fixture_server.py"))
        with patch("socket.getfqdn", side_effect=AssertionError("unexpected DNS lookup")):
            with fixture["LoopbackHTTPServer"](("127.0.0.1", 0), fixture["Handler"]) as server:
                self.assertEqual(server.server_name, "localhost")
                self.assertGreater(server.server_port, 0)
                self.assertEqual(server.server_address, ("127.0.0.1", server.server_port))
