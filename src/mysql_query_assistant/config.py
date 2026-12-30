import os
from pathlib import Path


def load_local_env(path: Path = Path(".env")) -> None:
    """Load simple KEY=VALUE entries without overriding process environment."""
    if not path.is_file():
        return

    for line in path.read_text(encoding="utf-8").splitlines():
        entry = line.strip()
        if not entry or entry.startswith("#") or "=" not in entry:
            continue
        key, value = entry.split("=", 1)
        key = key.strip()
        value = value.strip()
        if len(value) >= 2 and value[0] == value[-1] and value[0] in ("'", '"'):
            value = value[1:-1]
        if key and key.replace("_", "a").isalnum() and key not in os.environ:
            os.environ[key] = value
