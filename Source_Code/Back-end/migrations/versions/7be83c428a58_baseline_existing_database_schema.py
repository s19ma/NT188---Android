"""baseline existing database schema

Revision ID: 7be83c428a58
Revises: 
Create Date: 2026-11-14 12:21:06.498615

"""
from typing import Sequence, Union

from alembic import context, op
import sqlalchemy as sa
from sqlalchemy.dialects import postgresql


# revision identifiers, used by Alembic.
revision: str = '7be83c428a58'
down_revision: Union[str, Sequence[str], None] = None
branch_labels: Union[str, Sequence[str], None] = None
depends_on: Union[str, Sequence[str], None] = None


def upgrade() -> None:
    """Create the original schema on a fresh database; preserve existing installs."""
    core = {"users", "videos", "transcripts", "transcript_segments", "vocabulary", "user_vocabulary", "learning_progress"}
    # Offline SQL has no live database to inspect and targets a fresh schema.
    existing = set() if context.is_offline_mode() else set(sa.inspect(op.get_bind()).get_table_names()) & core
    if existing == core:
        return
    if existing:
        raise RuntimeError("Incomplete existing baseline; restore the original schema before migrating")

    uuid = postgresql.UUID(as_uuid=True)
    uid = lambda: sa.Column("id", uuid, primary_key=True, server_default=sa.text("gen_random_uuid()"))
    timestamp = lambda name: sa.Column(name, sa.DateTime(timezone=True), server_default=sa.func.now())
    op.create_table("users", uid(),
        sa.Column("email", sa.String(255), nullable=False), sa.Column("password_hash", sa.Text(), nullable=False),
        sa.Column("display_name", sa.String(100)), sa.Column("native_language", sa.String(10), server_default="vi"),
        sa.Column("target_language", sa.String(10), server_default="en"), sa.Column("cefr_level", sa.String(2), server_default="B1"),
        sa.Column("is_active", sa.Boolean(), server_default=sa.true()), timestamp("created_at"), timestamp("updated_at"),
        sa.CheckConstraint("cefr_level IN ('A1','A2','B1','B2','C1','C2')", name="users_cefr_level_check"))
    op.create_index("uq_users_email_lower", "users", [sa.text("lower(email)")], unique=True)
    op.create_table("videos", uid(), sa.Column("title", sa.String(255), nullable=False), sa.Column("description", sa.Text()),
        sa.Column("cefr_level", sa.String(2)), sa.Column("category", sa.String(100)), sa.Column("duration_seconds", sa.Integer()),
        sa.Column("blob_name", sa.Text(), nullable=False), sa.Column("thumbnail_blob_name", sa.Text()),
        sa.Column("status", sa.String(20), nullable=False, server_default="draft"), timestamp("created_at"), timestamp("updated_at"),
        sa.CheckConstraint("cefr_level IN ('A1','A2','B1','B2','C1','C2')", name="videos_cefr_level_check"),
        sa.CheckConstraint("duration_seconds IS NULL OR duration_seconds >= 0", name="videos_duration_seconds_check"),
        sa.CheckConstraint("status IN ('draft','published','archived')", name="videos_status_check"))
    op.create_table("transcripts", uid(), sa.Column("video_id", uuid, sa.ForeignKey("videos.id", ondelete="CASCADE"), nullable=False),
        sa.Column("language_code", sa.String(10), nullable=False, server_default="en"),
        sa.Column("format", sa.String(10), nullable=False, server_default="srt"), sa.Column("blob_name", sa.Text()),
        sa.Column("is_default", sa.Boolean(), server_default=sa.false()), timestamp("created_at"),
        sa.UniqueConstraint("video_id", "language_code", name="transcripts_video_id_language_code_key"),
        sa.CheckConstraint("format IN ('srt','vtt')", name="transcripts_format_check"))
    op.create_table("transcript_segments", sa.Column("id", sa.BigInteger(), sa.Identity(always=True), primary_key=True),
        sa.Column("transcript_id", uuid, sa.ForeignKey("transcripts.id", ondelete="CASCADE"), nullable=False),
        sa.Column("sequence_number", sa.Integer(), nullable=False), sa.Column("start_ms", sa.BigInteger(), nullable=False),
        sa.Column("end_ms", sa.BigInteger(), nullable=False), sa.Column("content", sa.Text(), nullable=False), sa.Column("translation", sa.Text()),
        sa.UniqueConstraint("transcript_id", "sequence_number", name="transcript_segments_transcript_id_sequence_number_key"),
        sa.CheckConstraint("start_ms >= 0", name="transcript_segments_start_ms_check"),
        sa.CheckConstraint("end_ms > start_ms", name="transcript_segments_check"))
    op.create_index("idx_segments_transcript_start", "transcript_segments", ["transcript_id", "start_ms"])
    op.create_table("vocabulary", uid(), sa.Column("lemma", sa.String(150), nullable=False),
        sa.Column("language_code", sa.String(10), nullable=False, server_default="en"),
        sa.Column("phonetic", sa.String(150)), sa.Column("part_of_speech", sa.String(50)),
        sa.Column("definition", sa.Text()), timestamp("created_at"),
        sa.UniqueConstraint("language_code", "lemma", name="vocabulary_language_code_lemma_key"))
    op.create_table("user_vocabulary", uid(),
        sa.Column("user_id", uuid, sa.ForeignKey("users.id", ondelete="CASCADE"), nullable=False),
        sa.Column("vocabulary_id", uuid, sa.ForeignKey("vocabulary.id", ondelete="CASCADE"), nullable=False),
        sa.Column("video_id", uuid, sa.ForeignKey("videos.id", ondelete="SET NULL")),
        sa.Column("transcript_segment_id", sa.BigInteger(), sa.ForeignKey("transcript_segments.id", ondelete="SET NULL")),
        sa.Column("context_sentence", sa.Text()), timestamp("saved_at"),
        sa.UniqueConstraint("user_id", "vocabulary_id", name="user_vocabulary_user_id_vocabulary_id_key"))
    op.create_index("idx_user_vocabulary_user", "user_vocabulary", ["user_id"])
    op.create_table("learning_progress",
        sa.Column("user_id", uuid, sa.ForeignKey("users.id", ondelete="CASCADE"), primary_key=True),
        sa.Column("video_id", uuid, sa.ForeignKey("videos.id", ondelete="CASCADE"), primary_key=True),
        sa.Column("position_ms", sa.BigInteger(), nullable=False, server_default="0"),
        sa.Column("is_completed", sa.Boolean(), nullable=False, server_default=sa.false()),
        timestamp("last_watched_at"), timestamp("updated_at"),
        sa.CheckConstraint("position_ms >= 0", name="learning_progress_position_ms_check"))


def downgrade() -> None:
    """Downgrade schema."""
    pass
