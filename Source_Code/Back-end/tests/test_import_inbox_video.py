import json
import os
from unittest.mock import MagicMock

import pytest
from sqlalchemy import create_engine, text
from sqlalchemy.engine import make_url
from sqlalchemy.orm import sessionmaker

from app.models.video_summary import VideoSummary
from scripts import import_inbox_videos as importer


@pytest.fixture
def lesson(tmp_path, monkeypatch):
    (tmp_path / "metadata.json").write_text(json.dumps({
        "title": "Fixture", "source_url": "https://example.invalid/video",
        "license": "test", "rights_confirmed": True,
        "summary": {"summary_text": "Nội dung bài học", "key_points": []},
    }), encoding="utf-8")
    (tmp_path / "video.mp4").write_bytes(b"video")
    (tmp_path / "subtitle.srt").write_text("1\n00:00:00,000 --> 00:00:01,000\nHello\n", encoding="utf-8")
    monkeypatch.setattr(importer, "_duration_seconds", lambda path: 1)
    return tmp_path


def test_import_keeps_summary_without_key_points(lesson, monkeypatch):
    (lesson / "thumbnail.jpg").write_bytes(b"image")
    session = MagicMock()
    monkeypatch.setattr(importer, "SessionLocal", lambda: session)
    monkeypatch.setattr(importer.azure_storage, "upload_stream", MagicMock())
    importer.import_folder(lesson, draft=True)
    added = [call.args[0] for call in session.add.call_args_list]
    summary = next(item for item in added if isinstance(item, VideoSummary))
    assert summary.summary_text == "Nội dung bài học"
    assert summary.key_points == []
    session.commit.assert_called_once()


def test_generated_thumbnail_is_cleaned_up_when_ffmpeg_fails(lesson, tmp_path, monkeypatch):
    thumbnail = tmp_path / "generated.jpg"
    def make_temp(**kwargs):
        return os.open(thumbnail, os.O_CREAT | os.O_RDWR, 0o600), str(thumbnail)
    monkeypatch.setattr(importer.tempfile, "mkstemp", make_temp)
    def fail(*args):
        raise RuntimeError("ffmpeg failed")
    monkeypatch.setattr(importer, "_create_thumbnail", fail)
    with pytest.raises(RuntimeError, match="ffmpeg failed"):
        importer.import_folder(lesson, draft=True)
    assert not thumbnail.exists()


def test_retry_reuses_id_and_skips_existing_video(lesson, monkeypatch):
    first = importer._folder_import_id(lesson)
    assert importer._folder_import_id(lesson) == first
    session = MagicMock()
    session.get.return_value = object()
    upload = MagicMock()
    monkeypatch.setattr(importer, "SessionLocal", lambda: session)
    monkeypatch.setattr(importer.azure_storage, "upload_stream", upload)
    assert "already imported" in importer.import_folder(lesson, video_id=first)
    upload.assert_not_called()
    session.close.assert_called_once()


def test_unknown_commit_outcome_does_not_delete_blobs(lesson, monkeypatch):
    (lesson / "thumbnail.jpg").write_bytes(b"image")
    session = MagicMock()
    session.commit.side_effect = RuntimeError("connection lost during commit")
    delete = MagicMock()
    monkeypatch.setattr(importer, "SessionLocal", lambda: session)
    monkeypatch.setattr(importer.azure_storage, "upload_stream", MagicMock())
    monkeypatch.setattr(importer.azure_storage, "delete_blob", delete)
    with pytest.raises(RuntimeError, match="connection lost"):
        importer.import_folder(lesson, draft=True)
    delete.assert_not_called()
    session.rollback.assert_called_once()


def test_failed_upload_rolls_back_and_removes_uploaded_blob(lesson, monkeypatch):
    (lesson / "thumbnail.jpg").write_bytes(b"image")
    session = MagicMock()
    upload = MagicMock(side_effect=[None, RuntimeError("upload failed")])
    delete = MagicMock()
    monkeypatch.setattr(importer, "SessionLocal", lambda: session)
    monkeypatch.setattr(importer.azure_storage, "upload_stream", upload)
    monkeypatch.setattr(importer.azure_storage, "delete_blob", delete)
    with pytest.raises(RuntimeError, match="upload failed"):
        importer.import_folder(lesson, draft=True)
    session.rollback.assert_called_once()
    session.commit.assert_not_called()
    delete.assert_called_once_with(upload.call_args_list[0].args[0], "video")


def test_retry_with_real_postgres_does_not_duplicate_lesson(lesson, monkeypatch):
    raw = os.environ.get("MIGRATION_TEST_DATABASE", "")
    if not raw:
        pytest.skip("Requires the dedicated local migrated test database")
    url = make_url(raw)
    if (url.get_backend_name() != "postgresql" or url.host != "127.0.0.1"
            or url.port != 5433 or url.username != "test_user"
            or url.database != "english_video_fresh_test"):
        pytest.fail("Only the dedicated local test database is permitted")
    (lesson / "thumbnail.jpg").write_bytes(b"image")
    engine = create_engine(url)
    video_id = importer._folder_import_id(lesson)
    with engine.connect() as connection:
        transaction = connection.begin()
        monkeypatch.setattr(importer, "SessionLocal", sessionmaker(bind=connection, expire_on_commit=False))
        upload = MagicMock()
        monkeypatch.setattr(importer.azure_storage, "upload_stream", upload)
        try:
            assert "draft" in importer.import_folder(lesson, draft=True, video_id=video_id)
            assert "already imported" in importer.import_folder(lesson, draft=True, video_id=video_id)
            assert upload.call_count == 3
            assert connection.scalar(text("SELECT count(*) FROM videos WHERE id=:id"), {"id": video_id}) == 1
            assert connection.scalar(text("SELECT count(*) FROM transcripts WHERE video_id=:id"), {"id": video_id}) == 1
            assert connection.scalar(text("SELECT summary_text FROM video_summaries WHERE video_id=:id"), {"id": video_id}) == "Nội dung bài học"
        finally:
            transaction.rollback()
    engine.dispose()
