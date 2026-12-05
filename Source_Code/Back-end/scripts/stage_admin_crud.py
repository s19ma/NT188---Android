"""Apply only the new CRUD routes to a copy of production's admin router."""
from pathlib import Path
import sys

target, source = map(Path, sys.argv[1:])
old, local = target.read_text(encoding="utf-8"), source.read_text(encoding="utf-8")
start = "@router.post('/dictionary', status_code=201)"
end = "@router.get('/quiz-attempts')"
if start in old or local.count(start) != 1 or local.count(end) != 1:
    raise RuntimeError("Unexpected router version")
snippet = local[local.index(start):local.index(end)]
prefix = "\nfrom sqlalchemy.exc import IntegrityError\nclass VocabularyCreate(VocabularyEdit):\n    lemma: str = Field(min_length=1, max_length=150)\n    part_of_speech: str | None = Field(default=None, max_length=50)\n\n"
target.write_text(old + prefix + snippet, encoding="utf-8")
