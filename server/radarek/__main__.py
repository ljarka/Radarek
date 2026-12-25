"""`python -m radarek serve | token | ideas | idea <id> <status> [reply]`"""

import argparse
import logging
import threading

from .config import Config, access_token
from .store import STATUSES, Store


def serve(config: Config) -> None:
    import waitress

    from .api import create_app
    from .scanner import Scanner
    from .sources.ryanair import Ryanair
    from .sources.wizzair import WizzAir

    logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(message)s")
    store = Store(config.database)
    ryanair, wizzair = Ryanair(), WizzAir()
    active = [source for source, on in ((ryanair, config.ryanair), (wizzair, config.wizzair)) if on]
    scanner = Scanner(store, active, config.interval_hours)
    threading.Thread(target=scanner.run_forever, name="scanner", daemon=True).start()
    app = create_app(store, scanner, access_token(config.data_dir), [ryanair, wizzair])
    logging.info("Ready. Show the key for the app with: docker compose exec radarek python -m radarek token")
    # The limit counts before the key is checked, so a stranger cannot fill the disk or keep connections for long.
    waitress.serve(
        app, host="0.0.0.0", port=config.port, threads=8, ident=None,
        max_request_body_size=1_000_000, channel_timeout=60,
    )


def print_ideas(store: Store) -> None:
    for idea in store.ideas():
        print(f"{idea['id'][:8]}  {idea['status']:<8}  {idea['createdAt'][:10]}  {idea['text']}")
        if idea["reply"]:
            print(f"          reply: {idea['reply']}")


def main() -> None:
    parser = argparse.ArgumentParser(prog="radarek")
    commands = parser.add_subparsers(dest="command", required=True)
    commands.add_parser("serve", help="run the server")
    commands.add_parser("token", help="show the key to type into the app")
    commands.add_parser("ideas", help="list the ideas sent from the app")
    answer = commands.add_parser("idea", help="answer one idea")
    answer.add_argument("id", help="the first characters of its id")
    answer.add_argument("status", type=str.upper, choices=STATUSES)
    answer.add_argument("reply", nargs="?", help="a sentence shown under the idea in the app")
    arguments = parser.parse_args()
    config = Config.from_env()
    if arguments.command == "serve":
        serve(config)
    elif arguments.command == "token":
        print(access_token(config.data_dir))
    elif arguments.command == "ideas":
        print_ideas(Store(config.database))
    elif not Store(config.database).answer_idea(arguments.id, arguments.status, arguments.reply):
        parser.exit(1, "No single idea with this id\n")


if __name__ == "__main__":
    main()
