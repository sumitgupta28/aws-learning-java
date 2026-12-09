#!/usr/bin/env bash

set -euo pipefail

GATEWAY_URL="${GATEWAY_URL:-http://localhost:8080}"
PATH_TO_CALL="${PATH_TO_CALL:-/api/orders}"
USER_ID="${USER_ID:-customer-429-demo}"
REQUEST_COUNT="${REQUEST_COUNT:-25}"
DELAY_SECONDS="${DELAY_SECONDS:-0.05}"

if ! command -v curl >/dev/null 2>&1; then
  echo "curl is required but was not found." >&2
  exit 1
fi

printf 'Gateway: %s%s\nUserId: %s\nRequests: %s\n\n' \
  "$GATEWAY_URL" "$PATH_TO_CALL" "$USER_ID" "$REQUEST_COUNT"

first_limit_seen=false

for ((i=1; i<=REQUEST_COUNT; i++)); do
  response_file=$(mktemp)
  headers_file=$(mktemp)

  http_code=$(curl -sS \
    -D "$headers_file" \
    -o "$response_file" \
    -w '%{http_code}' \
    -H "X-User-Id: ${USER_ID}" \
    "${GATEWAY_URL}${PATH_TO_CALL}" || true)

  remaining=$(grep -i '^X-RateLimit-Remaining:' "$headers_file" | tr -d '\r' | cut -d' ' -f2- | xargs || true)
  replenish=$(grep -i '^X-RateLimit-Replenish-Rate:' "$headers_file" | tr -d '\r' | cut -d' ' -f2- | xargs || true)
  burst=$(grep -i '^X-RateLimit-Burst-Capacity:' "$headers_file" | tr -d '\r' | cut -d' ' -f2- | xargs || true)

  printf '#%02d  HTTP %-3s  remaining=%-4s replenish=%-4s burst=%-4s\n' \
    "$i" "${http_code:-000}" "${remaining:-n/a}" "${replenish:-n/a}" "${burst:-n/a}"

  if [[ "$http_code" == "429" && "$first_limit_seen" == false ]]; then
    first_limit_seen=true
    printf '\nFirst 429 response:\n'
    cat "$headers_file"
    printf '\nBody:\n'
    cat "$response_file"
    printf '\n'
  fi

  rm -f "$response_file" "$headers_file"

  if (( i < REQUEST_COUNT )) && [[ "$DELAY_SECONDS" != "0" ]]; then
    sleep "$DELAY_SECONDS"
  fi
done

if [[ "$first_limit_seen" == false ]]; then
  printf '\nNo 429 response was observed. Increase REQUEST_COUNT or reduce the delay.\n' >&2
  exit 2
fi
