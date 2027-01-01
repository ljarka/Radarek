"""`python -m radarek serve | token | travelpayouts | ignav [--usage] | stays [...] | ideas | idea <id> <status> [reply]`"""

import argparse
import getpass
import logging
import threading

from .config import HISTORY, SEARCH, Config, StayService, access_token, save_secret
from .store import STATUSES, Store


def serve(config: Config) -> None:
    import waitress

    from .api import create_app
    from .combine import Combiner
    from .scanner import Scanner
    from .sources.history_stays import HistoryStays
    from .sources.ignav import Ignav
    from .sources.live_stays import LiveStays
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
    services = config.stay_services()
    history, search = services.get(HISTORY), services.get(SEARCH)
    sources = [HistoryStays(history)] if history else []
    stays = StayScanner(Stays(sources, store, LiveStays(search) if search and history else None))
    if history:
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


def _service(text: str) -> tuple[str, str] | None:
    """The name and the address from `Name=https://address`."""
    name, _, api = text.partition("=")
    name, api = name.strip(), api.strip().rstrip("/")
    good = 1 <= len(name) <= 40 and name.isprintable() and api.startswith("https://") and " " not in api
    return (name, api) if good else None


def turn_on_stays(config: Config, *typed: str | None) -> str | None:
    """Saves where prices of stays come from: first the history, then live searches. Returns what went wrong."""
    addresses = [_service(text) if text else None for text in typed]
    if any(text and not address for text, address in zip(typed, addresses)):
        return 'Podaj źródło tak: "Nazwa=https://adres". Nic nie zmieniono.'
    services = config.stay_services()
    return _turn_on_history(config, services, addresses[0]) or _turn_on_search(config, services, addresses[1])


def _turn_on_history(config: Config, services: dict, typed: tuple[str, str] | None) -> str | None:
    """Gets a free key of this service, once for one address."""
    from datetime import timedelta

    from .model import now_utc
    from .sources.base import SourceError
    from .sources.history_stays import HistoryStays, new_key
    from .stays import AREAS, BOX_KM, Party

    store, service = Store(config.database), services.get(HISTORY)
    if typed is None and service is None:
        return 'Podaj źródło cen: ./start.sh --stays "Nazwa=https://adres". Nic nie zmieniono.'
    try:
        if typed and (service is None or service.api != typed[1]):
            if store.stay_block(HistoryStays.id):
                # Another key would only go around the refusal.
                return f"{service.name if service else typed[0]} zablokował klucz tego serwera. Nic nie zmieniono."
            service = StayService(*typed, new_key(typed[1]))
        elif typed:
            service = StayService(*typed, service.key)
        services[HISTORY] = service
        config.save_stay_services(services)
        party = Party(now_utc().date() + timedelta(days=30), 2, 2)
        found = HistoryStays(service).in_box(AREAS["tatry"].box.tiles(BOX_KM)[0], party)
    except SourceError as error:
        if service and error.http_code in (401, 403):
            store.set_stay_block(HistoryStays.id, now_utc())
            return f"{service.name} zablokował klucz tego serwera. Zebrane ceny zostają, loty działają dalej."
        return f"{typed[0] if typed else service.name} nie odpowiada ({error}). Spróbuj później."
    store.set_stay_block(HistoryStays.id, None)
    print(f"{service.name} działa, próbne pytanie o Tatry dało miejsca: {len(found)}. Ceny całej Polski zbiorą się w około godzinę.")
    return None


def _turn_on_search(config: Config, services: dict, typed: tuple[str, str] | None) -> str | None:
    """Asks for the key of this service and saves it once the service accepts it."""
    from .sources.base import SourceError
    from .sources.live_stays import LiveStays

    if typed is None:
        return None
    key = getpass.getpass(f"Wklej klucz {typed[0]} i naciśnij Enter (nie będzie widoczny, pusty pomija): ").strip()
    if not key:
        print(f"{typed[0]} pominięte. Szukaj korzysta ze źródła historii.")
        return None
    if not key.isascii() or not key.isprintable() or " " in key:
        return "To nie wygląda na klucz. Szukaj korzysta ze źródła, które było."
    service = StayService(*typed, key)
    try:
        LiveStays(service).check()
    except SourceError as error:
        return f"Klucz {typed[0]} nie działa ({error}). Szukaj korzysta ze źródła, które było."
    services[SEARCH] = service
    config.save_stay_services(services)
    Store(config.database).set_stay_block(LiveStays.id, None)
    print(f"{typed[0]} działa. Klucz zapisany tylko na tym serwerze.")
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
    stays = commands.add_parser("stays", help="set where prices of places to stay come from")
    stays.add_argument("history", nargs="?", help='"Name=https://address" of the prices that are kept')
    stays.add_argument("search", nargs="?", help="the same for live searches; asks for its key")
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
        problem = turn_on_stays(config, arguments.history, arguments.search)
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
