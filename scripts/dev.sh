#!/usr/bin/env bash
# Start the local development stack: PostgreSQL (Docker Compose), backend (8080), frontend (4200).
set -euo pipefail

cd "$(dirname "$0")/.."

# Never let the Angular CLI stop on its first-run analytics prompt in a background/non-interactive shell.
export NG_CLI_ANALYTICS=false

# shellcheck source=scripts/java-env.sh
source scripts/java-env.sh

if [ -f .env ]; then
  set -a
  # shellcheck disable=SC1091
  . ./.env
  set +a
fi

docker compose -f infra/compose/compose.yaml up -d db

cleanup() {
  trap - EXIT INT TERM
  # Stop both child processes when this script exits.
  kill $(jobs -p) 2>/dev/null || true
  wait 2>/dev/null || true
}
trap cleanup EXIT INT TERM

echo "Backend:  http://localhost:${SERVER_PORT:-8080}  (health: /actuator/health)"
echo "Frontend: http://localhost:4200  (proxies /api to the backend)"
echo "Press Ctrl+C to stop the backend and frontend. The database container keeps running; use 'make db-down' to stop it."

(cd backend && ./mvnw -q spring-boot:run) &
(cd frontend && npm start) &

wait
