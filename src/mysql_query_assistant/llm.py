import json
import os
from urllib.error import HTTPError, URLError
from urllib.request import Request, urlopen


class ProviderConfigurationError(Exception):
    pass


class ProviderRequestError(Exception):
    pass


def complete(system_prompt: str, user_prompt: str) -> str:
    api_key = os.environ.get("OPENAI_API_KEY")
    if not api_key or api_key == "replace-me":
        raise ProviderConfigurationError("OPENAI_API_KEY is not configured.")

    base_url = os.environ.get("OPENAI_BASE_URL", "https://api.openai.com/v1").rstrip("/")
    endpoint = (
        base_url
        if base_url.endswith("/chat/completions")
        else base_url + "/chat/completions"
    )
    payload = {
        "model": os.environ.get("LLM_MODEL", "gpt-4o-mini"),
        "temperature": 0.1,
        "messages": [
            {"role": "system", "content": system_prompt},
            {"role": "user", "content": user_prompt},
        ],
    }
    request = Request(
        endpoint,
        data=json.dumps(payload).encode("utf-8"),
        headers={
            "Authorization": "Bearer " + api_key,
            "Content-Type": "application/json",
        },
        method="POST",
    )

    try:
        with urlopen(request, timeout=45) as response:
            result = json.loads(response.read().decode("utf-8"))
    except (HTTPError, URLError, TimeoutError, OSError, UnicodeDecodeError, json.JSONDecodeError):
        raise ProviderRequestError("The LLM provider request failed.") from None

    try:
        content = result["choices"][0]["message"]["content"]
    except (KeyError, IndexError, TypeError):
        raise ProviderRequestError("The LLM provider returned an unsupported response.") from None
    if not isinstance(content, str):
        raise ProviderRequestError("The LLM provider returned an unsupported response.")
    return content
