"""Record first video completion without fabricating historical dates."""
from alembic import op
import sqlalchemy as sa
from sqlalchemy.dialects.postgresql import UUID

revision = "b52d4e6f903a"
down_revision = "f12a8b7c4e3d"
branch_labels = None
depends_on = None


def upgrade():
    op.create_table("video_completions",
        sa.Column("user_id", UUID(as_uuid=True), sa.ForeignKey("users.id", ondelete="CASCADE"), primary_key=True),
        sa.Column("video_id", UUID(as_uuid=True), sa.ForeignKey("videos.id", ondelete="CASCADE"), primary_key=True),
        sa.Column("activity_date", sa.Date(), nullable=False),
        sa.Column("completed_at", sa.DateTime(timezone=True), server_default=sa.func.now(), nullable=False))
    op.create_index("ix_video_completions_activity_date", "video_completions", ["activity_date"])


def downgrade():
    op.drop_index("ix_video_completions_activity_date", table_name="video_completions")
    op.drop_table("video_completions")
