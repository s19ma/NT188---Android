from uuid import UUID

from fastapi import APIRouter, Depends, HTTPException
from pydantic import BaseModel, Field, model_validator
from sqlalchemy import select, text
from sqlalchemy.orm import Session

from app.api.deps import get_current_user
from app.db.database import get_db
from app.models.user import User
from app.models.video import Video

router = APIRouter(tags=["Lesson Practice"])


def _published_video(db: Session, video_id: UUID):
    video = db.scalar(select(Video).where(Video.id == video_id, Video.status == "published"))
    if video is None:
        raise HTTPException(status_code=404, detail="Video not found or not published")
    return video


class LessonPracticeUpdate(BaseModel):
    activity: str = Field(pattern="^(flashcard|quiz)$")
    quiz_correct: int | None = Field(default=None, ge=0)
    quiz_total: int | None = Field(default=None, ge=1, le=1000)

    @model_validator(mode="after")
    def validate_score(self):
        if self.activity == "quiz":
            if self.quiz_correct is None or self.quiz_total is None or self.quiz_correct > self.quiz_total:
                raise ValueError("Quiz score must be between zero and the total")
        elif self.quiz_correct is not None or self.quiz_total is not None:
            raise ValueError("Flashcard completion does not accept a quiz score")
        return self


@router.get("/users/me/lesson-practice-summary")
def lesson_practice_summary(db: Session = Depends(get_db), current_user: User = Depends(get_current_user)):
    params = {"user_id": current_user.id}
    count = db.execute(text("""SELECT count(*) FROM lesson_practice_progress p
        JOIN learning_progress l ON l.user_id = p.user_id AND l.video_id = p.video_id
        WHERE p.user_id = :user_id AND p.flashcard_completed AND p.quiz_completed AND l.is_completed"""), params).scalar_one()
    latest = db.execute(text("""SELECT p.quiz_correct, p.quiz_total, p.quiz_completed_at, v.title
        FROM lesson_practice_progress p JOIN videos v ON v.id = p.video_id
        WHERE p.user_id = :user_id AND p.quiz_completed AND p.quiz_completed_at IS NOT NULL
        ORDER BY p.quiz_completed_at DESC LIMIT 1"""), params).mappings().first()
    return {"lessons_completed": count, "latest_quiz": dict(latest) if latest else None}


@router.get("/users/me/lesson-practice")
def list_lesson_practice(db: Session = Depends(get_db), current_user: User = Depends(get_current_user)):
    rows = db.execute(text("""SELECT video_id, flashcard_completed, quiz_completed,
            quiz_correct, quiz_total, quiz_completed_at FROM lesson_practice_progress WHERE user_id = :user_id
            ORDER BY quiz_completed_at DESC NULLS LAST"""),
            {"user_id": current_user.id}).mappings()
    return [dict(row) for row in rows]


@router.put("/users/me/lesson-practice/{video_id}")
def complete_lesson_practice(video_id: UUID, body: LessonPracticeUpdate,
                             db: Session = Depends(get_db), current_user: User = Depends(get_current_user)):
    _published_video(db, video_id)
    row = db.execute(text("""INSERT INTO lesson_practice_progress
            (user_id, video_id, flashcard_completed, quiz_completed, quiz_correct, quiz_total, quiz_completed_at)
            VALUES (:user_id, :video_id, :flashcard, :quiz, :correct, :total, CASE WHEN :quiz THEN now() ELSE NULL END)
            ON CONFLICT (user_id, video_id) DO UPDATE SET
                flashcard_completed = lesson_practice_progress.flashcard_completed OR EXCLUDED.flashcard_completed,
                quiz_completed = lesson_practice_progress.quiz_completed OR EXCLUDED.quiz_completed,
                quiz_correct = CASE WHEN EXCLUDED.quiz_completed THEN EXCLUDED.quiz_correct ELSE lesson_practice_progress.quiz_correct END,
                quiz_total = CASE WHEN EXCLUDED.quiz_completed THEN EXCLUDED.quiz_total ELSE lesson_practice_progress.quiz_total END,
                quiz_completed_at = CASE WHEN EXCLUDED.quiz_completed THEN EXCLUDED.quiz_completed_at ELSE lesson_practice_progress.quiz_completed_at END,
                updated_at = now()
            RETURNING video_id, flashcard_completed, quiz_completed, quiz_correct, quiz_total"""),
            {"user_id": current_user.id, "video_id": video_id, "flashcard": body.activity == "flashcard",
             "quiz": body.activity == "quiz", "correct": body.quiz_correct, "total": body.quiz_total}).mappings().one()
    db.commit()
    return dict(row)
