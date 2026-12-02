#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
export PATH="$HOME/.foundry/bin:$PATH"

ANVIL_PORT="${ANVIL_PORT:-8545}"
API_PORT="${ANVIL_API_PORT:-18081}"
INDEXER_PORT="${ANVIL_INDEXER_PORT:-18085}"
RPC="http://127.0.0.1:$ANVIL_PORT"
KEY="${ANVIL_PRIVATE_KEY:-0xac0974bec39a17e36ba4a6b4d238ff944bacb478cbed5efcae784d7bf4f2ff80}"
TREASURY="${ANVIL_TREASURY:-0x70997970C51812dc3A010C7d01b50e0d17dc79C8}"
FEE_BPS="${ANVIL_FEE_BPS:-500}"
TMP="$(mktemp -d "${TMPDIR:-/tmp}/tidemall-anvil.XXXXXX")"
STARTED_ANVIL=false
ANVIL_PID=""
MOBILE_PID=""
INDEXER_PID=""

cleanup() {
  [[ -n "$INDEXER_PID" ]] && kill "$INDEXER_PID" 2>/dev/null || true
  [[ -n "$MOBILE_PID" ]] && kill "$MOBILE_PID" 2>/dev/null || true
  if [[ "$STARTED_ANVIL" == "true" && -n "$ANVIL_PID" ]]; then
    kill "$ANVIL_PID" 2>/dev/null || true
  fi
  rm -rf "$TMP"
}
trap cleanup EXIT

for command in anvil forge cast java node jq; do
  command -v "$command" >/dev/null || { echo "[e2e-anvil] missing $command" >&2; exit 1; }
done
pg_isready -h localhost -p 5432 >/dev/null || { echo "[e2e-anvil] PostgreSQL is not running" >&2; exit 1; }

if ! curl -fsS -X POST -H 'content-type: application/json' \
  --data '{"jsonrpc":"2.0","id":1,"method":"eth_chainId","params":[]}' "$RPC" >/dev/null; then
  echo "[e2e-anvil] starting anvil on $ANVIL_PORT"
  anvil --chain-id 31337 --port "$ANVIL_PORT" --block-time 1 \
    ${ANVIL_FORK_URL:+--fork-url "$ANVIL_FORK_URL"} > "$TMP/anvil.log" 2>&1 &
  STARTED_ANVIL=true
  ANVIL_PID=$!
  for _ in $(seq 1 30); do
    curl -fsS -X POST -H 'content-type: application/json' \
      --data '{"jsonrpc":"2.0","id":1,"method":"eth_chainId","params":[]}' "$RPC" >/dev/null && break
    sleep 1
  done
fi

echo "[e2e-anvil] deploying MockUSDT and MallPaymentRouter"
USDT=$(forge create "$ROOT/contracts/src/mock/MockUSDT.sol:MockUSDT" \
  --root "$ROOT/contracts" --private-key "$KEY" --rpc-url "$RPC" --broadcast --json | jq -r .deployedTo)
ROUTER=$(forge create "$ROOT/contracts/src/MallPaymentRouter.sol:MallPaymentRouter" \
  --root "$ROOT/contracts" --private-key "$KEY" --rpc-url "$RPC" --broadcast --json \
  --constructor-args "$USDT" "$TREASURY" "$FEE_BPS" 0 | jq -r .deployedTo)
echo "[e2e-anvil] USDT=$USDT ROUTER=$ROUTER"

JWT_SECRET="${E2E_JWT_SECRET:-e2e-only-secret-change-me-32-bytes-min}"
cd "$ROOT/platform"
JWT_SECRET="$JWT_SECRET" SERVER_PORT="$API_PORT" CHAIN_ID=31337 \
  USDT_ADDRESS="$USDT" PAYMENT_ROUTER_ADDRESS="$ROUTER" CHAIN_CONFIRMATIONS=1 \
  PAYMENT_ENABLED=true java -jar apps/mall-api-mobile/target/app.jar > "$TMP/mobile.log" 2>&1 &
MOBILE_PID=$!
JWT_SECRET="$JWT_SECRET" SERVER_PORT="$INDEXER_PORT" CHAIN_ENABLED=true CHAIN_ID=31337 \
  BSC_RPC_URL="$RPC" USDT_ADDRESS="$USDT" PAYMENT_ROUTER_ADDRESS="$ROUTER" \
  CHAIN_CONFIRMATIONS=1 CHAIN_POLL_INTERVAL_MS=1000 \
  java -jar apps/mall-chain-indexer/target/app.jar > "$TMP/indexer.log" 2>&1 &
INDEXER_PID=$!

for port in "$API_PORT" "$INDEXER_PORT"; do
  ready=false
  for _ in $(seq 1 60); do
    if curl -fsS "http://localhost:$port/actuator/health" 2>/dev/null | grep -q UP; then
      ready=true
      break
    fi
    sleep 1
  done
  if [[ "$ready" != "true" ]]; then
    echo "[e2e-anvil] service on $port failed to start" >&2
    tail -30 "$TMP/mobile.log" "$TMP/indexer.log" >&2 || true
    exit 1
  fi
done

echo "[e2e-anvil] paying an order through the local chain"
cd "$ROOT/web"
ANVIL_API_URL="http://localhost:$API_PORT/api/app/v1" ANVIL_RPC_URL="$RPC" \
  ANVIL_USDT_ADDRESS="$USDT" ANVIL_ROUTER_ADDRESS="$ROUTER" ANVIL_PRIVATE_KEY="$KEY" \
  node e2e/anvil-payment.mjs
