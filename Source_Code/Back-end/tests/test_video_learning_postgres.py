"""Integration tests for per-video learning content and admin topic tags."""
import os
from types import SimpleNamespace
from uuid import uuid4

import pytest
from fastapi.testclient import TestClient
from sqlalchemy import create_engine, text
from sqlalchemy.engine import make_url
from sqlalchemy.orm import Session

from app.api.deps import get_current_user
from app.core.config import settings
from app.db.database import get_db
from app.main import app


@pytest.fixture
def lesson_client(monkeypatch):
    raw = os.environ.get("MIGRATION_TEST_DATABASE", "")
    if not raw:
        pytest.skip("Requires a migrated local test database")
    url = make_url(raw)
    if (url.get_backend_name() != "postgresql" or url.host != "127.0.0.1"
            or url.port != 5433 or url.username != "test_user"
            or url.database != "english_video_fresh_test"):
        pytest.fail("Only the dedicated local test database is permitted")
    engine = create_engine(url)
    with engine.connect() as connection:
        transaction = connection.begin()
        db = Session(bind=connection, expire_on_commit=False)
        first, second, draft = uuid4(), uuid4(), uuid4()
        for video_id, state in ((first, "published"), (second, "published"), (draft, "draft")):
            connection.execute(text("INSERT INTO videos (id,title,blob_name,status) VALUES (:id,'Fixture',:blob,:status)"),
                               {"id": video_id, "blob": str(video_id), "status": state})
        user = SimpleNamespace(id=uuid4(), email="admin@example.invalid")
        monkeypatch.setattr(settings, "admin_emails", user.email)
        app.dependency_overrides[get_db] = lambda: db
        app.dependency_overrides[get_current_user] = lambda: user
        try:
            with TestClient(app) as client:
                yield client, connection, user, first, second, draft
        finally:
            app.dependency_overrides.clear()
            db.close()
            transaction.rollback()
    engine.dispose()


def test_tags_require_admin_and_only_publish_public_tags(lesson_client):
    client, _, user, first, second, draft = lesson_client
    path = f"/api/v1/admin/videos/{first}/tags"
    assert client.put(path, json={"tags": ["  Sức   khỏe  ", "Science"]}).json() == {"tags": ["Sức khỏe", "Science"]}
    assert client.put(path, json={"tags": ["same", "Same"]}).status_code == 422
    assert client.put(path, json={"tags": ["1", "2", "3", "4"]}).status_code == 422
    assert client.put(f"/api/v1/admin/videos/{draft}/tags", json={"tags": ["Private"]}).status_code == 200
    public = client.get("/api/v1/video-tags").json()
    assert public["videos"][str(first)] == ["Sức khỏe", "Science"]
    assert str(second) not in public["videos"] and str(draft) not in public["videos"]
    user.email = "learner@example.invalid"
    assert client.put(path, json={"tags": []}).status_code == 403
    assert client.get(path).status_code == 403


def test_learning_items_are_scoped_to_published_video(lesson_client):
    client, connection, _, first, second, draft = lesson_client
    connection.execute(text("""INSERT INTO video_learning_items
        (video_id,kind,position,title,explanation_vi,source_kind)
        VALUES (:id,'vocabulary',1,'fixture','nghĩa','original_analysis')"""), {"id": first})
    first_content = client.get(f"/api/v1/videos/{first}/learning-content")
    assert first_content.status_code == 200
    assert first_content.json()["vocabulary"][0]["title"] == "fixture"
    assert client.get(f"/api/v1/videos/{second}/learning-content").json() == {"vocabulary": [], "grammar": []}
    assert client.get(f"/api/v1/videos/{draft}/learning-content").status_code == 404


def test_save_word_checks_segment_and_separates_users(lesson_client):
    client, connection, user, first, second, _ = lesson_client
    other_id, vocabulary_id, transcript_id = uuid4(), uuid4(), uuid4()
    for user_id in (user.id, other_id):
        connection.execute(text("INSERT INTO users (id,email,password_hash) VALUES (:id,:email,'fixture')"),
                           {"id": user_id, "email": f"{user_id}@example.invalid"})
    connection.execute(text("INSERT INTO vocabulary (id,lemma,language_code) VALUES (:id,:lemma,'en')"),
                       {"id": vocabulary_id, "lemma": f"fixture-{vocabulary_id}"})
    connection.execute(text("INSERT INTO transcripts (id,video_id) VALUES (:id,:video_id)"),
                       {"id": transcript_id, "video_id": first})
    segment_id = connection.execute(text("""INSERT INTO transcript_segments
        (transcript_id,sequence_number,start_ms,end_ms,content)
        VALUES (:id,1,0,1000,'Example context') RETURNING id"""), {"id": transcript_id}).scalar_one()
    path = f"/api/v1/vocabulary/{vocabulary_id}/save"
    payload = {"video_id": str(first), "transcript_segment_id": segment_id, "context_sentence": "Example context"}
    assert client.post(path, json={**payload, "video_id": str(second)}).status_code == 400
    assert client.post(path, json={"transcript_segment_id": segment_id}).status_code == 400
    saved = client.post(path, json=payload)
    assert saved.status_code == 201
    assert saved.json()["context_sentence"] == "Example context"
    assert saved.json()["transcript_segment_id"] == segment_id
    assert client.post(path, json=payload).status_code == 409
    user.id = other_id
    assert client.get("/api/v1/users/me/vocabulary").json() == []
    other = client.post(path, json=payload)
    assert other.status_code == 201 and other.json()["id"] != saved.json()["id"]


def test_publish_requires_english_transcript_segments(lesson_client, monkeypatch):
    from app.api.v1.endpoints.admin import azure_storage

    client, connection, _, _, _, draft = lesson_client
    transcript_id = uuid4()
    connection.execute(text("UPDATE videos SET thumbnail_blob_name='test.jpg' WHERE id=:id"), {"id": draft})
    connection.execute(text("INSERT INTO transcripts (id,video_id,language_code) VALUES (:id,:video,'en')"),
                       {"id": transcript_id, "video": draft})
    monkeypatch.setattr(azure_storage, "blob_exists", lambda *args: True)
    response = client.post(f"/api/v1/admin/videos/{draft}/publish")
    assert response.status_code == 422
    assert "subtitle" in response.json()["detail"]["missing"]
    connection.execute(text("""INSERT INTO transcript_segments
        (transcript_id,sequence_number,start_ms,end_ms,content)
        VALUES (:id,1,0,1000,'Example')"""), {"id": transcript_id})
    response = client.post(f"/api/v1/admin/videos/{draft}/publish")
    assert response.status_code == 200 and response.json()["status"] == "published"
