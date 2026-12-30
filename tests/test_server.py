import json
import threading
import unittest
from http.server import HTTPServer
from urllib.request import Request, urlopen

from mysql_query_assistant.server import make_handler


class ServerTests(unittest.TestCase):
    def test_generate_endpoint_returns_draft_without_database_execution(self):
        received = {}

        def fake_generate(goal, schema):
            received["goal"] = goal
            received["schema"] = schema
            return {
                "status": "draft",
                "sql": "SELECT id FROM orders LIMIT 5;",
                "explanation": "A reviewable draft.",
                "assumptions": [],
            }

        server = HTTPServer(("127.0.0.1", 0), make_handler(fake_generate))
        thread = threading.Thread(target=server.serve_forever, daemon=True)
        thread.start()
        try:
            payload = json.dumps(
                {
                    "goal": "Show five order ids",
                    "schema": {"tables": [{"name": "orders", "columns": ["id"]}]},
                }
            ).encode("utf-8")
            request = Request(
                "http://127.0.0.1:{}/api/generate".format(server.server_port),
                data=payload,
                headers={"Content-Type": "application/json"},
                method="POST",
            )
            with urlopen(request, timeout=3) as response:
                result = json.loads(response.read().decode("utf-8"))

            self.assertEqual(result["status"], "draft")
            self.assertEqual(received["goal"], "Show five order ids")
            self.assertEqual(received["schema"]["tables"][0]["name"], "orders")
        finally:
            server.shutdown()
            server.server_close()
            thread.join(timeout=3)


if __name__ == "__main__":
    unittest.main()
