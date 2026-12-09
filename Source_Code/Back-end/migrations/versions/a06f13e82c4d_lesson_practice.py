"""Track completed practice for each user and video."""
from alembic import op
import sqlalchemy as sa
from sqlalchemy.dialects import postgresql

revision = "a06f13e82c4d"
down_revision = "f95e04d6a127"
branch_labels = None
depends_on = None


def upgrade():
    op.create_table(
        "lesson_practice_progress",
        sa.Column("user_id", postgresql.UUID(as_uuid=True), sa.ForeignKey("users.id", ondelete="CASCADE"), primary_key=True),
        sa.Column("video_id", postgresql.UUID(as_uuid=True), sa.ForeignKey("videos.id", ondelete="CASCADE"), primary_key=True),
        sa.Column("flashcard_completed", sa.Boolean(), nullable=False, server_default=sa.false()),
        sa.Column("quiz_completed", sa.Boolean(), nullable=False, server_default=sa.false()),
        sa.Column("quiz_correct", sa.Integer(), nullable=True),
        sa.Column("quiz_total", sa.Integer(), nullable=True),
        sa.Column("quiz_completed_at", sa.DateTime(timezone=True), nullable=True),
        sa.Column("updated_at", sa.DateTime(timezone=True), nullable=False, server_default=sa.func.now()),
        sa.CheckConstraint("(quiz_correct IS NULL AND quiz_total IS NULL) OR (quiz_correct IS NOT NULL AND quiz_total IS NOT NULL AND quiz_total > 0 AND quiz_correct BETWEEN 0 AND quiz_total)", name="lesson_practice_quiz_score_check"),
    )


def downgrade():
    op.drop_table("lesson_practice_progress")
