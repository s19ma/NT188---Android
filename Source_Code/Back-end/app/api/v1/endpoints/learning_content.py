"""Curated vocabulary and grammar notes for a published video."""
from uuid import UUID

from fastapi import APIRouter, Depends, HTTPException
from sqlalchemy import select, text
from sqlalchemy.orm import Session

from app.api.deps import get_current_user
from app.db.database import get_db
from app.models.user import User
from app.models.video import Video

router = APIRouter(prefix="/videos", tags=["Video learning content"])


@router.get("/{video_id}/learning-content")
def get_learning_content(video_id: UUID, db: Session = Depends(get_db),
                         current_user: User = Depends(get_current_user)):
    video = db.scalar(select(Video.id).where(Video.id == video_id, Video.status == "published"))
    if not video:
        raise HTTPException(status_code=404, detail="Video not found or not published")
    rows = db.execute(text("""SELECT kind, title, explanation_vi, example, source_kind
        FROM video_learning_items WHERE video_id = :video_id ORDER BY kind, position"""),
        {"video_id": video_id}).mappings()
    content = {"vocabulary": [], "grammar": []}
    for row in rows:
        content[row["kind"]].append({
            "title": row["title"], "explanation_vi": row["explanation_vi"],
            "example": row["example"], "source_kind": row["source_kind"],
        })
    return content
