from sqlalchemy import DateTime, ForeignKey, String, func
from sqlalchemy.dialects.postgresql import UUID
from sqlalchemy.orm import Mapped, mapped_column
from app.db.database import Base


class ReviewEvent(Base):
    __tablename__ = 'review_events'
    id: Mapped[object] = mapped_column(UUID(as_uuid=True), primary_key=True, server_default=func.gen_random_uuid())
    user_id: Mapped[object] = mapped_column(UUID(as_uuid=True), ForeignKey('users.id', ondelete='CASCADE'), nullable=False, index=True)
    rating: Mapped[str] = mapped_column(String(10), nullable=False)
    reviewed_at: Mapped[object] = mapped_column(DateTime(timezone=True), nullable=False, server_default=func.now())
