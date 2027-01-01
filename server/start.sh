#!/usr/bin/env bash
# Starts or updates the server, then prints the address and the key to type into the app.
# Run it again at any time: prices, ideas and the key stay.
#
#   ./start.sh            reachable only for your own devices with Tailscale
#   ./start.sh --travelpayouts   also asks for the Travelpayouts token, which adds prices of many airlines
#   ./start.sh --ignav           also asks for the Ignav key, which checks the best prices live (limited requests)
#   ./start.sh --stays "Name=https://address" ["Name=https://address"]   also turns on places to stay: where prices
#                         are kept from, and where live searches go (asks for its key). Later just --stays checks them.
#   ./start.sh --public   reachable from the whole internet over HTTPS, protected by the key (Tailscale Funnel)
set -euo pipefail
cd "$(dirname "${BASH_SOURCE[0]}")"

as_root() { if [ "$(id -u)" -eq 0 ]; then "$@"; else sudo "$@"; fi; }
docker_cmd() { if docker info >/dev/null 2>&1; then docker "$@"; else as_root docker "$@"; fi; }

# Remembered, so that a later update keeps the server public.
if [ "${1:-}" = "--public" ] && ! grep -qs '^RADAREK_PUBLIC=1' .env; then echo 'RADAREK_PUBLIC=1' >> .env; fi
if grep -qs '^RADAREK_PUBLIC=1' .env; then command=funnel https=8443; else command=serve https=8787; fi

docker_cmd compose up -d --build --wait
# Typed in without being shown; kept only in the server's own volume.
case "${1:-}" in
  --travelpayouts | --ignav | --stays)
    docker_cmd compose exec radarek python -m radarek "${1#--}" "${@:2}"
    docker_cmd compose restart radarek
    docker_cmd compose up -d --wait
    ;;
esac
port="$(docker_cmd compose port radarek 8787)"
port="${port##*:}"
# Without a terminal it would swallow the commands pasted after this script, hence /dev/null.
key="$(docker_cmd compose exec -T radarek python -m radarek token </dev/null)"

address=""
if command -v tailscale >/dev/null && tailscale status >/dev/null 2>&1; then
  # A port of its own, so other services shared through Tailscale stay as they are.
  # The first time it may print a link that turns HTTPS or Funnel on, and wait for it.
  if as_root tailscale "$command" --bg "--https=$https" "http://127.0.0.1:$port"; then
    name="$(tailscale status --json | sed -n 's/^ *"DNSName": "\(.*\)\.",*$/\1/p' | head -n 1)"
    address="https://$name:$https"
  fi
fi

echo
echo "Serwer Radarka działa. W aplikacji: Ustawienia, Twój serwer."
if [ -n "$address" ]; then
  echo "  Adres: $address"
else
  echo "  Adres: brakuje jeszcze połączenia z telefonem. Zainstaluj i zaloguj Tailscale na serwerze:"
  echo "      curl -fsSL https://tailscale.com/install.sh | sh && sudo tailscale up --accept-dns=false"
  if [ "$command" = serve ]; then echo "  i w telefonie na tym samym koncie."; fi
  echo "  Potem uruchom ten skrypt jeszcze raz."
fi
echo "  Klucz: $key"
docker_cmd compose exec -T radarek python -m radarek ignav --usage </dev/null
echo "Klucz działa jak hasło: nie wklejaj go do czatu."
