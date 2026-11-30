#!/usr/bin/env bash
# End-to-end check against a running deployment (kind in CI, or docker compose locally):
# a viewer reports playback progress through the API; it must travel
# API -> Kafka -> analytics -> MongoDB and come back via gRPC in "continue watching".
set -euo pipefail
BASE="${BASE:-http://localhost:8081}"

echo "waiting for the API behind $BASE"
for _ in $(seq 1 60); do
  curl -fsS "$BASE/api/public/titles" >/dev/null 2>&1 && break
  sleep 5
done

SLUG=$(curl -fsS "$BASE/api/public/titles" | jq -r '.content[0].slug')
EPISODE=$(curl -fsS "$BASE/api/public/titles/$SLUG" | jq -r '.episodes[0].id')
echo "using title $SLUG, episode $EPISODE"

EMAIL="e2e-$(date +%s)@reeldesk.test"
TOKEN=$(curl -fsS -X POST "$BASE/api/auth/register" -H 'Content-Type: application/json' \
  -d "{\"email\":\"$EMAIL\",\"password\":\"e2e-pass-123\",\"displayName\":\"E2E\"}" | jq -r .token)

CODE=$(curl -s -o /tmp/progress.json -w '%{http_code}' -X POST "$BASE/api/playback/episodes/$EPISODE/progress" \
  -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' -d '{"positionSeconds":42}')
[ "$CODE" = "202" ] || { echo "progress returned $CODE, expected 202: $(cat /tmp/progress.json)"; exit 1; }

for i in $(seq 1 30); do
  BODY=$(curl -fsS "$BASE/api/me/continue-watching" -H "Authorization: Bearer $TOKEN")
  if [ "$(echo "$BODY" | jq -r '.items[0].episodeId // empty')" = "$EPISODE" ]; then
    echo "continue-watching after ${i}x2s: $BODY"
    [ "$(echo "$BODY" | jq -r '.items[0].positionSeconds')" = "42" ] || { echo "wrong position"; exit 1; }
    echo "E2E OK: API -> Kafka -> analytics -> MongoDB -> gRPC -> API"
    exit 0
  fi
  sleep 2
done
echo "event never showed up in continue-watching; last response: $BODY"
exit 1
