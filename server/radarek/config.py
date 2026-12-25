"""Settings from environment variables, all optional."""

import os
import secrets
from dataclasses import dataclass
from pathlib import Path


@dataclass(frozen=True)
class Config:
    data_dir: Path
    port: int
    interval_hours: float
    ryanair: bool
    wizzair: bool

    @property
    def database(self) -> Path:
        return self.data_dir / "radarek.db"

    @staticmethod
    def from_env(env=os.environ) -> "Config":
        return Config(
            data_dir=Path(env.get("RADAREK_DATA", "/data")),
            port=int(env.get("RADAREK_PORT", "8787")),
            # Airlines are asked politely: never more often than every hour.
            interval_hours=max(1.0, float(env.get("RADAREK_INTERVAL_HOURS", "3"))),
            ryanair=env.get("RADAREK_RYANAIR", "1") == "1",
            wizzair=env.get("RADAREK_WIZZAIR", "0") == "1",
        )


def access_token(data_dir: Path) -> str:
    """The key the app must send. Made on the first start, so that the server is never open to anyone."""
    file = data_dir / "token"
    if file.exists():
        return file.read_text().strip()
    data_dir.mkdir(parents=True, exist_ok=True)
    token = secrets.token_urlsafe(24)
    descriptor = os.open(file, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600)
    with os.fdopen(descriptor, "w") as output:
        output.write(token)
    return token
