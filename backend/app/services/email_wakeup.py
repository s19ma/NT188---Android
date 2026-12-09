"""Best-effort local wakeup; the database remains the durable outbox."""
import logging
import os
import socket

logger = logging.getLogger(__name__)
WAKE_SOCKET = os.environ.get("EMAIL_WORKER_WAKE_SOCKET", "/run/english-video-email/wake.sock")


def wake_email_worker() -> None:
    if not hasattr(socket, "AF_UNIX"):
        logger.warning("Email worker wakeup unavailable; fallback polling will retry")
        return
    try:
        with socket.socket(socket.AF_UNIX, socket.SOCK_DGRAM) as client:
            client.settimeout(0.2)
            client.sendto(b"wake", WAKE_SOCKET)
    except OSError:
        # A bounded fallback poll handles missed signals and worker restarts.
        logger.warning("Email worker wakeup unavailable; fallback polling will retry")
