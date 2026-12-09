from types import SimpleNamespace
from unittest.mock import Mock
from uuid import uuid4

import pytest
from pydantic import ValidationError

from app.api.v1.endpoints.lesson_practice import LessonPracticeUpdate, complete_lesson_practice


def test_score_validation():
    for value in (
        {"activity": "quiz", "quiz_correct": 4, "quiz_total": 3},
        {"activity": "quiz", "quiz_correct": 0, "quiz_total": 0},
        {"activity": "flashcard", "quiz_correct": 1, "quiz_total": 2},
        {"activity": "other"},
    ):
        with pytest.raises(ValidationError):
            LessonPracticeUpdate(**value)
    assert LessonPracticeUpdate(activity="quiz", quiz_correct=0, quiz_total=3).quiz_total == 3


def test_save_is_scoped_to_authenticated_user():
    user_id, video_id = uuid4(), uuid4()
    db = Mock()
    db.scalar.return_value = SimpleNamespace(id=video_id)
    db.execute.return_value.mappings.return_value.one.return_value = {
        "video_id": video_id, "flashcard_completed": True, "quiz_completed": False,
        "quiz_correct": None, "quiz_total": None,
    }
    result = complete_lesson_practice(video_id, LessonPracticeUpdate(activity="flashcard"), db, SimpleNamespace(id=user_id))
    params = db.execute.call_args.args[1]
    assert params["user_id"] == user_id
    assert params["video_id"] == video_id
    assert result["flashcard_completed"] is True
    db.commit.assert_called_once()
