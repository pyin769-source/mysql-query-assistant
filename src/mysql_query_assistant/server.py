import json
import os
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

from .config import load_local_env
from .generator import AssistantError, InvalidInput, generate_query
from .llm import ProviderConfigurationError, ProviderRequestError


MAX_BODY_BYTES = 1024 * 1024


def make_handler(generate_fn=generate_query):
    class AssistantHandler(BaseHTTPRequestHandler):
        def _send_json(self, status: int, value: dict) -> None:
            body = json.dumps(value).encode("utf-8")
            self.send_response(status)
            self.send_header("Content-Type", "application/json; charset=utf-8")
            self.send_header("Content-Length", str(len(body)))
            self.end_headers()
            self.wfile.write(body)

        def do_GET(self) -> None:
            if self.path == "/healthz":
                self._send_json(200, {"status": "ok"})
            else:
                self._send_json(404, {"error": "Not found."})

        def do_POST(self) -> None:
            if self.path != "/api/generate":
                self._send_json(404, {"error": "Not found."})
                return
            try:
                content_length = int(self.headers.get("Content-Length", "0"))
            except ValueError:
                self._send_json(400, {"error": "Invalid Content-Length."})
                return
            if content_length <= 0:
                self._send_json(400, {"error": "A JSON request body is required."})
                return
            if content_length > MAX_BODY_BYTES:
                self._send_json(413, {"error": "Request body is too large."})
                return
            try:
                payload = json.loads(self.rfile.read(content_length).decode("utf-8"))
            except (UnicodeDecodeError, json.JSONDecodeError):
                self._send_json(400, {"error": "Request body must be valid JSON."})
                return
            if not isinstance(payload, dict) or set(payload) != {"goal", "schema"}:
                self._send_json(
                    400,
                    {"error": "Request body must contain only goal and schema."},
                )
                return
            try:
                result = generate_fn(payload["goal"], payload["schema"])
            except InvalidInput as error:
                self._send_json(400, {"error": str(error)})
                return
            except ProviderConfigurationError:
                self._send_json(503, {"error": "LLM provider is not configured."})
                return
            except ProviderRequestError:
                self._send_json(502, {"error": "LLM provider request failed."})
                return
            except AssistantError:
                self._send_json(500, {"error": "SQL-generation skill is unavailable."})
                return
            self._send_json(200, result)

        def log_message(self, format: str, *args) -> None:
            return

    return AssistantHandler


def main() -> None:
    load_local_env()
    try:
        port = int(os.environ.get("PORT", "8000"))
    except ValueError:
        raise SystemExit("PORT must be an integer.") from None
    if not 1 <= port <= 65535:
        raise SystemExit("PORT must be between 1 and 65535.")

    server = ThreadingHTTPServer(("127.0.0.1", port), make_handler())
    print("MySQL Query Assistant listening on http://127.0.0.1:{}/".format(port))
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        pass
    finally:
        server.server_close()


if __name__ == "__main__":
    main()
