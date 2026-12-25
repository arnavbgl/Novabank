#!/usr/bin/env bash
# Build the Angular frontend, then all Spring Boot microservices.
set -euo pipefail
cd "$(dirname "$0")"
echo "==> Building Angular frontend"
(cd ui && npm ci && npm run build)
APP_JS="services/gateway-service/src/main/resources/static/app.js"
if [ ! -s "$APP_JS" ]; then
  echo "ERROR: Angular build did not produce $APP_JS (missing or empty)." >&2
  echo "The gateway would serve a blank page. Fix the UI build above and re-run ./build.sh." >&2
  exit 1
fi
echo "==> Frontend bundle OK: $APP_JS ($(wc -c < "$APP_JS" | tr -d ' ') bytes)"
echo "==> Building microservices (tests included)"
mvn -q verify
echo "Build complete. Start the demo with ./start.sh"
