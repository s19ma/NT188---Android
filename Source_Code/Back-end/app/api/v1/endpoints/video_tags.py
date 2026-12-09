"""Topic tags for the public library and the admin video editor."""
from uuid import UUID

from fastapi import APIRouter, Depends, HTTPException
from pydantic import BaseModel, Field, field_validator
from sqlalchemy import select, text
from sqlalchemy.orm import Session

from app.api.v1.endpoints.admin import get_current_admin
from app.db.database import get_db
from app.models.user import User
from app.models.video import Video

router = APIRouter(tags=["Video tags"])


class TagUpdate(BaseModel):
    tags: list[str] = Field(max_length=3)

    @field_validator("tags")
    @classmethod
    def validate_tags(cls, value):
        tags = [" ".join(tag.split()) for tag in value]
        if any(not tag or len(tag) > 40 for tag in tags):
            raise ValueError("Each tag must contain 1–40 characters")
        if len({tag.casefold() for tag in tags}) != len(tags):
            raise ValueError("Tags must be distinct")
        return tags


@router.get("/video-tags")
def list_video_tags(db: Session = Depends(get_db)):
    rows = db.execute(text("""SELECT t.video_id, t.tag FROM video_tags t
        JOIN videos v ON v.id=t.video_id WHERE v.status='published'
        ORDER BY t.video_id, t.position""")).all()
    by_video = {}
    for video_id, tag in rows:
        by_video.setdefault(str(video_id), []).append(tag)
    return {"tags": sorted({tag for tags in by_video.values() for tag in tags}), "videos": by_video}


@router.get("/admin/videos/{video_id}/tags")
def get_admin_video_tags(video_id: UUID, db: Session = Depends(get_db),
                         admin: User = Depends(get_current_admin)):
    if not db.scalar(select(Video.id).where(Video.id == video_id)):
        raise HTTPException(status_code=404, detail="Video not found")
    rows = db.execute(text("SELECT tag FROM video_tags WHERE video_id=:id ORDER BY position"), {"id": video_id}).scalars()
    return {"tags": list(rows)}


@router.put("/admin/videos/{video_id}/tags")
def set_admin_video_tags(video_id: UUID, payload: TagUpdate, db: Session = Depends(get_db),
                         admin: User = Depends(get_current_admin)):
    video = db.scalar(select(Video.id).where(Video.id == video_id).with_for_update())
    if not video:
        raise HTTPException(status_code=404, detail="Video not found")
    db.execute(text("DELETE FROM video_tags WHERE video_id=:id"), {"id": video_id})
    if payload.tags:
        db.execute(text("INSERT INTO video_tags (video_id, position, tag) VALUES (:id, :position, :tag)"),
                   [{"id": video_id, "position": i, "tag": tag} for i, tag in enumerate(payload.tags, 1)])
    db.commit()
    return {"tags": payload.tags}
