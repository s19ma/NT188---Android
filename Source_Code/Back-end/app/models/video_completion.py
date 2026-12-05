from sqlalchemy import Date, DateTime, ForeignKey, func
from sqlalchemy.dialects.postgresql import UUID
from sqlalchemy.orm import Mapped, mapped_column
from app.db.database import Base


class VideoCompletion(Base):
    __tablename__ = "video_completions"
    user_id: Mapped[object] = mapped_column(UUID(as_uuid=True), ForeignKey("users.id", ondelete="CASCADE"), primary_key=True)
    video_id: Mapped[object] = mapped_column(UUID(as_uuid=True), ForeignKey("videos.id", ondelete="CASCADE"), primary_key=True)
    activity_date: Mapped[object] = mapped_column(Date, nullable=False, index=True)
    completed_at: Mapped[object] = mapped_column(DateTime(timezone=True), nullable=False, server_default=func.now())
