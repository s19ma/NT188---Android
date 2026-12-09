"""Add up to three ordered topic tags per video."""
from alembic import op
import sqlalchemy as sa
from sqlalchemy.dialects import postgresql

revision = "f95e04d6a127"
down_revision = "d73c91b2e480"
branch_labels = None
depends_on = None


def upgrade():
    op.create_table(
        "video_tags",
        sa.Column("video_id", postgresql.UUID(as_uuid=True), sa.ForeignKey("videos.id", ondelete="CASCADE"), primary_key=True),
        sa.Column("position", sa.SmallInteger(), primary_key=True),
        sa.Column("tag", sa.String(40), nullable=False),
        sa.CheckConstraint("position BETWEEN 1 AND 3", name="video_tags_position_check"),
        sa.CheckConstraint("length(trim(tag)) BETWEEN 1 AND 40", name="video_tags_nonempty_check"),
        sa.UniqueConstraint("video_id", "tag", name="video_tags_video_tag_key"),
    )
    op.create_index("ix_video_tags_tag", "video_tags", ["tag"])


def downgrade():
    op.drop_index("ix_video_tags_tag", table_name="video_tags")
    op.drop_table("video_tags")
