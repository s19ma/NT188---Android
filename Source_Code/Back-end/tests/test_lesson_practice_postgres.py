"""Run against an isolated migrated test branch; changes are rolled back."""
import os
from types import SimpleNamespace
from uuid import uuid4

import pytest
from fastapi.testclient import TestClient
from sqlalchemy import create_engine, text
from sqlalchemy.orm import Session

from app.api.deps import get_current_user
from app.db.database import get_db
from app.main import app


@pytest.mark.skipif(not os.environ.get("LESSON_TEST_DATABASE"), reason="requires isolated PostgreSQL test branch")
def test_completion_and_isolation():
    url = os.environ["LESSON_TEST_DATABASE"].replace("postgresql://", "postgresql+psycopg://", 1)
    engine = create_engine(url)
    with engine.connect() as connection:
        transaction = connection.begin()
        db = Session(bind=connection, expire_on_commit=False)
        try:
            first, second, video = uuid4(), uuid4(), uuid4()
            for uid in (first, second):
                connection.execute(text("INSERT INTO users (id, email, password_hash) VALUES (:id, :email, 'test-only')"),
                                   {"id": uid, "email": f"{uid}@example.invalid"})
            connection.execute(text("INSERT INTO videos (id, title, blob_name, status) VALUES (:id, 'Test', :blob, 'published')"),
                               {"id": video, "blob": f"test-{video}"})
            connection.execute(text("INSERT INTO learning_progress (user_id, video_id, is_completed) VALUES (:user_id, :video_id, true)"),
                               {"user_id": first, "video_id": video})
            active_user = {"id": first}
            app.dependency_overrides[get_db] = lambda: db
            app.dependency_overrides[get_current_user] = lambda: SimpleNamespace(id=active_user["id"])
            client = TestClient(app)
            path = f"/api/v1/users/me/lesson-practice/{video}"
            assert client.put(path, json={"activity": "quiz", "quiz_correct": 4, "quiz_total": 3}).status_code == 422
            assert client.put(path, json={"activity": "flashcard"}).json()["flashcard_completed"] is True
            quiz = client.put(path, json={"activity": "quiz", "quiz_correct": 2, "quiz_total": 3})
            assert quiz.status_code == 200
            assert quiz.json()["flashcard_completed"] is True
            assert quiz.json()["quiz_correct"] == 2
            repeated_flashcard = client.put(path, json={"activity": "flashcard"})
            assert repeated_flashcard.status_code == 200
            assert repeated_flashcard.json()["quiz_completed"] is True
            assert repeated_flashcard.json()["quiz_correct"] == 2
            repeated_quiz = client.put(path, json={"activity": "quiz", "quiz_correct": 1, "quiz_total": 3})
            assert repeated_quiz.status_code == 200
            assert repeated_quiz.json()["flashcard_completed"] is True
            assert repeated_quiz.json()["quiz_correct"] == 1
            assert len(client.get("/api/v1/users/me/lesson-practice").json()) == 1
            summary = client.get("/api/v1/users/me/lesson-practice-summary").json()
            assert summary["lessons_completed"] == 1
            assert summary["latest_quiz"]["quiz_correct"] == 1
            active_user["id"] = second
            assert client.get("/api/v1/users/me/lesson-practice").json() == []
            assert client.get("/api/v1/users/me/lesson-practice-summary").json()["latest_quiz"] is None
        finally:
            app.dependency_overrides.clear()
            db.close()
            transaction.rollback()
    engine.dispose()
