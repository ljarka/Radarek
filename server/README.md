# Serwer Radarka

Sprawdza ceny przez całą dobę i przechowuje listę pomysłów z aplikacji. Działa w jednym kontenerze, z własną siecią,
wolumenem i limitem 256 MB pamięci i jednego rdzenia, więc nie rusza innych usług na tej samej maszynie.

## Instalacja (VPS albo własny komputer)

Potrzebny jest Docker z `docker compose`.

```bash
git clone https://github.com/ljarka/Radarek.git ~/radarek
~/radarek/server/start.sh
```

Skrypt buduje i uruchamia serwer, a na końcu wypisuje adres i klucz do wpisania w aplikacji. Jeśli jest
Tailscale, sam udostępnia przez niego serwer. Można go uruchamiać wielokrotnie, dane zostają.
Pozostałe komendy z tej strony wpisuj w katalogu `~/radarek/server`.

Serwer słucha tylko na `127.0.0.1:8787`, więc z internetu nikt go nie widzi. Jeśli port 8787 jest zajęty, utwórz
plik `.env` z linią `RADAREK_HOST_PORT=8788`.

### Ceny wielu linii (Travelpayouts)

Załóż darmowe konto na [travelpayouts.com](https://www.travelpayouts.com), skopiuj token (Profile, API token) i uruchom:

```bash
~/radarek/server/start.sh --travelpayouts
```

Skrypt zapyta o token, sprawdzi go i zapisze tylko na serwerze. To ceny z wyszukiwań innych osób na Aviasales, zwykle
sprzed doby lub dwóch, więc przed zakupem sprawdź je u linii. Wyłączenie:
`docker compose exec radarek rm /data/travelpayouts && docker compose restart radarek`.

### Noclegi

Adresy serwisów z cenami wpisujesz tylko na serwerze, w repozytorium ich nie ma. Pierwszy daje historię cen, drugi
(niekonieczny) bieżące ceny do wyszukiwarki:

```bash
~/radarek/server/start.sh --stays "Nazwa=https://adres" "Nazwa=https://adres"
```

Klucz do pierwszego serwer zakłada sobie sam, o klucz do drugiego zapyta (nie będzie go widać; pusty pomija ten serwis).
Nazwa, adres i klucz trafiają do pliku `/data/stays.json` na serwerze, a nazwę widać w aplikacji przy cenach.
Samo `start.sh --stays` sprawdza, czy zapisane źródło historii działa.

Raz dziennie serwer sprawdza ceny na osiem najbliższych weekendów w 12 regionach Polski i zapamiętuje jedną cenę dziennie.
Cen z wyszukiwarki nie zapisuje. Gdy drugi serwis nie odpowiada albo odrzuci klucz, szuka w pierwszym i mówi o tym w
aplikacji. Gdy klucz zablokuje pierwszy, serwer przestaje go pytać, a zebrane ceny i loty zostają. Wyłączenie noclegów:
`docker compose exec radarek rm /data/stays.json && docker compose restart radarek`.

### Sprawdzanie najlepszych cen na żywo (Ignav)

Klucz znajdziesz na [ignav.com/dashboard](https://ignav.com/dashboard). Uruchom:

```bash
~/radarek/server/start.sh --ignav
```

Serwer pyta Ignav o najtańsze loty z Aviasales, zanim trafią do telefonu, i szuka dalekich lotów, których nikt inny nie
znalazł. Darmowe jest pierwsze 1000 zapytań, dlatego serwer kończy na 900, a w ciągu dnia na 20. Potem działa dalej, tylko
bez Ignav. Ile zapytań zużył, pokazuje `start.sh` oraz:

```bash
cd ~/radarek/server && docker compose exec radarek python -m radarek ignav --usage
```

Licznik nie widzi zapytań wysłanych poza serwerem. Wyłączenie:
`docker compose exec radarek rm /data/ignav && docker compose restart radarek`.

## Połączenie z telefonem

### Zalecane: Tailscale (szyfrowane, działa też poza domem)

Zainstaluj [Tailscale](https://tailscale.com/download) na serwerze i w telefonie, na tym samym koncie. Potem uruchom
`start.sh` jeszcze raz: wypisze adres, np. `https://moj-vps.tailnet-nazwa.ts.net:8787`. Robi to komenda
`sudo tailscale serve --bg --https=8787 http://127.0.0.1:8787`.

Przy pierwszym użyciu Tailscale poda link do włączenia HTTPS. Osobny port 8787 nie koliduje z innymi usługami,
które mogą już używać `tailscale serve`.

### Publicznie, bez Tailscale w telefonie

```bash
~/radarek/server/start.sh --public
```

Tailscale jest wtedy potrzebny tylko na serwerze. Funkcja Funnel daje publiczny adres HTTPS, np.
`https://moj-vps.tailnet-nazwa.ts.net:8443`, bez otwierania portów w zaporze. Dostępu broni sam klucz: jest losowy
i długi, a bez niego serwer odpowiada tylko `401`. Publiczny dostęp wyłączysz tak: usuń `RADAREK_PUBLIC=1`
z pliku `.env` i wpisz `sudo tailscale funnel --https=8443 off`.

### Tylko w domowym Wi-Fi

W pliku `.env` wpisz adres komputera w sieci domowej, na przykład `RADAREK_BIND=192.168.1.20`, i uruchom
`docker compose up -d`. W aplikacji podaj `http://192.168.1.20:8787`.

Nie wystawiaj serwera na publiczny adres przez zwykłe `http`: klucz dałoby się wtedy podsłuchać. Masz domenę? Postaw
przed nim reverse proxy z HTTPS.

### W aplikacji

Ustawienia → Twój serwer → wpisz adres i klucz → „Zapisz i sprawdź połączenie” → włącz „Pobieraj ceny z serwera”.

## Na co dzień

```bash
docker compose logs --tail 50                    # co robił
docker compose exec radarek python -m radarek ideas   # pomysły z aplikacji
git pull && ./start.sh                           # aktualizacja
docker compose down                              # zatrzymanie, dane zostają
```

Kopia danych (ceny, klucz, pomysły):

```bash
docker compose cp radarek:/data ./radarek-kopia
```

## Ustawienia w pliku `.env`

| Zmienna | Domyślnie | Znaczenie |
|---|---|---|
| `RADAREK_BIND` | `127.0.0.1` | Adres, na którym słucha |
| `RADAREK_HOST_PORT` | `8787` | Port na maszynie |
| `RADAREK_INTERVAL_HOURS` | `3` | Co ile godzin powtarza każde wyszukiwanie, najmniej 1 |
| `RADAREK_WIZZAIR` | `0` | `1` włącza eksperymentalne sprawdzanie Wizz Air w przeglądarce |
| `RADAREK_IGNAV_LIMIT` | `900` | Najwięcej zapytań do Ignav w ogóle; powyżej 1000 są płatne |
| `RADAREK_IGNAV_DAILY` | `20` | Najwięcej zapytań do Ignav w ciągu dnia |
| `RADAREK_IMAGE` | `slim` | `browser` dla Wizz Air (obraz z Chromium) |
| `RADAREK_MEMORY` | `256m` | Limit pamięci; dla `browser` ustaw `1g` |

Wizz Air działa tylko dla konkretnych dat i lotniska docelowego, czyli dla monitorowanych ulubionych. Niczego nie
udaje i nie omija blokad: gdy strona odmówi, źródło robi przerwę, a aplikacja to pokaże.
