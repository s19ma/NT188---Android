"""Store curated vocabulary and grammar independently for each video."""
from alembic import op
import sqlalchemy as sa
from sqlalchemy.dialects import postgresql

revision = "d73c91b2e480"
down_revision = "b52d4e6f903a"
branch_labels = None
depends_on = None


def upgrade():
    op.create_table(
        "video_learning_items",
        sa.Column("id", postgresql.UUID(as_uuid=True), primary_key=True, server_default=sa.text("gen_random_uuid()")),
        sa.Column("video_id", postgresql.UUID(as_uuid=True), sa.ForeignKey("videos.id", ondelete="CASCADE"), nullable=False),
        sa.Column("kind", sa.String(20), nullable=False),
        sa.Column("position", sa.Integer(), nullable=False),
        sa.Column("title", sa.Text(), nullable=False),
        sa.Column("explanation_vi", sa.Text(), nullable=False),
        sa.Column("example", sa.Text(), nullable=True),
        sa.Column("source_kind", sa.String(30), nullable=False),
        sa.Column("source_url", sa.Text(), nullable=True),
        sa.CheckConstraint("kind IN ('vocabulary', 'grammar')", name="video_learning_items_kind_check"),
        sa.CheckConstraint("position > 0", name="video_learning_items_position_check"),
        sa.UniqueConstraint("video_id", "kind", "position", name="video_learning_items_video_kind_position_key"),
    )


def downgrade():
    op.drop_table("video_learning_items")
