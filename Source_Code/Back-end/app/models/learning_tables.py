"""Tables queried with SQL rather than ORM objects, registered for Alembic."""
from sqlalchemy import Boolean, CheckConstraint, Column, DateTime, ForeignKey, Index, Integer, SmallInteger, String, Table, Text, UniqueConstraint, func, text
from sqlalchemy.dialects.postgresql import UUID

from app.db.database import Base


video_learning_items = Table(
    "video_learning_items", Base.metadata,
    Column("id", UUID(as_uuid=True), primary_key=True, server_default=text("gen_random_uuid()")),
    Column("video_id", UUID(as_uuid=True), ForeignKey("videos.id", ondelete="CASCADE"), nullable=False),
    Column("kind", String(20), nullable=False), Column("position", Integer, nullable=False),
    Column("title", Text, nullable=False), Column("explanation_vi", Text, nullable=False),
    Column("example", Text), Column("source_kind", String(30), nullable=False), Column("source_url", Text),
    CheckConstraint("kind IN ('vocabulary', 'grammar')", name="video_learning_items_kind_check"),
    CheckConstraint("position > 0", name="video_learning_items_position_check"),
    UniqueConstraint("video_id", "kind", "position", name="video_learning_items_video_kind_position_key"),
)

video_tags = Table(
    "video_tags", Base.metadata,
    Column("video_id", UUID(as_uuid=True), ForeignKey("videos.id", ondelete="CASCADE"), primary_key=True),
    Column("position", SmallInteger, primary_key=True), Column("tag", String(40), nullable=False),
    CheckConstraint("position BETWEEN 1 AND 3", name="video_tags_position_check"),
    CheckConstraint("length(trim(tag)) BETWEEN 1 AND 40", name="video_tags_nonempty_check"),
    UniqueConstraint("video_id", "tag", name="video_tags_video_tag_key"),
    Index("ix_video_tags_tag", "tag"),
)

lesson_practice_progress = Table(
    "lesson_practice_progress", Base.metadata,
    Column("user_id", UUID(as_uuid=True), ForeignKey("users.id", ondelete="CASCADE"), primary_key=True),
    Column("video_id", UUID(as_uuid=True), ForeignKey("videos.id", ondelete="CASCADE"), primary_key=True),
    Column("flashcard_completed", Boolean, nullable=False, server_default="false"),
    Column("quiz_completed", Boolean, nullable=False, server_default="false"),
    Column("quiz_correct", Integer), Column("quiz_total", Integer),
    Column("quiz_completed_at", DateTime(timezone=True)),
    Column("updated_at", DateTime(timezone=True), nullable=False, server_default=func.now()),
    CheckConstraint("(quiz_correct IS NULL AND quiz_total IS NULL) OR (quiz_correct IS NOT NULL AND quiz_total IS NOT NULL AND quiz_total > 0 AND quiz_correct BETWEEN 0 AND quiz_total)", name="lesson_practice_quiz_score_check"),
)
