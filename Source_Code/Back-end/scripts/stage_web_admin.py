"""Prepare a production-compatible admin router without unrelated draft routes."""
from pathlib import Path
import sys

path = Path(sys.argv[1])
text = path.read_text(encoding="utf-8")
for start, end in [
    ("class VocabularyLevelUpdate(BaseModel):", "class VocabularyEdit(BaseModel):"),
    ("@router.patch('/vocabulary/{vocabulary_id}/cefr')", "def _response(video: Video)"),
    ('@router.delete("/videos/{video_id}", status_code=status.HTTP_204_NO_CONTENT)', '@router.get("/videos/{video_id}/summary", response_model=VideoSummaryResponse)'),
]:
    if text.count(start) != 1 or text.count(end) != 1:
        raise RuntimeError("Unexpected admin router; refusing to stage")
    a, b = text.index(start), text.index(end)
    if a >= b:
        raise RuntimeError("Unexpected route ordering; refusing to stage")
    text = text[:a] + text[b:]
path.write_text(text, encoding="utf-8")
