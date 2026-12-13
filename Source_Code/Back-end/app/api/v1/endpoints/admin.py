import os
import uuid
from datetime import date, datetime, time, timedelta, timezone
from zoneinfo import ZoneInfo

from fastapi import APIRouter, Depends, File, HTTPException, Query, UploadFile, status
from sqlalchemy import DateTime, column, delete, distinct, func, select, table, true, union_all
from sqlalchemy.orm import Session
from sqlalchemy.exc import IntegrityError

from app.api.deps import get_current_user
from app.core.config import settings
from app.db.database import get_db
from app.models.quiz_attempt import QuizAttempt
from app.models.user import User
from app.models.video import Video
from app.models.vocabulary import Vocabulary
from app.models.user_vocabulary import UserVocabulary
from app.models.learning_progress import LearningProgress
from app.models.learning_day import LearningDay
from pydantic import BaseModel, Field
from typing import Literal
from app.models.video_summary import VideoSummary
from app.models.transcript import Transcript
from app.models.transcript_segment import TranscriptSegment
from app.schemas.admin import AdminOverview, AdminVideoCreate, AdminVideoUpdate, VideoStatusUpdate
from app.schemas.video import VideoResponse, VideoSummaryResponse, VideoSummaryUpsertRequest
from app.services.azure_storage import azure_storage
from app.services.srt_parser import parse_srt

router = APIRouter(prefix="/admin", tags=["Administration"])


class VocabularyEdit(BaseModel):
    definition: str | None = Field(default=None, max_length=5000)
    vietnamese_definition: str | None = Field(default=None, max_length=5000)


class VocabularyCreate(VocabularyEdit):
    lemma: str = Field(min_length=1, max_length=150)
    part_of_speech: str | None = Field(default=None, max_length=50)


def get_current_admin(current_user: User = Depends(get_current_user)) -> User:
    allowed = {email.strip().lower() for email in settings.admin_emails.split(",") if email.strip()}
    if current_user.email.lower() not in allowed:
        raise HTTPException(status_code=status.HTTP_403_FORBIDDEN, detail="Administrator access required.")
    return current_user


def _response(video: Video) -> VideoResponse:
    return VideoResponse(
        id=video.id, title=video.title, description=video.description,
        category=video.category,
        duration_seconds=video.duration_seconds, blob_name=video.blob_name,
        thumbnail_blob_name=video.thumbnail_blob_name, thumbnail_url=None,
        status=video.status, created_at=video.created_at, updated_at=video.updated_at,
    )


@router.get("/overview", response_model=AdminOverview)
def overview(db: Session = Depends(get_db), _: User = Depends(get_current_admin)):
    video_counts = dict(db.execute(select(Video.status, func.count()).group_by(Video.status)).all())
    return AdminOverview(
        total_users=db.scalar(select(func.count()).select_from(User)) or 0,
        active_users=db.scalar(select(func.count()).select_from(User).where(User.is_active.is_(True))) or 0,
        total_videos=sum(video_counts.values()), draft_videos=video_counts.get("draft", 0),
        published_videos=video_counts.get("published", 0), archived_videos=video_counts.get("archived", 0),
        quiz_attempts=db.scalar(select(func.count()).select_from(QuizAttempt)) or 0,
    )


@router.get("/learning-overview")
def learning_overview(db: Session = Depends(get_db), _: User = Depends(get_current_admin)):
    return {
        "dictionary_words": db.scalar(select(func.count()).select_from(Vocabulary)) or 0,
        "saved_words": db.scalar(select(func.count()).select_from(UserVocabulary)) or 0,
        "video_completions": db.scalar(select(func.count()).select_from(LearningProgress).where(LearningProgress.is_completed.is_(True))) or 0,
        "review_count": int(db.scalar(select(func.coalesce(func.sum(UserVocabulary.review_count), 0))) or 0),
    }


@router.get('/users')
def admin_users(q: str = Query(default='', max_length=100), limit: int = Query(default=50, ge=1, le=100), skip: int = Query(default=0, ge=0), db: Session = Depends(get_db), _: User = Depends(get_current_admin)):
    stmt = select(User.id, User.email, User.display_name, User.is_active, User.email_verified, User.created_at)
    if q.strip(): stmt = stmt.where(User.email.ilike(f'%{q.strip()}%'))
    return [dict(row) for row in db.execute(stmt.order_by(User.created_at.desc()).offset(skip).limit(limit)).mappings()]


def _user_activity():
    events = union_all(
        select(LearningProgress.user_id.label('user_id'), LearningProgress.last_watched_at.label('at')),
        select(UserVocabulary.user_id.label('user_id'), UserVocabulary.saved_at.label('at')),
        select(UserVocabulary.user_id.label('user_id'), UserVocabulary.last_reviewed_at.label('at')),
        select(QuizAttempt.user_id.label('user_id'), QuizAttempt.submitted_at.label('at')),
    ).subquery()
    return select(events.c.user_id, func.max(events.c.at).label('last_activity')).where(events.c.at.is_not(None)).group_by(events.c.user_id).subquery()


@router.get('/user-activity')
def admin_user_activity(q: str = Query(default='', max_length=100), account_status: Literal['active', 'inactive'] | None = None, recent_days: int | None = Query(default=None, ge=1, le=365), limit: int = Query(default=50, ge=1, le=100), skip: int = Query(default=0, ge=0), db: Session = Depends(get_db), _: User = Depends(get_current_admin)):
    now = datetime.now(timezone.utc)
    activity = _user_activity()
    counts = {str(days): int(db.scalar(select(func.count()).select_from(activity).where(activity.c.last_activity >= now - timedelta(days=days))) or 0) for days in (1, 7, 30)}
    stmt = select(User.id, User.email, User.display_name, User.is_active, User.email_verified, User.created_at, activity.c.last_activity).outerjoin(activity, activity.c.user_id == User.id)
    if q.strip(): stmt = stmt.where(User.email.ilike(f'%{q.strip()}%'))
    if account_status: stmt = stmt.where(User.is_active.is_(account_status == 'active'))
    if recent_days: stmt = stmt.where(activity.c.last_activity >= now - timedelta(days=recent_days))
    rows = db.execute(stmt.order_by(activity.c.last_activity.desc().nullslast(), User.id).offset(skip).limit(limit)).mappings().all()
    return {'active_24h': counts['1'], 'active_7d': counts['7'], 'active_30d': counts['30'], 'users': [dict(row) for row in rows], 'limit': limit, 'skip': skip}


@router.get('/users/{user_id}/details')
def admin_user_details(user_id: uuid.UUID, db: Session = Depends(get_db), _: User = Depends(get_current_admin)):
    user = db.scalar(select(User).where(User.id == user_id))
    if user is None: raise HTTPException(status_code=404, detail='User not found')
    activity = _user_activity()
    last = db.scalar(select(activity.c.last_activity).where(activity.c.user_id == user_id))
    return {'id': user.id, 'email': user.email, 'display_name': user.display_name,
        'created_at': user.created_at, 'last_activity': last, 'is_active': user.is_active,
        'email_verified': user.email_verified,
        'videos_completed': db.scalar(select(func.count()).select_from(LearningProgress).where(LearningProgress.user_id == user_id, LearningProgress.is_completed.is_(True))) or 0,
        'words_saved': db.scalar(select(func.count()).select_from(UserVocabulary).where(UserVocabulary.user_id == user_id)) or 0,
        'reviews': int(db.scalar(select(func.coalesce(func.sum(UserVocabulary.review_count), 0)).where(UserVocabulary.user_id == user_id)) or 0)}


@router.get('/trends')
def admin_trends(days: int = Query(default=14, ge=1, le=90), db: Session = Depends(get_db), _: User = Depends(get_current_admin)):
    from app.services.streak import VIETNAM
    today = datetime.now(VIETNAM).date()
    start = today - timedelta(days=days - 1)
    start_utc = datetime.combine(start, datetime.min.time(), tzinfo=VIETNAM).astimezone(timezone.utc)
    user_date = func.date(func.timezone('Asia/Ho_Chi_Minh', User.created_at))
    registrations = dict(db.execute(select(user_date, func.count()).where(User.created_at >= start_utc).group_by(user_date)).all())
    active = dict(db.execute(select(LearningDay.activity_date, func.count()).where(LearningDay.activity_date >= start, LearningDay.activity_date <= today).group_by(LearningDay.activity_date)).all())
    return {'definition': 'Số người đăng ký và số người đạt điều kiện chuỗi ôn tập theo ngày (giờ Việt Nam).', 'days': [{'date': (start + timedelta(days=i)).isoformat(), 'registrations': registrations.get(start + timedelta(days=i), 0), 'streak_learners': active.get(start + timedelta(days=i), 0)} for i in range(days)]}


@router.get('/video-warnings')
def admin_video_warnings(limit: int = Query(default=50, ge=1, le=100), db: Session = Depends(get_db), _: User = Depends(get_current_admin)):
    videos = db.scalars(select(Video).where(Video.status == 'draft').order_by(Video.created_at.desc()).limit(limit)).all()
    transcript_ids = set(db.scalars(select(Transcript.video_id).where(Transcript.video_id.in_([v.id for v in videos]))).all()) if videos else set()
    return [{'id': v.id, 'title': v.title, 'missing': (["video"] if not v.blob_name or v.blob_name.startswith('pending/') else []) + (["thumbnail"] if not v.thumbnail_blob_name else []) + (["subtitle"] if v.id not in transcript_ids else [])} for v in videos]


@router.get('/dictionary')
def admin_dictionary(q: str = Query(default='', max_length=100), limit: int = Query(default=50, ge=1, le=100), skip: int = Query(default=0, ge=0), db: Session = Depends(get_db), _: User = Depends(get_current_admin)):
    stmt = select(Vocabulary.id, Vocabulary.lemma, Vocabulary.part_of_speech, Vocabulary.definition, Vocabulary.vietnamese_definition)
    if q.strip(): stmt = stmt.where(Vocabulary.lemma.ilike(f'%{q.strip()}%'))
    return [dict(row) for row in db.execute(stmt.order_by(Vocabulary.lemma).offset(skip).limit(limit)).mappings()]


@router.patch('/dictionary/{vocabulary_id}')
def admin_edit_dictionary(vocabulary_id: uuid.UUID, payload: VocabularyEdit, db: Session = Depends(get_db), _: User = Depends(get_current_admin)):
    from sqlalchemy import update
    values = payload.model_dump(exclude_unset=True)
    if not values: raise HTTPException(status_code=400, detail='No fields supplied')
    result = db.execute(update(Vocabulary).where(Vocabulary.id == vocabulary_id).values(**values).returning(Vocabulary.id))
    if result.scalar_one_or_none() is None: raise HTTPException(status_code=404, detail='Word not found')
    db.commit()
    return {'id': str(vocabulary_id), 'message': 'Updated'}


@router.post('/dictionary', status_code=201)
def admin_create_dictionary(payload: VocabularyCreate, db: Session = Depends(get_db), _: User = Depends(get_current_admin)):
    from sqlalchemy import insert
    lemma = payload.lemma.strip().lower()
    if not lemma: raise HTTPException(status_code=422, detail='Word cannot be empty')
    try:
        row = db.execute(insert(Vocabulary.__table__).values(lemma=lemma, language_code='en', part_of_speech=payload.part_of_speech, definition=payload.definition, vietnamese_definition=payload.vietnamese_definition).returning(Vocabulary.id)).scalar_one()
        db.commit()
    except IntegrityError:
        db.rollback()
        raise HTTPException(status_code=409, detail='Word already exists')
    return {'id': str(row), 'lemma': lemma}


@router.delete('/dictionary/{vocabulary_id}', status_code=204)
def admin_delete_dictionary(vocabulary_id: uuid.UUID, db: Session = Depends(get_db), _: User = Depends(get_current_admin)):
    # Lock the vocabulary row to serialize with concurrent foreign-key inserts.
    exists = db.scalar(select(Vocabulary.id).where(Vocabulary.id == vocabulary_id).with_for_update())
    if not exists: raise HTTPException(status_code=404, detail='Word not found')
    if db.scalar(select(UserVocabulary.id).where(UserVocabulary.vocabulary_id == vocabulary_id).limit(1)):
        raise HTTPException(status_code=409, detail='Không thể xóa: người học đã lưu từ này.')
    db.execute(delete(Vocabulary.__table__).where(Vocabulary.id == vocabulary_id))
    db.commit()


@router.delete('/videos/{video_id}/draft', status_code=204)
def admin_delete_draft(video_id: uuid.UUID, db: Session = Depends(get_db), _: User = Depends(get_current_admin)):
    video = db.scalar(select(Video).where(Video.id == video_id).with_for_update())
    if not video: raise HTTPException(status_code=404, detail='Video not found')
    if video.status != 'draft': raise HTTPException(status_code=409, detail='Chỉ được xóa bản nháp; hãy lưu trữ video đã xuất bản.')
    if db.scalar(select(LearningProgress.video_id).where(LearningProgress.video_id == video_id).limit(1)):
        raise HTTPException(status_code=409, detail='Video đã có tiến độ người học, không thể xóa.')
    if db.scalar(select(UserVocabulary.id).where(UserVocabulary.video_id == video_id).limit(1)):
        raise HTTPException(status_code=409, detail='Video được dùng trong từ vựng đã lưu, không thể xóa.')
    # Keep any blobs for recovery; a separate, audited cleanup is required.
    db.delete(video)
    db.commit()


@router.get('/quiz-attempts')
def admin_quiz_attempts(limit: int = Query(default=50, ge=1, le=100), skip: int = Query(default=0, ge=0), db: Session = Depends(get_db), _: User = Depends(get_current_admin)):
    stmt = select(QuizAttempt.id, QuizAttempt.score, QuizAttempt.total_questions, QuizAttempt.submitted_at, User.email).join(User, User.id == QuizAttempt.user_id).order_by(QuizAttempt.submitted_at.desc()).offset(skip).limit(limit)
    return [dict(row) for row in db.execute(stmt).mappings()]


@router.get("/quiz-report")
def admin_quiz_report(
    q: str = Query("", max_length=254),
    from_date: date | None = None,
    to_date: date | None = None,
    order: Literal["newest", "oldest"] = "newest",
    scope: Literal["default", "video"] = "default",
    limit: int = Query(25, ge=1, le=100),
    skip: int = Query(0, ge=0),
    db: Session = Depends(get_db),
    _: User = Depends(get_current_admin),
):
    if from_date and to_date and from_date > to_date:
        raise HTTPException(422, "Ngày bắt đầu phải trước hoặc bằng ngày kết thúc.")
    vietnam = ZoneInfo("Asia/Ho_Chi_Minh")
    if scope == "video":
        progress = table(
            "lesson_practice_progress",
            column("user_id"), column("video_id"), column("quiz_completed"),
            column("quiz_correct"), column("quiz_total"),
            column("quiz_completed_at", DateTime(timezone=True)),
        )
        quiz = progress.c
        attempts = (
            select(
                quiz.video_id.label("id"), quiz.user_id, quiz.quiz_correct.label("score"),
                quiz.quiz_total.label("total_questions"), quiz.quiz_completed_at.label("submitted_at"),
                Video.title.label("video_title"),
            )
            .join(Video, Video.id == quiz.video_id)
            .where(quiz.quiz_completed.is_(True), quiz.quiz_completed_at.is_not(None))
        )
    else:
        attempts = select(
            QuizAttempt.id, QuizAttempt.user_id, QuizAttempt.score,
            QuizAttempt.total_questions, QuizAttempt.submitted_at,
        )
    attempts = attempts.subquery()
    percent = 100.0 * attempts.c.score / func.nullif(attempts.c.total_questions, 0)
    filtered = select(attempts, User.email, percent.label("accuracy")).join(User, User.id == attempts.c.user_id)
    if q.strip():
        filtered = filtered.where(func.lower(User.email).contains(q.strip().lower(), autoescape=True))
    if from_date:
        filtered = filtered.where(attempts.c.submitted_at >= datetime.combine(from_date, time.min, vietnam))
    if to_date:
        filtered = filtered.where(attempts.c.submitted_at <= datetime.combine(to_date, time.max, vietnam))
    rows = filtered.cte()
    totals = select(
        func.count().label("total"),
        func.count(distinct(rows.c.user_id)).label("participants"),
        func.avg(rows.c.accuracy).label("average_accuracy"),
    ).cte()
    sort = rows.c.submitted_at.asc() if order == "oldest" else rows.c.submitted_at.desc()
    page = select(rows).order_by(sort, rows.c.id, rows.c.user_id).offset(skip).limit(limit).cte()
    sort_page = page.c.submitted_at.asc() if order == "oldest" else page.c.submitted_at.desc()
    result = db.execute(
        select(totals, page).select_from(totals.outerjoin(page, true()))
        .order_by(sort_page, page.c.id, page.c.user_id)
    ).mappings().all()
    summary = result[0]
    fields = ("id", "email", "score", "total_questions", "submitted_at", "accuracy")
    if scope == "video":
        fields += ("video_title",)
    return {
        "total": summary["total"],
        "participants": summary["participants"],
        "average_accuracy": summary["average_accuracy"],
        "items": [
            {key: row[key] for key in fields}
            for row in result if row["id"] is not None
        ],
    }


@router.get("/videos", response_model=list[VideoResponse])
def list_all_videos(
    q: str | None = Query(default=None, max_length=255), category: str | None = None,
    video_status: str | None = Query(default=None, alias="status"),
    limit: int = Query(default=100, ge=1, le=100), skip: int = Query(default=0, ge=0),
    db: Session = Depends(get_db), _: User = Depends(get_current_admin),
):
    stmt = select(Video)
    if q: stmt = stmt.where(Video.title.ilike(f"%{q.strip()}%"))
    if category: stmt = stmt.where(Video.category == category)
    if video_status: stmt = stmt.where(Video.status == video_status)
    return [_response(video) for video in db.scalars(stmt.order_by(Video.created_at.desc()).offset(skip).limit(limit)).all()]


@router.post("/videos", response_model=VideoResponse, status_code=status.HTTP_201_CREATED)
def create_video(payload: AdminVideoCreate, db: Session = Depends(get_db), _: User = Depends(get_current_admin)):
    video_id = uuid.uuid4()
    video = Video(id=video_id, title=payload.title.strip(), description=payload.description,
                  category=payload.category, duration_seconds=payload.duration_seconds,
                  blob_name=f"pending/{video_id}.mp4", status="draft")
    db.add(video); db.commit(); db.refresh(video)
    return _response(video)


@router.patch("/videos/{video_id}", response_model=VideoResponse)
def update_video(video_id: str, payload: AdminVideoUpdate, db: Session = Depends(get_db), _: User = Depends(get_current_admin)):
    video = db.scalar(select(Video).where(Video.id == video_id))
    if not video: raise HTTPException(status_code=404, detail="Video not found.")
    for field, value in payload.model_dump(exclude_unset=True).items(): setattr(video, field, value)
    db.commit(); db.refresh(video)
    return _response(video)


def _require_upload(file: UploadFile, max_bytes: int, allowed_extensions: set[str], allowed_mimes: set[str]) -> tuple[str, str]:
    filename = file.filename or ""
    extension = os.path.splitext(filename)[1].lower()
    if extension not in allowed_extensions or (file.content_type and file.content_type.lower() not in allowed_mimes):
        raise HTTPException(status_code=415, detail="Unsupported file type.")
    if file.size is not None and file.size > max_bytes:
        raise HTTPException(status_code=413, detail="File exceeds the configured upload limit.")
    return extension, file.content_type or "application/octet-stream"


def _video_or_404(db: Session, video_id: str) -> Video:
    video = db.scalar(select(Video).where(Video.id == video_id))
    if not video: raise HTTPException(status_code=404, detail="Video not found.")
    return video


@router.post("/videos/{video_id}/upload-video", response_model=VideoResponse)
def upload_video(video_id: str, file: UploadFile = File(...), db: Session = Depends(get_db), _: User = Depends(get_current_admin)):
    video = _video_or_404(db, video_id)
    extension, mime = _require_upload(file, settings.admin_max_video_upload_bytes, {".mp4", ".webm", ".mov"}, {"video/mp4", "video/webm", "video/quicktime"})
    blob_name = f"videos/{video.id}/{uuid.uuid4().hex}{extension}"
    try: azure_storage.upload_stream(blob_name, file.file, "video", mime)
    except Exception as error: raise HTTPException(status_code=502, detail="Video upload to storage failed.") from error
    video.blob_name = blob_name; db.commit(); db.refresh(video)
    return _response(video)


@router.post("/videos/{video_id}/upload-thumbnail", response_model=VideoResponse)
def upload_thumbnail(video_id: str, file: UploadFile = File(...), db: Session = Depends(get_db), _: User = Depends(get_current_admin)):
    video = _video_or_404(db, video_id)
    extension, mime = _require_upload(file, settings.admin_max_thumbnail_upload_bytes, {".jpg", ".jpeg", ".png", ".webp"}, {"image/jpeg", "image/png", "image/webp"})
    blob_name = f"thumbnails/{video.id}/{uuid.uuid4().hex}{extension}"
    try: azure_storage.upload_stream(blob_name, file.file, "thumbnail", mime)
    except Exception as error: raise HTTPException(status_code=502, detail="Thumbnail upload to storage failed.") from error
    video.thumbnail_blob_name = blob_name; db.commit(); db.refresh(video)
    return _response(video)


@router.post("/videos/{video_id}/upload-subtitle")
def upload_subtitle(video_id: str, language_code: str = Query(default="en", min_length=2, max_length=10), file: UploadFile = File(...), db: Session = Depends(get_db), _: User = Depends(get_current_admin)):
    video = _video_or_404(db, video_id)
    _require_upload(file, settings.admin_max_subtitle_upload_bytes, {".srt"}, {"application/x-subrip", "text/plain", "application/octet-stream"})
    raw = file.file.read(settings.admin_max_subtitle_upload_bytes + 1)
    if len(raw) > settings.admin_max_subtitle_upload_bytes: raise HTTPException(status_code=413, detail="Subtitle exceeds the configured upload limit.")
    try: segments = parse_srt(raw)
    except ValueError as error: raise HTTPException(status_code=422, detail=str(error)) from error
    blob_name = f"subtitles/{video.id}/{language_code}/{uuid.uuid4().hex}.srt"
    try: azure_storage.upload_stream(blob_name, raw, "subtitle", "application/x-subrip")
    except Exception as error: raise HTTPException(status_code=502, detail="Subtitle upload to storage failed.") from error
    transcript = db.scalar(select(Transcript).where(Transcript.video_id == video.id, Transcript.language_code == language_code))
    if not transcript:
        transcript = Transcript(video_id=video.id, language_code=language_code, format="srt", is_default=True); db.add(transcript); db.flush()
    db.execute(delete(TranscriptSegment).where(TranscriptSegment.transcript_id == transcript.id))
    transcript.blob_name = blob_name
    for item in segments: db.add(TranscriptSegment(transcript_id=transcript.id, **item))
    db.commit()
    return {"video_id": str(video.id), "language_code": language_code, "segments": len(segments), "blob_name": blob_name}


@router.post("/videos/{video_id}/publish", response_model=VideoResponse)
def publish_video(video_id: str, db: Session = Depends(get_db), _: User = Depends(get_current_admin)):
    video = _video_or_404(db, video_id)
    missing = []
    if video.blob_name.startswith("pending/") or not azure_storage.blob_exists(video.blob_name, "video"): missing.append("video")
    if not video.thumbnail_blob_name or not azure_storage.blob_exists(video.thumbnail_blob_name, "thumbnail"): missing.append("thumbnail")
    # The Android player requests English transcript segments. A transcript
    # record alone, an empty transcript, or another language is not usable.
    english_segment = db.scalar(
        select(TranscriptSegment.id)
        .join(Transcript, Transcript.id == TranscriptSegment.transcript_id)
        .where(Transcript.video_id == video.id, Transcript.language_code == "en")
        .limit(1)
    )
    if english_segment is None: missing.append("subtitle")
    if missing: raise HTTPException(status_code=422, detail={"message": "Cannot publish until required assets are ready.", "missing": missing})
    video.status = "published"; db.commit(); db.refresh(video)
    return _response(video)


@router.patch("/videos/{video_id}/status", response_model=VideoResponse)
def update_video_status(video_id: str, payload: VideoStatusUpdate, db: Session = Depends(get_db), _: User = Depends(get_current_admin)):
    # Publishing must enforce the same asset checks regardless of which admin
    # endpoint the caller uses. Draft and archive updates stay unchanged.
    if payload.status == "published":
        return publish_video(video_id, db=db, _=_)
    video = db.scalar(select(Video).where(Video.id == video_id))
    if not video:
        raise HTTPException(status_code=404, detail="Video not found.")
    video.status = payload.status
    db.commit()
    db.refresh(video)
    return _response(video)


@router.delete("/videos/{video_id}", status_code=status.HTTP_204_NO_CONTENT)
def delete_video(video_id: str, db: Session = Depends(get_db), _: User = Depends(get_current_admin)):
    video = _video_or_404(db, video_id)
    blob_name = video.blob_name
    thumbnail_blob_name = video.thumbnail_blob_name
    subtitle_blob_names = db.scalars(
        select(Transcript.blob_name).where(
            Transcript.video_id == video.id,
            Transcript.blob_name.is_not(None),
        )
    ).all()

    db.delete(video)
    db.commit()

    if blob_name and not blob_name.startswith("pending/"):
        try:
            azure_storage.delete_blob(blob_name, "video")
        except Exception:
            pass
    if thumbnail_blob_name:
        try:
            azure_storage.delete_blob(thumbnail_blob_name, "thumbnail")
        except Exception:
            pass
    for subtitle_blob_name in subtitle_blob_names:
        if subtitle_blob_name:
            try:
                azure_storage.delete_blob(subtitle_blob_name, "subtitle")
            except Exception:
                pass
    return None


@router.get("/videos/{video_id}/summary", response_model=VideoSummaryResponse)
def get_admin_video_summary(video_id: str, db: Session = Depends(get_db), _: User = Depends(get_current_admin)):
    video = _video_or_404(db, video_id)
    summary = db.scalar(select(VideoSummary).where(VideoSummary.video_id == video.id))
    if not summary:
        raise HTTPException(status_code=404, detail="Video summary has not been created yet.")
    return VideoSummaryResponse(video_id=video.id, summary_text=summary.summary_text,
        key_points=summary.key_points, source=summary.source, updated_at=summary.updated_at)


@router.put("/videos/{video_id}/summary", response_model=VideoSummaryResponse)
def upsert_video_summary(
    video_id: str,
    payload: VideoSummaryUpsertRequest,
    db: Session = Depends(get_db),
    _: User = Depends(get_current_admin),
):
    video = db.scalar(select(Video).where(Video.id == video_id))
    if not video:
        raise HTTPException(status_code=404, detail="Video not found.")
    if not payload.key_points:
        raise HTTPException(status_code=422, detail="At least one key point is required.")
    summary = db.scalar(select(VideoSummary).where(VideoSummary.video_id == video.id))
    if not summary:
        summary = VideoSummary(video_id=video.id)
        db.add(summary)
    summary.summary_text = payload.summary_text
    summary.key_points = payload.key_points
    summary.source = payload.source
    db.commit()
    db.refresh(summary)
    return VideoSummaryResponse(video_id=video.id, summary_text=summary.summary_text,
        key_points=summary.key_points, source=summary.source, updated_at=summary.updated_at)
