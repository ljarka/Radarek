"""`python -m radarek serve | token | travelpayouts | ignav [--usage] | stays | ideas | idea <id> <status> [reply]`"""

import argparse
import getpass
import logging
import threading

from .config import Config, access_token, save_secret
from .store import STATUSES, Store


def serve(config: Config) -> None:
    import waitress

    from .api import create_app
    from .combine import Combiner
    from .scanner import Scanner
    from .sources.bluepillow import BluePillow
    from .sources.ignav import Ignav
    from .sources.ryanair import Ryanair
    from .sources.travelpayouts import RYANAIR_GROUP, Travelpayouts
    from .sources.wizzair import WizzAir
    from .stay_scan import StayScanner
    from .stays import Stays

    logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(message)s")
    store = Store(config.database)
    token = config.travelpayouts_token()
    ryanair, wizzair = Ryanair(), WizzAir()
    skip = RYANAIR_GROUP if config.ryanair else frozenset()
    cached = Travelpayouts(token or "", skip=skip)
    key = config.ignav_key()
    live = Ignav(key or "", store, config.ignav_limit, config.ignav_daily, skip)
    switches = ((ryanair, config.ryanair), (cached, token is not None), (wizzair, config.wizzair))
    active = [source for source, on in switches if on]
    combiner = Combiner(ryanair if config.ryanair else None, cached if token else None)
    scanner = Scanner(store, active, config.interval_hours, combiner, live if key else None)
    threading.Thread(target=scanner.run_forever, name="scanner", daemon=True).start()
    pillow = config.bluepillow_key()
    stays = StayScanner(Stays([BluePillow(pillow)] if pillow else [], store))
    if pillow:
        threading.Thread(target=stays.run_forever, name="stays", daemon=True).start()
    app = create_app(store, scanner, access_token(config.data_dir), [ryanair, cached, live, wizzair], stays)
    logging.info("Ready. Show the key for the app with: docker compose exec radarek python -m radarek token")
    # The limit counts before the key is checked, so a stranger cannot fill the disk or keep connections for long.
    waitress.serve(
        app, host="0.0.0.0", port=config.port, threads=8, ident=None,
        max_request_body_size=1_000_000, channel_timeout=60,
    )


def ask_for_travelpayouts(config: Config) -> str | None:
    """Saves the token that the owner types in, once the service accepts it. Returns what went wrong."""
    from datetime import timedelta

    from .model import now_utc
    from .sources.base import SourceError
    from .sources.travelpayouts import Travelpayouts

    token = getpass.getpass("Wklej token Travelpayouts i naciśnij Enter (nie będzie widoczny): ").strip()
    if not token.isalnum():
        return "To nie wygląda na token: ma same litery i cyfry. Nic nie zmieniono."
    today = now_utc().date()
    try:
        flights = Travelpayouts(token).one_ways("WAW", None, today + timedelta(days=30), 1, today)
    except SourceError as error:
        return f"Token nie działa ({error}). Nic nie zmieniono."
    save_secret(config.travelpayouts_file, token)
    print(f"Token działa, próbne pytanie o Warszawę dało loty: {len(flights)}. Zapisany tylko na tym serwerze.")
    return None


def ask_for_ignav(config: Config) -> str | None:
    """Saves the key that the owner types in, once the service accepts it. Returns what went wrong."""
    from datetime import timedelta

    from .model import now_utc
    from .sources.base import SourceError
    from .sources.ignav import Ignav, LimitReached

    key = getpass.getpass("Wklej klucz Ignav i naciśnij Enter (nie będzie widoczny): ").strip()
    if not key or not key.isascii() or not key.isprintable() or " " in key:
        return "To nie wygląda na klucz. Nic nie zmieniono."
    depart = now_utc().date() + timedelta(days=30)
    source = Ignav(key, Store(config.database), config.ignav_limit, config.ignav_daily)
    try:
        source.ask_anything(depart, depart + timedelta(days=3))
    except SourceError as error:
        return f"Klucz nie działa ({error}). Nic nie zmieniono."
    except LimitReached:
        return "Limit zapytań do Ignav jest wyczerpany. Nic nie zmieniono."
    save_secret(config.ignav_file, key)
    print("Klucz działa. Zapisany tylko na tym serwerze.")
    return None


def turn_on_stays(config: Config) -> str | None:
    """Gets a free key for prices of stays, once. Returns what went wrong."""
    from datetime import timedelta

    from .model import now_utc
    from .sources.base import SourceError
    from .sources.bluepillow import BluePillow, new_key
    from .stays import AREAS, BOX_KM, Party

    store, key = Store(config.database), config.bluepillow_key()
    try:
        if key is None:
            key = new_key()
            save_secret(config.bluepillow_file, key)
        party = Party(now_utc().date() + timedelta(days=30), 2, 2)
        found = BluePillow(key).in_box(AREAS["tatry"].box.tiles(BOX_KM)[0], party)
    except SourceError as error:
        if error.http_code in (401, 403):
            # Another key would only go around the refusal.
            store.set_stay_block(BluePillow.id, now_utc())
            return "Blue Pillow zablokował klucz tego serwera. Noclegi stoją, zebrane ceny zostają, loty działają dalej."
        return f"Blue Pillow nie odpowiada ({error}). Spróbuj później."
    store.set_stay_block(BluePillow.id, None)
    print(f"Noclegi działają, próbne pytanie o Tatry dało miejsca: {len(found)}. Ceny całej Polski zbiorą się w około godzinę.")
    return None


def print_ignav_usage(config: Config) -> None:
    from .model import now_utc
    from .sources.ignav import WARSAW, Ignav

    if config.ignav_key() is None:
        return
    total, today = Store(config.database).spent(Ignav.id, now_utc().astimezone(WARSAW).date())
    print(f"Ignav: zapytań {total} z {config.ignav_limit}, dzisiaj {today} z {config.ignav_daily}.")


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
    commands.add_parser("travelpayouts", help="type in the token that turns on the prices from Aviasales")
    ignav = commands.add_parser("ignav", help="type in the key that turns on live prices from Ignav")
    ignav.add_argument("--usage", action="store_true", help="only show how many requests were used")
    commands.add_parser("stays", help="turn on prices of places to stay from Blue Pillow")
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
    elif arguments.command == "travelpayouts":
        problem = ask_for_travelpayouts(config)
        if problem:
            parser.exit(1, problem + "\n")
    elif arguments.command == "stays":
        problem = turn_on_stays(config)
        if problem:
            parser.exit(1, problem + "\n")
    elif arguments.command == "ignav" and arguments.usage:
        print_ignav_usage(config)
    elif arguments.command == "ignav":
        problem = ask_for_ignav(config)
        if problem:
            parser.exit(1, problem + "\n")
    elif arguments.command == "ideas":
        print_ideas(Store(config.database))
    elif not Store(config.database).answer_idea(arguments.id, arguments.status, arguments.reply):
        parser.exit(1, "No single idea with this id\n")


if __name__ == "__main__":
    main()
