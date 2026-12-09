import socket

from app.services.email_wakeup import wake_email_worker


def test_missing_unix_socket_is_best_effort(monkeypatch):
    monkeypatch.delattr(socket, "AF_UNIX", raising=False)
    wake_email_worker()
