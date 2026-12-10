"""Run separately from the API; no automatic retry of ambiguous SMTP sends."""
import os
import socket
import time
from collections.abc import Callable
from datetime import datetime, timezone
from app.db.database import SessionLocal
from app.services.email_outbox import mark_abandoned, process_one
from app.services.email_wakeup import WAKE_SOCKET


def run_worker(wait_for_work: Callable[[float], None]) -> None:
    retry_until = 0.0
    while True:
        try:
            processed_any = False
            with SessionLocal() as db:
                mark_abandoned(db, datetime.now(timezone.utc))
                while process_one(db):
                    processed_any = True
            # Check for delayed SMTP retries before allowing the database to idle.
            if processed_any:
                retry_until = time.monotonic() + 240
            wait_for_work(60 if time.monotonic() < retry_until else 600)
        except Exception:
            print("Email worker error; retrying database operation later", flush=True)
            time.sleep(60)


def main():
    # Windows does not support Unix-domain datagram sockets for wakeup.
    if os.name == "nt" or not hasattr(socket, "AF_UNIX"):
        run_worker(lambda timeout: time.sleep(min(timeout, 3)))
        return

    os.makedirs(os.path.dirname(WAKE_SOCKET), exist_ok=True)
    try:
        os.unlink(WAKE_SOCKET)
    except FileNotFoundError:
        pass
    with socket.socket(socket.AF_UNIX, socket.SOCK_DGRAM) as wakeup:
        wakeup.bind(WAKE_SOCKET)
        os.chmod(WAKE_SOCKET, 0o660)

        def wait_for_wakeup(timeout: float) -> None:
            wakeup.settimeout(timeout)
            try:
                wakeup.recv(128)
            except socket.timeout:
                pass

        run_worker(wait_for_wakeup)


if __name__ == "__main__":
    main()
