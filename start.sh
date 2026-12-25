#!/usr/bin/env bash
# Start all NovaBank microservices locally. Ctrl+C stops everything.
set -uo pipefail
cd "$(dirname "$0")"
mkdir -p data logs
declare -a PIDS=()
start() {
  local name=$1 jar=$2
  if [ ! -f "$jar" ]; then
    echo "Missing $jar - run ./build.sh first" >&2
    exit 1
  fi
  echo "Starting $name"
  java -jar "$jar" > "logs/$name.log" 2>&1 &
  PIDS+=($!)
}
cleanup() {
  echo
  echo "Stopping NovaBank..."
  for pid in "${PIDS[@]}"; do kill "$pid" 2>/dev/null || true; done
  wait 2>/dev/null || true
}
trap cleanup EXIT INT TERM

# Fail fast if the gateway jar was built without the Angular bundle: the site
# would otherwise load as a blank white screen with no obvious cause.
GATEWAY_JAR="services/gateway-service/target/gateway-service-2.0.0.jar"
if [ -f "$GATEWAY_JAR" ]; then
  if command -v unzip >/dev/null 2>&1; then
    JAR_LISTING=$(unzip -l "$GATEWAY_JAR" 2>/dev/null || true)
  elif command -v jar >/dev/null 2>&1; then
    JAR_LISTING=$(jar tf "$GATEWAY_JAR" 2>/dev/null || true)
  else
    JAR_LISTING=""
    echo "Warning: neither unzip nor jar found; cannot verify $GATEWAY_JAR contains static/app.js" >&2
  fi
  if [ -n "$JAR_LISTING" ] && ! printf '%s\n' "$JAR_LISTING" | grep -q 'static/app\.js'; then
    echo "ERROR: $GATEWAY_JAR does not contain static/app.js - the Angular frontend is missing." >&2
    echo "Rebuild everything with ./build.sh (UI first, then Maven), then run ./start.sh again." >&2
    exit 1
  fi
fi

start identity-service        services/identity-service/target/identity-service-2.0.0.jar
start customer-service        services/customer-service/target/customer-service-2.0.0.jar
start account-service         services/account-service/target/account-service-2.0.0.jar
start ledger-service          services/ledger-service/target/ledger-service-2.0.0.jar
start payment-service         services/payment-service/target/payment-service-2.0.0.jar
start loan-service            services/loan-service/target/loan-service-2.0.0.jar
start card-service            services/card-service/target/card-service-2.0.0.jar
start fixed-deposit-service   services/fixed-deposit-service/target/fixed-deposit-service-2.0.0.jar
start review-service          services/review-service/target/review-service-2.0.0.jar
start gateway-service         services/gateway-service/target/gateway-service-2.0.0.jar

echo "Waiting for services..."
for port in 8080 8081 8082 8083 8084 8085 8086 8087 8088 8089; do
  for i in $(seq 1 60); do
    if curl -sf "http://127.0.0.1:$port/health" >/dev/null 2>&1 || \
       curl -sf "http://127.0.0.1:$port/api/health" >/dev/null 2>&1; then
      break
    fi
    sleep 1
  done
done
echo
echo "NovaBank is running: http://localhost:8080"
echo "Demo logins (password DemoBank42!): customer@nova.test / employee@nova.test / admin@nova.test"
echo "See DEMO.md for the walkthrough. Press Ctrl+C to stop."
wait
