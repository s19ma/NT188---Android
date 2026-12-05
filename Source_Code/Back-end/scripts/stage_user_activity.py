"""Add user-activity statistics to a copy of the deployed admin router."""
from pathlib import Path
import sys

target, source = map(Path, sys.argv[1:])
existing = target.read_text(encoding="utf-8")
local = source.read_text(encoding="utf-8")
start, end = "def _user_activity():", "@router.get('/dictionary')"
if existing.count("@router.get('/user-activity')") or local.count(start) != 1 or local.count(end) != 1:
    raise RuntimeError("Unexpected router state")
snippet = local[local.index(start):local.index(end)]
prefix = "from datetime import datetime, timedelta, timezone\nfrom sqlalchemy import union_all\n"
target.write_text(existing + "\n" + prefix + "\n" + snippet, encoding="utf-8")
