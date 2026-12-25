#!/usr/bin/env bash
# Starts or updates the server, then prints the address and the key to type into the app.
# Run it again at any time: prices, ideas and the key stay.
set -euo pipefail
cd "$(dirname "${BASH_SOURCE[0]}")"

as_root() { if [ "$(id -u)" -eq 0 ]; then "$@"; else sudo "$@"; fi; }
docker_cmd() { if docker info >/dev/null 2>&1; then docker "$@"; else as_root docker "$@"; fi; }

docker_cmd compose up -d --build --wait
port="$(docker_cmd compose port radarek 8787)"
port="${port##*:}"
key="$(docker_cmd compose exec -T radarek python -m radarek token)"

address=""
if command -v tailscale >/dev/null && tailscale status >/dev/null 2>&1; then
  # A port of its own, so other services shared through Tailscale stay as they are.
  # The first time it may print a link that turns HTTPS on, and wait for it.
  if as_root tailscale serve --bg --https=8787 "http://127.0.0.1:$port"; then
    name="$(tailscale status --json | sed -n 's/^ *"DNSName": "\(.*\)\.",*$/\1/p' | head -n 1)"
    address="https://$name:8787"
  fi
fi

echo
echo "Serwer Radarka działa. W aplikacji: Ustawienia, Twój serwer."
if [ -n "$address" ]; then
  echo "  Adres: $address"
else
  echo "  Adres: brakuje jeszcze połączenia z telefonem. Zainstaluj i zaloguj Tailscale na serwerze:"
  echo "      curl -fsSL https://tailscale.com/install.sh | sh && sudo tailscale up"
  echo "  i w telefonie na tym samym koncie, a potem uruchom ten skrypt jeszcze raz."
fi
echo "  Klucz: $key"
echo "Klucz działa jak hasło: nie wklejaj go do czatu."
