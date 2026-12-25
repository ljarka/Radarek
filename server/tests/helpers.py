from pathlib import Path

# The app's own fixtures: both sides must read and write the same JSON.
APP_FIXTURES = Path(__file__).parents[2] / "core/sources/src/test/resources"


def fixture(name: str) -> str:
    return (APP_FIXTURES / name).read_text()
