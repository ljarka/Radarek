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
    ignav_limit: int
    ignav_daily: int

    @property
    def database(self) -> Path:
        return self.data_dir / "radarek.db"

    @property
    def travelpayouts_file(self) -> Path:
        return self.data_dir / "travelpayouts"

    def travelpayouts_token(self) -> str | None:
        """Typed in by the owner with `start.sh --travelpayouts`; without it that source is off."""
        return _read_secret(self.travelpayouts_file)

    @property
    def ignav_file(self) -> Path:
        return self.data_dir / "ignav"

    def ignav_key(self) -> str | None:
        """Typed in by the owner with `start.sh --ignav`; without it nothing is asked there."""
        return _read_secret(self.ignav_file)

    @property
    def bluepillow_file(self) -> Path:
        return self.data_dir / "bluepillow"

    def bluepillow_key(self) -> str | None:
        """Made with `start.sh --stays`; without it nothing is asked about stays."""
        return _read_secret(self.bluepillow_file)

    @staticmethod
    def from_env(env=os.environ) -> "Config":
        return Config(
            data_dir=Path(env.get("RADAREK_DATA", "/data")),
            port=int(env.get("RADAREK_PORT", "8787")),
            # Airlines are asked politely: never more often than every hour.
            interval_hours=max(1.0, float(env.get("RADAREK_INTERVAL_HOURS", "3"))),
            ryanair=env.get("RADAREK_RYANAIR", "1") == "1",
            wizzair=env.get("RADAREK_WIZZAIR", "0") == "1",
            # 1000 requests are free, once; the test took 45 of them. More than that costs money.
            ignav_limit=int(env.get("RADAREK_IGNAV_LIMIT", "900")),
            ignav_daily=int(env.get("RADAREK_IGNAV_DAILY", "20")),
        )


def access_token(data_dir: Path) -> str:
    """The key the app must send. Made on the first start, so that the server is never open to anyone."""
    file = data_dir / "token"
    if file.exists():
        return file.read_text().strip()
    data_dir.mkdir(parents=True, exist_ok=True)
    token = secrets.token_urlsafe(24)
    _write_secret(file, token, os.O_EXCL)
    return token


def _read_secret(file: Path) -> str | None:
    return (file.read_text().strip() or None) if file.exists() else None


def save_secret(file: Path, text: str) -> None:
    _write_secret(file, text, os.O_TRUNC)


def _write_secret(file: Path, text: str, how: int) -> None:
    """Readable only by the server."""
    descriptor = os.open(file, os.O_WRONLY | os.O_CREAT | how, 0o600)
    with os.fdopen(descriptor, "w") as output:
        output.write(text)
