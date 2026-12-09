from sqlalchemy import ForeignKey, LargeBinary
from sqlalchemy.dialects.postgresql import UUID
from sqlalchemy.orm import Mapped, mapped_column
from app.db.database import Base


class UserAvatar(Base):
    __tablename__ = 'user_avatars'
    user_id: Mapped[object] = mapped_column(UUID(as_uuid=True), ForeignKey('users.id', ondelete='CASCADE'), primary_key=True)
    image_data: Mapped[bytes] = mapped_column(LargeBinary, nullable=False)
