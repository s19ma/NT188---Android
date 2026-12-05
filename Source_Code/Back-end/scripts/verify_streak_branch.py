"""Exercise production-shaped streak handlers against a disposable Neon branch."""
from datetime import datetime
from sqlalchemy import create_engine, delete, select
from sqlalchemy.orm import Session

from app.core.config import settings
settings.database_url = settings.database_url.replace("ep-icy-lab-a16xdltv", "ep-spring-water-a1vcrpon")
settings.direct_database_url = settings.direct_database_url.replace("ep-icy-lab-a16xdltv", "ep-spring-water-a1vcrpon")
from app.models.user import User
from app.models.video import Video
from app.models.video_completion import VideoCompletion
from app.models.learning_progress import LearningProgress
from app.schemas.progress import LearningProgressUpdate
from app.api.v1.endpoints.progress import upsert_my_video_progress
from app.api.v1.endpoints.statistics import get_my_streak
from app.services.streak import VIETNAM

engine = create_engine(settings.direct_database_url)
with engine.connect() as connection:
    outer = connection.begin()
    try:
        with Session(bind=connection, join_transaction_mode="create_savepoint") as db:
            user = db.scalar(select(User).where(User.is_active.is_(True)))
            video = db.scalar(select(Video).where(Video.status == "published"))
            assert user is not None and video is not None
            db.execute(delete(VideoCompletion).where(VideoCompletion.user_id == user.id, VideoCompletion.video_id == video.id))
            db.execute(delete(LearningProgress).where(LearningProgress.user_id == user.id, LearningProgress.video_id == video.id))
            before = get_my_streak(db=db, current_user=user)
            today = datetime.now(VIETNAM).date().isoformat()
            before_count = next(day["completed_videos"] for day in before["week"] if day["date"] == today)
            payload = LearningProgressUpdate(position_ms=1000, is_completed=True)
            upsert_my_video_progress(video_id=video.id, body=payload, db=db, current_user=user)
            upsert_my_video_progress(video_id=video.id, body=payload, db=db, current_user=user)
            after = get_my_streak(db=db, current_user=user)
            after_count = next(day["completed_videos"] for day in after["week"] if day["date"] == today)
            assert after_count == before_count + 1, (before_count, after_count)
            assert db.scalar(select(VideoCompletion).where(VideoCompletion.user_id == user.id, VideoCompletion.video_id == video.id)) is not None
            print("PASS: completion appears in today's streak once after repeated save")
    finally:
        outer.rollback()
engine.dispose()
print("PASS: test data rolled back on isolated branch")
