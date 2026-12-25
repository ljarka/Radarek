<p align="center"><img src="docs/logo.png" width="128" alt=""></p>

# Radarek

Prywatna aplikacja na Androida, która szuka tanich lotów, zapamiętuje ceny i daje znać o okazjach.

- **Szukaj** z wielu lotnisk naraz (domyślnie Poznań, Warszawa i Berlin), do wybranych miast albo dokądkolwiek.
- **Oceń cenę:** każdy lot ma podpowiedź, czy to okazja, z uzasadnieniem z zebranej historii cen.
- **Obserwuj:** gwiazdka dodaje lot do ulubionych, a reguły pilnują całych kierunków i wysyłają powiadomienia.
- **Własny serwer** (opcjonalny) sprawdza ceny przez całą dobę: [server/README.md](server/README.md).
- **Pomysły** na aplikację zapisujesz w niej samej, a serwer trzyma ich listę.

| Szukaj | Wyniki | Szczegóły |
|---|---|---|
| ![](docs/screens/search.png) | ![](docs/screens/results.png) | ![](docs/screens/details.png) |

## Skąd są ceny

| Źródło | Stan |
|---|---|
| Ryanair | Automatycznie, `EXPERIMENTAL`: napisane na podstawie publicznych opisów, niesprawdzone jeszcze na żywej odpowiedzi |
| Aviasales (Travelpayouts) | Serwer z darmowym tokenem: ceny Wizz Air, LOT, easyJet i wielu innych, zwykle sprzed 1–2 dni, `EXPERIMENTAL` |
| Wizz Air | Link do strony; na serwerze opcjonalnie przez przeglądarkę, `EXPERIMENTAL` |
| LOT, Google Flights | Tylko link, cenę możesz wpisać ręcznie |

Aplikacja nie zgaduje cen. Gdy źródło odmówi albo zmieni format, pokaże to w Ustawieniach i w Alertach. Jak sprawdzić
źródło na żywo i jak bezpiecznie dodać linię: [docs/SOURCES.md](docs/SOURCES.md).

## Instalacja przez Obtainium

Otwórz na telefonie: [dodaj Radarka do Obtainium](https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/ljarka/Radarek),
albo w Obtainium wybierz „Dodaj aplikację” i wklej `https://github.com/ljarka/Radarek`.

### Pierwsze wydanie: klucz podpisu

Aktualizacje muszą być podpisane tym samym kluczem. Zrób go raz na swoim komputerze i **zachowaj kopię pliku i hasła**:

```bash
keytool -genkeypair -keystore ~/radarek-release.jks -alias radarek -keyalg RSA -keysize 4096 -validity 10000
base64 < ~/radarek-release.jks | gh secret set APP_KEYSTORE_BASE64 --repo ljarka/Radarek
gh secret set APP_KEYSTORE_PASSWORD --repo ljarka/Radarek
gh secret set APP_KEY_ALIAS --repo ljarka/Radarek --body radarek
gh secret set APP_KEY_PASSWORD --repo ljarka/Radarek
```

Przy `APP_KEY_PASSWORD` podaj to samo hasło co przy `APP_KEYSTORE_PASSWORD`.

### Każde wydanie

```bash
git tag v0.1.0 && git push origin v0.1.0
```

[Release](.github/workflows/release.yml) zbuduje podpisany APK i opublikuje go na GitHubie, a Obtainium sam go znajdzie.

## Dla programistów i agentów

Kotlin, Jetpack Compose, Material 3, Hilt, Room, WorkManager, wiele modułów. Zacznij od [AGENTS.md](AGENTS.md).

```bash
./scripts/verify.sh                    # to samo co CI: styl, testy, zrzuty ekranu, lint, APK
./gradlew :app:installDebug            # instalacja na podłączonym telefonie
cd server && python -m unittest discover -s tests -t .
```

Potrzebne: JDK 21 i Android SDK 37. Projekt powstał z szablonu
[agentic-app-development-template](https://github.com/ljarka/agentic-app-development-template).
