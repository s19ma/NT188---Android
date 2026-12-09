from datetime import datetime, timezone
from types import SimpleNamespace
from unittest.mock import Mock
from uuid import uuid4

from app.api.v1.endpoints.progress import upsert_my_video_progress
from app.schemas.progress import LearningProgressUpdate


def test_rewatching_does_not_erase_a_completed_video():
    user_id, video_id = uuid4(), uuid4()
    video = SimpleNamespace(id=video_id, title="Example")
    row = SimpleNamespace(user_id=user_id, video_id=video_id, position_ms=5000,
                          is_completed=True, last_watched_at=datetime.now(timezone.utc),
                          updated_at=datetime.now(timezone.utc), video=video)
    db = Mock()
    db.scalar.side_effect = [video, row]

    result = upsert_my_video_progress(
        video_id, LearningProgressUpdate(position_ms=1000, is_completed=False),
        db, SimpleNamespace(id=user_id),
    )

    assert result.is_completed is True
    assert result.position_ms == 1000
    assert db.execute.call_count == 1  # lock only; no duplicate completion event
    db.commit.assert_called_once()
