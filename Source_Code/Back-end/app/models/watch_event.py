from sqlalchemy import BigInteger, CheckConstraint, DateTime, ForeignKey, func
from sqlalchemy.dialects.postgresql import UUID
from sqlalchemy.orm import Mapped, mapped_column
from app.db.database import Base


class WatchEvent(Base):
    __tablename__ = 'watch_events'
    __table_args__ = (CheckConstraint('duration_ms > 0 AND duration_ms <= 300000', name='watch_event_duration_check'),)
    user_id: Mapped[object] = mapped_column(UUID(as_uuid=True), ForeignKey('users.id', ondelete='CASCADE'), primary_key=True)
    event_id: Mapped[object] = mapped_column(UUID(as_uuid=True), primary_key=True)
    video_id: Mapped[object] = mapped_column(UUID(as_uuid=True), ForeignKey('videos.id', ondelete='CASCADE'), nullable=False)
    duration_ms: Mapped[int] = mapped_column(BigInteger, nullable=False)
    created_at: Mapped[object] = mapped_column(DateTime(timezone=True), nullable=False, server_default=func.now())
