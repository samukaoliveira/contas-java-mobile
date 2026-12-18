#!/usr/bin/env bash
set -euo pipefail

root=$(cd "$(dirname "$0")/.." && pwd)
jar=${CONTAS_JAR:?Informe CONTAS_JAR com o caminho do JAR de testes do Contas Java}
test -f "$jar"
test -f "$root/app/build/outputs/apk/pilot/app-pilot.apk"
tmp=$(mktemp -d)
pid=
cleanup() {
  if [[ -n "$pid" ]]; then kill "$pid" 2>/dev/null || true; wait "$pid" 2>/dev/null || true; fi
  rm -rf "$tmp"
}
trap cleanup EXIT
SNFIN_TEST_PORT=$(python -c 'import socket; s=socket.socket(); s.bind(("127.0.0.1",0)); print(s.getsockname()[1]); s.close()')
export SNFIN_TEST_PORT SNFIN_TEST_DATABASE=disposable
export CONTAS_USERNAME=admin CONTAS_PASSWORD=123456 CONTAS_API_TOKEN=dev-test-only CONTAS_SPACES='[]'
java -jar "$jar" --server.address=127.0.0.1 --server.port="$SNFIN_TEST_PORT" \
  '--spring.datasource.url=jdbc:h2:mem:snfin;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1' \
  >"$tmp/server.log" 2>&1 &
pid=$!
ready=false
for ((i=0; i<60; i++)); do
  if ! kill -0 "$pid" 2>/dev/null; then break; fi
  if curl --noproxy '*' -fsS "http://127.0.0.1:$SNFIN_TEST_PORT/health" >/dev/null 2>&1; then ready=true; break; fi
  sleep 1
done
if [[ "$ready" != true ]]; then cat "$tmp/server.log"; exit 1; fi
python "$root/scripts/smoke.py"
