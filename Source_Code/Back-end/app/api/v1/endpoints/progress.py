from datetime import datetime, timezone
from typing import List
from uuid import UUID

from fastapi import APIRouter, Depends, HTTPException, Query, status
from sqlalchemy import select
from sqlalchemy.orm import Session, joinedload
from sqlalchemy.dialects.postgresql import insert

from app.api.deps import get_current_user
from app.db.database import get_db
from app.models.learning_progress import LearningProgress
from app.models.user import User
from app.models.video import Video
from app.models.watch_event import WatchEvent
from app.models.video_completion import VideoCompletion
from app.services.streak import VIETNAM
from app.schemas.progress import LearningProgressResponse, LearningProgressUpdate, WatchEventRequest

router = APIRouter(tags=["Learning Progress"])


@router.post('/users/me/progress/{video_id}/watch-events')
def record_watch_event(video_id: UUID, body: WatchEventRequest, db: Session = Depends(get_db), current_user: User = Depends(get_current_user)):
    _published_video(db, video_id)
    db.execute(insert(WatchEvent).values(user_id=current_user.id, event_id=body.event_id,
        video_id=video_id, duration_ms=body.duration_ms).on_conflict_do_nothing())
    existing = db.get(WatchEvent, (current_user.id, body.event_id))
    if existing.video_id != video_id or existing.duration_ms != body.duration_ms:
        db.rollback()
        raise HTTPException(status_code=409, detail='Watch event ID already used with another payload')
    db.commit()
    return {'message': 'Watch time recorded'}


def _to_response(row: LearningProgress) -> LearningProgressResponse:
    title = row.video.title if row.video is not None else None
    return LearningProgressResponse(
        video_id=row.video_id,
        position_ms=row.position_ms,
        is_completed=row.is_completed,
        last_watched_at=row.last_watched_at,
        updated_at=row.updated_at,
        video_title=title,
    )


def _published_video(db: Session, video_id: UUID) -> Video:
    video = db.scalar(
        select(Video).where(
            Video.id == video_id,
            Video.status == "published",
        )
    )
    if not video:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND,
            detail="Video not found or not published",
        )
    return video


@router.get(
    "/users/me/progress",
    response_model=List[LearningProgressResponse],
    summary="Danh sách tiến độ xem video của người dùng hiện tại (Protected)",
)
def list_my_progress(
    skip: int = Query(default=0, ge=0),
    limit: int = Query(default=50, ge=1, le=100),
    db: Session = Depends(get_db),
    current_user: User = Depends(get_current_user),
):
    stmt = (
        select(LearningProgress)
        .options(joinedload(LearningProgress.video))
        .where(LearningProgress.user_id == current_user.id)
        .order_by(LearningProgress.updated_at.desc())
        .offset(skip)
        .limit(limit)
    )
    rows = db.scalars(stmt).unique().all()
    return [_to_response(row) for row in rows]


@router.get(
    "/users/me/progress/{video_id}",
    response_model=LearningProgressResponse,
    summary="Tiến độ xem của một video (Protected)",
)
def get_my_video_progress(
    video_id: UUID,
    db: Session = Depends(get_db),
    current_user: User = Depends(get_current_user),
):
    row = db.scalar(
        select(LearningProgress)
        .options(joinedload(LearningProgress.video))
        .where(
            LearningProgress.user_id == current_user.id,
            LearningProgress.video_id == video_id,
        )
    )
    if not row:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND,
            detail="Learning progress not found",
        )
    return _to_response(row)


@router.put(
    "/users/me/progress/{video_id}",
    response_model=LearningProgressResponse,
    summary="Lưu vị trí xem và trạng thái hoàn thành (Protected)",
)
def upsert_my_video_progress(
    video_id: UUID,
    body: LearningProgressUpdate,
    db: Session = Depends(get_db),
    current_user: User = Depends(get_current_user),
):
    video = _published_video(db, video_id)
    now = datetime.now(timezone.utc)
    # Serialize a user's progress writes, including the first insert where no
    # progress row exists yet.
    db.execute(select(User.id).where(User.id == current_user.id).with_for_update())
    row = db.scalar(
        select(LearningProgress).where(
            LearningProgress.user_id == current_user.id,
            LearningProgress.video_id == video_id,
        ).with_for_update()
    )
    newly_completed = body.is_completed and (row is None or not row.is_completed)
    if row is None:
        row = LearningProgress(
            user_id=current_user.id,
            video_id=video_id,
            position_ms=body.position_ms,
            is_completed=body.is_completed,
            last_watched_at=now,
            updated_at=now,
        )
        db.add(row)
    else:
        row.position_ms = body.position_ms
        # A later playback position update must not erase an earlier completion.
        row.is_completed = row.is_completed or body.is_completed
        row.last_watched_at = now
        row.updated_at = now

    if newly_completed:
        db.execute(insert(VideoCompletion).values(user_id=current_user.id, video_id=video_id,
            activity_date=now.astimezone(VIETNAM).date(), completed_at=now).on_conflict_do_nothing())
    db.commit()
    db.refresh(row)
    row.video = video
    return _to_response(row)
