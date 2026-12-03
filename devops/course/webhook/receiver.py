"""Course branch webhook receiver. Python 3.9+; standard library only."""
import base64
import getpass
import hashlib
import hmac
import http.client
import json
import os
from pathlib import Path
import sqlite3
from http.server import BaseHTTPRequestHandler, HTTPServer

REPO = 'Gurlpwr/student-management'
REF = 'refs/heads/feature/course-management'
PATH = '/github/course'
JOB = '/job/pipeline-course-management/build'
MAX_BYTES = 25 * 1024 * 1024


def classify(body, signature, event, secret):
    expected = 'sha256=' + hmac.new(secret, body, hashlib.sha256).hexdigest()
    if not hmac.compare_digest(expected, signature or ''):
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


def main():
    secret = (os.environ.pop('COURSE_WEBHOOK_SECRET', None) or getpass.getpass('GitHub webhook secret: ')).encode('utf-8')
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
            status, message = classify(body, self.headers.get('X-Hub-Signature-256'),
                                       self.headers.get('X-GitHub-Event'), secret)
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
    server = HTTPServer(('127.0.0.1', 8787), Handler)
    print('Listening on http://127.0.0.1:8787/github/course; Ctrl+C to stop.', flush=True)
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        pass
    finally:
        server.server_close()
        db.close()


if __name__ == '__main__':
    main()
