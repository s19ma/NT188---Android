"""Run separately from the API; no automatic retry of ambiguous SMTP sends."""
import os
import socket
import time
from datetime import datetime, timezone
from app.db.database import SessionLocal
from app.services.email_outbox import mark_abandoned, process_one
from app.services.email_wakeup import WAKE_SOCKET


def main():
    os.makedirs(os.path.dirname(WAKE_SOCKET), exist_ok=True)
    try:
        os.unlink(WAKE_SOCKET)
    except FileNotFoundError:
        pass
    with socket.socket(socket.AF_UNIX, socket.SOCK_DGRAM) as wakeup:
        wakeup.bind(WAKE_SOCKET)
        os.chmod(WAKE_SOCKET, 0o660)
        retry_until = 0.0
        while True:
            try:
                processed_any = False
                with SessionLocal() as db:
                    mark_abandoned(db, datetime.now(timezone.utc))
                    while process_one(db):
                        processed_any = True
                # After processing a job, check again for delayed SMTP retries;
                # otherwise leave the database idle long enough to scale down.
                if processed_any:
                    retry_until = time.monotonic() + 240
                wakeup.settimeout(60 if time.monotonic() < retry_until else 600)
                try:
                    wakeup.recv(128)
                except socket.timeout:
                    pass
            except Exception:
                print("Email worker error; retrying database operation later", flush=True)
                time.sleep(60)


if __name__ == "__main__":
    main()
