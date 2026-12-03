"""Course branch webhook receiver. Python 3.9+; standard library only."""
import argparse
import base64
import getpass
import hashlib
import hmac
import http.client
import json
import os
from pathlib import Path
import sqlite3
import re
import secrets
import subprocess
import threading
import urllib.request
import urllib.error
from urllib.parse import urlsplit
from http.server import BaseHTTPRequestHandler, HTTPServer

REPO = 'Gurlpwr/student-management'
REF = 'refs/heads/feature/course-management'
PATH = '/github/course'
JOB = '/job/pipeline-course-management/build'
MAX_BYTES = 25 * 1024 * 1024


def classify(body, signature, event, secret):
    expected = 'sha256=' + hmac.new(secret, body, hashlib.sha256).hexdigest()
    if not signature or not re.fullmatch(r'sha256=[0-9a-f]{64}', signature) or not hmac.compare_digest(expected, signature):
        return 403, 'Invalid signature'
    try:
        data = json.loads(body)
        repo = data['repository']['full_name']
    except (ValueError, KeyError, TypeError):
        return 400, 'Invalid payload'
    if not isinstance(repo, str) or repo.casefold() != REPO.casefold():
        return 403, 'Unexpected repository'
    if event == 'ping':
        return 200, 'Ping accepted'
    if event != 'push' or data.get('ref') != REF or data.get('deleted') is not False:
        return 200, 'Ignored event or branch'
    return 202, 'Trigger build'


def queue_build(auth):
    conn = http.client.HTTPConnection('127.0.0.1', 8082, timeout=5)
    try:
        conn.request('POST', JOB, body=b'', headers={'Authorization': auth})
        response = conn.getresponse()
        return response.status == 201
    finally:
        conn.close()


def signed_ping(url, secret):
    # Explicit direct connections: do not inherit Windows or environment proxies.
    body = json.dumps({'repository': {'full_name': REPO}, 'test': secrets.token_hex(8)}).encode('utf-8')
    signature = 'sha256=' + hmac.new(secret, body, hashlib.sha256).hexdigest()
    parsed = urlsplit(url)
    cls = http.client.HTTPSConnection if parsed.scheme == 'https' else http.client.HTTPConnection
    conn = cls(parsed.hostname, parsed.port, timeout=10)
    try:
        conn.request('POST', parsed.path or '/', body=body, headers={
            'Content-Type': 'application/json', 'X-GitHub-Event': 'ping',
            'X-Hub-Signature-256': signature, 'ngrok-skip-browser-warning': 'true'})
        response = conn.getresponse()
        payload = response.read(256).strip()
        known = {b'Ping accepted', b'Invalid signature', b'Unexpected repository',
                 b'Not found', b'Invalid payload', b'Invalid length',
                 b'Invalid payload size', b'Unsupported transfer encoding',
                 b'Incomplete body', b'Read timed out'}
        detail = payload.decode('ascii') if payload in known else 'Unexpected response body (not printed)'
        print(f'HTTP diagnostic: {parsed.hostname}:{parsed.port or (443 if parsed.scheme == "https" else 80)} -> {response.status} {detail}', flush=True)
        return response.status == 200 and payload == b'Ping accepted'
    except (OSError, http.client.HTTPException) as exc:
        print(f'HTTP diagnostic: {parsed.hostname} -> {type(exc).__name__}: {exc}', flush=True)
        return False
    finally:
        conn.close()


def self_test():
    expected = '757107ea0eb2509fc211221cce984b8a37570b6d7586c22c46f4379c8b043e17'
    actual = hmac.new(b"It's a Secret to Everybody", b'Hello, World!', hashlib.sha256).hexdigest()
    if not hmac.compare_digest(expected, actual):
        raise SystemExit('HMAC self-test failed')
    key = b'test-only-secret-01234567890123456789'
    body = json.dumps({'repository': {'full_name': REPO}}).encode()
    sig = 'sha256=' + hmac.new(key, body, hashlib.sha256).hexdigest()
    if classify(body, sig, 'ping', key)[0] != 200 or classify(body, sig, 'ping', b'wrong')[0] != 403:
        raise SystemExit('Receiver self-test failed')
    print('HMAC self-test PASSED (GitHub official test vector).', flush=True)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--setup', action='store_true', help='Generate a new secret and copy it to the Windows clipboard')
    parser.add_argument('--tunnel', help='Current ngrok HTTPS base URL for signed ping test')
    parser.add_argument('--self-test', action='store_true')
    args = parser.parse_args()
    self_test()
    if args.self_test:
        return
    tunnel = None
    if args.tunnel:
        parsed = urlsplit(args.tunnel)
        if parsed.scheme != 'https' or not parsed.hostname or parsed.username or parsed.password or parsed.path not in ('', '/') or parsed.query or parsed.fragment:
            raise SystemExit('Provide only the HTTPS tunnel base URL.')
        tunnel = args.tunnel.rstrip('/') + PATH
    if args.setup:
        if os.name != 'nt':
            raise SystemExit('--setup is for Windows only')
        value = secrets.token_hex(32)
        subprocess.run(['powershell.exe', '-NoProfile', '-Command', 'Set-Clipboard -Value ([Console]::In.ReadToEnd())'], input=value, text=True, check=True)
        print('NEW 64-character secret copied to clipboard. Do not copy any other text.', flush=True)
        print('GitHub: open YOUR webhook, Change secret, paste with Ctrl+V, click Update webhook.', flush=True)
        input('After saving the GitHub webhook, return here and press Enter: ')
        # Clear the clipboard only if it still contains the generated secret.
        try:
            current = subprocess.check_output(['powershell.exe', '-NoProfile', '-Command', '[Console]::Write((Get-Clipboard -Raw))'], text=True)
            if current == value:
                subprocess.run(['powershell.exe', '-NoProfile', '-Command', 'Set-Clipboard -Value ([string]::new([char]32, 1))'], check=False)
        except (OSError, subprocess.SubprocessError):
            pass
        secret = value.encode('utf-8')
        del value
        print('Receiver secret loaded directly from generator; no manual input.', flush=True)
    else:
        secret = getpass.getpass('GitHub webhook secret: ').encode('utf-8')
    if len(secret) < 32:
        raise SystemExit('Use a randomly generated secret of at least 32 characters.')
    user = input('Jenkins username [admin]: ').strip() or 'admin'
    token = getpass.getpass('Jenkins webhook API token: ')
    if not token:
        raise SystemExit('API token required.')
    auth = 'Basic ' + base64.b64encode(f'{user}:{token}'.encode()).decode('ascii')
    del token
    storage = Path(os.environ.get('LOCALAPPDATA', str(Path.home()))) / 'CourseManagement' / 'webhook'
    storage.mkdir(parents=True, exist_ok=True)
    db = sqlite3.connect(storage / 'deliveries.sqlite3')
    db.execute('CREATE TABLE IF NOT EXISTS accepted (digest TEXT PRIMARY KEY)')
    db.commit()

    class Handler(BaseHTTPRequestHandler):
        def setup(self):
            super().setup()
            self.connection.settimeout(5)

        def log_message(self, *_args):
            pass  # Do not log payload, signature, query or credentials.

        def reply(self, status, message):
            print(f'{status}: {message}', flush=True)
            data = (message + '\n').encode('utf-8')
            self.send_response(status)
            self.send_header('Content-Type', 'text/plain; charset=utf-8')
            self.send_header('Content-Length', str(len(data)))
            self.end_headers()
            self.wfile.write(data)

        def do_GET(self):
            self.reply(404, 'Not found')

        def do_POST(self):
            if self.path != PATH:
                return self.reply(404, 'Not found')
            if self.headers.get('Transfer-Encoding'):
                return self.reply(400, 'Unsupported transfer encoding')
            try:
                size = int(self.headers.get('Content-Length', '-1'))
            except ValueError:
                return self.reply(400, 'Invalid length')
            if not 0 < size <= MAX_BYTES:
                return self.reply(413, 'Invalid payload size')
            try:
                body = self.rfile.read(size)
            except (TimeoutError, OSError):
                return self.reply(408, 'Read timed out')
            if len(body) != size:
                return self.reply(400, 'Incomplete body')
            signature = self.headers.get('X-Hub-Signature-256')
            event = self.headers.get('X-GitHub-Event')
            status, message = classify(body, signature, event, secret)
            if message == 'Invalid signature':
                if not signature:
                    print('Diagnostic: X-Hub-Signature-256 header missing.', flush=True)
                elif not re.fullmatch(r'sha256=[0-9a-f]{64}', signature):
                    print('Diagnostic: X-Hub-Signature-256 format invalid.', flush=True)
                else:
                    print('Diagnostic: SHA256 header present, HMAC does not match raw request bytes.', flush=True)
            if status != 202:
                return self.reply(status, message)
            digest = hashlib.sha256(body).hexdigest()
            if db.execute('SELECT 1 FROM accepted WHERE digest=?', (digest,)).fetchone():
                return self.reply(200, 'Duplicate payload ignored')
            try:
                queued = queue_build(auth)
            except (OSError, http.client.HTTPException):
                queued = False
            if not queued:
                return self.reply(502, 'Jenkins did not confirm queueing; check job and token')
            db.execute('INSERT INTO accepted VALUES (?)', (digest,))
            db.commit()
            return self.reply(202, 'Course CI build accepted')

    # Single-threaded: prevents concurrent check-and-insert races.
    class ExclusiveHTTPServer(HTTPServer):
        allow_reuse_address = False
        allow_reuse_port = False

        def server_bind(self):
            import socket
            if os.name == 'nt':
                self.socket.setsockopt(
                    socket.SOL_SOCKET,
                    socket.SO_EXCLUSIVEADDRUSE,
                    1
                )
            super().server_bind()

    server = ExclusiveHTTPServer(('127.0.0.1', 8787), Handler)
    print(f'Receiver PID: {os.getpid()}', flush=True)
    print('Listening on http://127.0.0.1:8787/github/course; Ctrl+C to stop.', flush=True)
    print('Allowed repository: ' + REPO + ' | Branch: ' + REF, flush=True)
    def check_connections():
        local_ok = signed_ping('http://127.0.0.1:8787' + PATH, secret)
        print('LOCAL SIGNED PING: ' + ('PASSED' if local_ok else 'FAILED'), flush=True)
        if tunnel:
            tunnel_ok = signed_ping(tunnel, secret)
            print('NGROK SIGNED PING: ' + ('PASSED' if tunnel_ok else 'FAILED'), flush=True)
        print('Signed ping tests do not queue Jenkins builds.', flush=True)
    threading.Thread(target=check_connections, daemon=True).start()
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        pass
    finally:
        server.server_close()
        db.close()


if __name__ == '__main__':
    main()
