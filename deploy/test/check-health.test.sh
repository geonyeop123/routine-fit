#!/usr/bin/env bash
# check-health.sh가 최상위 status가 UP이면 0, 아니면 1을 내는지 로컬 HTTP 서버로 검증한다.
set -euo pipefail

root="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
tmp="$(mktemp -d)"
server_pid=""
cleanup() {
  [ -z "$server_pid" ] || kill "$server_pid" >/dev/null 2>&1 || true
  rm -rf "$tmp"
}
trap cleanup EXIT

fail() { echo "실패: $1"; exit 1; }

free_port() {
  python3 -c 'import socket; s=socket.socket(); s.bind(("127.0.0.1",0)); print(s.getsockname()[1]); s.close()'
}

mkdir "$tmp/www"
printf '{"status":"UP"}' > "$tmp/www/up"
printf '{"status":"DOWN"}' > "$tmp/www/down"
printf '{"status":"DOWN","components":{"db":{"status":"UP"}}}' > "$tmp/www/nested"
# /flaky는 첫 요청에만 DOWN, 이후에는 UP을 돌려준다. 나머지는 정적 파일이다.
cat > "$tmp/server.py" <<'PY'
import http.server, os, sys
count = 0
class H(http.server.SimpleHTTPRequestHandler):
    def do_GET(self):
        global count
        if self.path == "/flaky":
            count += 1
            body = b'{"status":"UP"}' if count > 1 else b'{"status":"DOWN"}'
            self.send_response(200)
            self.send_header("Content-Length", str(len(body)))
            self.end_headers()
            self.wfile.write(body)
        else:
            super().do_GET()
    def log_message(self, *args):
        pass
os.chdir(sys.argv[2])
http.server.HTTPServer(("127.0.0.1", int(sys.argv[1])), H).serve_forever()
PY
port="$(free_port)"
python3 "$tmp/server.py" "$port" "$tmp/www" >/dev/null 2>&1 &
server_pid=$!
for _ in $(seq 1 50); do
  curl -fs "http://127.0.0.1:$port/up" >/dev/null 2>&1 && break
  sleep 0.1
done

# code <url> — check-health.sh의 종료 코드를 출력한다
code() {
  local rc=0
  HEALTH_ATTEMPTS=2 HEALTH_INTERVAL=0 bash "$root/deploy/check-health.sh" "$1" >/dev/null 2>&1 || rc=$?
  echo "$rc"
}

[ "$(code "http://127.0.0.1:$port/up")" = "0" ] || fail "UP 응답이면 exit 0이어야 한다"
[ "$(code "http://127.0.0.1:$port/down")" = "1" ] || fail "DOWN 응답이면 exit 1이어야 한다"
[ "$(code "http://127.0.0.1:$port/nested")" = "1" ] || fail "최상위가 DOWN이고 하위만 UP이면 exit 1이어야 한다"
[ "$(code "http://127.0.0.1:$port/flaky")" = "0" ] || fail "첫 시도 DOWN 뒤 UP이면 exit 0이어야 한다"
closed="$(free_port)"
[ "$(code "http://127.0.0.1:$closed/up")" = "1" ] || fail "닫힌 포트면 exit 1이어야 한다"

echo "check-health 테스트 통과"
