from datetime import datetime
from fastapi import APIRouter, Depends
from sqlalchemy import func, select
from sqlalchemy.orm import Session

from app.api.deps import get_current_user
from app.db.database import get_db
from app.models.learning_progress import LearningProgress
from app.models.user import User
from app.models.user_vocabulary import UserVocabulary
from app.models.vocabulary import Vocabulary
from app.models.review_event import ReviewEvent
from app.models.watch_event import WatchEvent
from app.api.v1.endpoints.vocabulary import get_flashcard_overview
from app.schemas.statistics import LearningStatisticsResponse
from app.models.learning_day import LearningDay
from app.models.video_completion import VideoCompletion
from app.services.streak import VIETNAM, streak_summary

router = APIRouter(tags=["Statistics"])


@router.get("/users/me/streak")
def get_my_streak(db: Session = Depends(get_db), current_user: User = Depends(get_current_user)):
    today = datetime.now(VIETNAM).date()
    days = db.scalars(select(LearningDay.activity_date).where(
        LearningDay.user_id == current_user.id, LearningDay.activity_date <= today)).all()
    count, week = streak_summary(days, today)
    completed = dict(db.execute(select(VideoCompletion.activity_date, func.count())
        .where(VideoCompletion.user_id == current_user.id,
               VideoCompletion.activity_date >= week[0][0], VideoCompletion.activity_date <= week[-1][0])
        .group_by(VideoCompletion.activity_date)).all())
    return {"current_streak": count, "today": today.isoformat(), "week": [
        {"date": day.isoformat(), "active": active, "completed_videos": completed.get(day, 0)} for day, active in week]}


@router.get(
    "/users/me/statistics",
    response_model=LearningStatisticsResponse,
    summary="Thống kê tiến độ học của người dùng hiện tại (Protected)",
)
def get_my_statistics(
    db: Session = Depends(get_db),
    current_user: User = Depends(get_current_user),
):
    status_rows = db.execute(
        select(UserVocabulary.learning_status, func.count())
        .where(UserVocabulary.user_id == current_user.id)
        .group_by(UserVocabulary.learning_status)
    ).all()
    counts = {status: count for status, count in status_rows}

    overview = get_flashcard_overview(db=db, current_user=current_user)
    due_flashcards = overview.due

    rating_rows = db.execute(select(ReviewEvent.rating, func.count()).where(
        ReviewEvent.user_id == current_user.id).group_by(ReviewEvent.rating)).all()
    rating_counts = dict(rating_rows)
    measured = sum(rating_counts.values())
    successes = sum(rating_counts.get(rating, 0) for rating in ('hard', 'good', 'easy'))
    watched = db.scalar(select(func.coalesce(func.sum(WatchEvent.duration_ms), 0)).where(
        WatchEvent.user_id == current_user.id)) or 0
    level_rows = db.execute(select(Vocabulary.cefr_level, func.count()).join(
        UserVocabulary, UserVocabulary.vocabulary_id == Vocabulary.id).where(
        UserVocabulary.user_id == current_user.id).group_by(Vocabulary.cefr_level)).all()
    levels = dict(level_rows)

    total_reviews = db.scalar(
        select(func.coalesce(func.sum(UserVocabulary.review_count), 0)).where(
            UserVocabulary.user_id == current_user.id
        )
    ) or 0

    videos_completed = db.scalar(
        select(func.count())
        .select_from(LearningProgress)
        .where(
            LearningProgress.user_id == current_user.id,
            LearningProgress.is_completed.is_(True),
        )
    ) or 0

    videos_in_progress = db.scalar(
        select(func.count())
        .select_from(LearningProgress)
        .where(
            LearningProgress.user_id == current_user.id,
            LearningProgress.is_completed.is_(False),
        )
    ) or 0

    last_saved = db.scalar(
        select(func.max(UserVocabulary.saved_at)).where(
            UserVocabulary.user_id == current_user.id
        )
    )
    last_reviewed = db.scalar(
        select(func.max(UserVocabulary.last_reviewed_at)).where(
            UserVocabulary.user_id == current_user.id
        )
    )
    last_watched = db.scalar(
        select(func.max(LearningProgress.last_watched_at)).where(
            LearningProgress.user_id == current_user.id
        )
    )
    activity = [value for value in (last_saved, last_reviewed, last_watched) if value]
    last_activity_at = max(activity) if activity else None

    new_words = int(counts.get("new", 0))
    learning_words = int(counts.get("learning", 0))
    learned_words = int(counts.get("learned", 0))

    return LearningStatisticsResponse(
        saved_words=new_words + learning_words + learned_words,
        new_words=new_words,
        learning_words=learning_words,
        learned_words=learned_words,
        due_flashcards=int(due_flashcards),
        total_reviews=int(total_reviews),
        videos_in_progress=int(videos_in_progress),
        videos_completed=int(videos_completed),
        last_activity_at=last_activity_at,
        measured_reviews=measured, successful_reviews=successes,
        review_accuracy=round(successes * 100 / measured, 1) if measured else None,
        watch_time_ms=int(watched),
        cefr_counts={level: int(levels.get(level, 0)) for level in ('A1', 'A2', 'B1', 'B2', 'C1', 'C2')},
        unclassified_words=int(levels.get(None, 0)),
        daily_goal_remaining=overview.daily_goal_remaining,
    )
