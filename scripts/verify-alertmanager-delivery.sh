#!/usr/bin/env bash
set -Eeuo pipefail

test_dir="$(mktemp -d)"
receiver_pid=""
alertmanager_container="medicare-alertmanager-delivery-test-$$"
python_bin="${PYTHON_BIN:-python3}"
receiver_ready=false
alertmanager_ready=false

cleanup() {
  if [[ -n "$receiver_pid" ]]; then
    kill "$receiver_pid" >/dev/null 2>&1 || true
    wait "$receiver_pid" >/dev/null 2>&1 || true
  fi
  docker rm -f "$alertmanager_container" >/dev/null 2>&1 || true
  rm -rf "$test_dir"
}
trap cleanup EXIT

pick_port() {
  "$python_bin" -c 'import socket; s=socket.socket(); s.bind(("127.0.0.1", 0)); print(s.getsockname()[1]); s.close()'
}

receiver_port="$(pick_port)"
alertmanager_port="$(pick_port)"
receiver_script="$test_dir/receiver.py"
config_file="$test_dir/alertmanager.yml"
alert_file="$test_dir/alert.json"
received_file="$test_dir/received.json"
docker_config_file="$(cygpath -m "$config_file" 2>/dev/null || printf '%s' "$config_file")"

cat > "$receiver_script" <<'PY'
import sys
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

output_path = sys.argv[1]
port = int(sys.argv[2])


class Receiver(BaseHTTPRequestHandler):
    def do_GET(self):
        self.send_response(200)
        self.end_headers()

    def do_POST(self):
        length = int(self.headers.get("Content-Length", "0"))
        body = self.rfile.read(length)
        with open(output_path, "wb") as output:
            output.write(body)
        self.send_response(200)
        self.end_headers()

    def log_message(self, *_args):
        return


ThreadingHTTPServer(("127.0.0.1", port), Receiver).serve_forever()
PY

cat > "$config_file" <<YAML
global:
  resolve_timeout: 1m
route:
  receiver: delivery-test
  group_wait: 1s
  group_interval: 1s
  repeat_interval: 1h
receivers:
  - name: delivery-test
    webhook_configs:
      - url: http://host.docker.internal:${receiver_port}/
        send_resolved: false
YAML

cat > "$alert_file" <<'JSON'
[
  {
    "labels": {
      "alertname": "MediCareSyntheticDeliveryTest",
      "service": "monitoring-test",
      "severity": "info"
    },
    "annotations": {
      "summary": "Synthetic Alertmanager delivery verification"
    },
    "startsAt": "2026-01-01T00:00:00Z"
  }
]
JSON

"$python_bin" "$receiver_script" "$received_file" "$receiver_port" >/dev/null 2>&1 &
receiver_pid=$!

for _ in $(seq 1 20); do
  if curl --fail --silent "http://127.0.0.1:${receiver_port}/" >/dev/null; then
    receiver_ready=true
    break
  fi
  sleep 1
done

if [[ "$receiver_ready" != true ]]; then
  echo "Synthetic webhook receiver did not become ready" >&2
  exit 1
fi

MSYS_NO_PATHCONV=1 docker run --detach --rm \
  --name "$alertmanager_container" \
  --add-host host.docker.internal:host-gateway \
  --publish "127.0.0.1:${alertmanager_port}:9093" \
  --tmpfs /alertmanager \
  --volume "$docker_config_file:/etc/alertmanager/alertmanager.yml:ro" \
  --entrypoint /bin/alertmanager \
  prom/alertmanager:v0.27.0 \
  --config.file=/etc/alertmanager/alertmanager.yml \
  --storage.path=/alertmanager \
  --web.listen-address=0.0.0.0:9093 >/dev/null

for _ in $(seq 1 30); do
  if curl --fail --silent "http://127.0.0.1:${alertmanager_port}/-/ready" >/dev/null; then
    alertmanager_ready=true
    break
  fi
  sleep 1
done

if [[ "$alertmanager_ready" != true ]]; then
  docker logs "$alertmanager_container" >&2 || true
  echo "Alertmanager did not become ready" >&2
  exit 1
fi

curl --fail --silent --show-error \
  --header 'Content-Type: application/json' \
  --data-binary "@$alert_file" \
  "http://127.0.0.1:${alertmanager_port}/api/v2/alerts" >/dev/null

for _ in $(seq 1 30); do
  if [[ -s "$received_file" ]]; then
    break
  fi
  sleep 1
done

if [[ ! -s "$received_file" ]]; then
  docker logs "$alertmanager_container" >&2 || true
  echo "Alertmanager webhook delivery verification failed" >&2
  exit 1
fi

"$python_bin" - "$received_file" <<'PY'
import json
import sys

with open(sys.argv[1], encoding="utf-8") as source:
    payload = json.load(source)

alerts = payload.get("alerts", [])
if not any(
    alert.get("labels", {}).get("alertname") == "MediCareSyntheticDeliveryTest"
    for alert in alerts
):
    raise SystemExit("Synthetic alert was not present in the delivered webhook payload")

print("Alertmanager webhook delivery verification passed")
PY
