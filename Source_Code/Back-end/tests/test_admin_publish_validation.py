from types import SimpleNamespace
from unittest.mock import Mock, patch
from uuid import uuid4

import pytest
from fastapi import HTTPException

from app.api.v1.endpoints.admin import update_video_status
from app.schemas.admin import VideoStatusUpdate


def test_status_update_cannot_publish_incomplete_video():
    video = SimpleNamespace(id=uuid4(), blob_name="pending/example.mp4",
                            thumbnail_blob_name=None, status="draft")
    db = Mock()
    db.scalar.side_effect = [video, None]
    with patch("app.api.v1.endpoints.admin.azure_storage.blob_exists") as exists:
        with pytest.raises(HTTPException) as raised:
            update_video_status(str(video.id), VideoStatusUpdate(status="published"), db, None)
    assert raised.value.status_code == 422
    assert set(raised.value.detail["missing"]) == {"video", "thumbnail", "subtitle"}
    assert video.status == "draft"
    exists.assert_not_called()
    db.commit.assert_not_called()


def test_status_update_can_still_archive():
    video = SimpleNamespace(id=uuid4(), status="published")
    db = Mock()
    db.scalar.return_value = video
    with patch("app.api.v1.endpoints.admin._response", return_value="updated"):
        result = update_video_status(str(video.id), VideoStatusUpdate(status="archived"), db, None)
    assert result == "updated"
    assert video.status == "archived"
    db.commit.assert_called_once()
