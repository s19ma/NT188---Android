"""Add per-user avatars, forward-only activity metrics, and optional vocabulary CEFR."""
from alembic import op
import sqlalchemy as sa
from sqlalchemy.dialects.postgresql import UUID

revision = 'a91b4d2f8c03'
down_revision = 'f12a8b7c4e3d'
branch_labels = None
depends_on = None


def upgrade():
    op.add_column('vocabulary', sa.Column('cefr_level', sa.String(2), nullable=True))
    op.create_check_constraint('vocabulary_cefr_level_check', 'vocabulary', "cefr_level IS NULL OR cefr_level IN ('A1','A2','B1','B2','C1','C2')")
    op.create_table('user_avatars', sa.Column('user_id', UUID(as_uuid=True), sa.ForeignKey('users.id', ondelete='CASCADE'), primary_key=True), sa.Column('image_data', sa.LargeBinary(), nullable=False))
    op.create_table('review_events', sa.Column('id', UUID(as_uuid=True), primary_key=True, server_default=sa.text('gen_random_uuid()')), sa.Column('user_id', UUID(as_uuid=True), sa.ForeignKey('users.id', ondelete='CASCADE'), nullable=False), sa.Column('rating', sa.String(10), nullable=False), sa.Column('reviewed_at', sa.DateTime(timezone=True), nullable=False, server_default=sa.func.now()))
    op.create_index('ix_review_events_user_id', 'review_events', ['user_id'])
    op.create_table('watch_events', sa.Column('user_id', UUID(as_uuid=True), sa.ForeignKey('users.id', ondelete='CASCADE'), primary_key=True), sa.Column('event_id', UUID(as_uuid=True), primary_key=True), sa.Column('video_id', UUID(as_uuid=True), sa.ForeignKey('videos.id', ondelete='CASCADE'), nullable=False), sa.Column('duration_ms', sa.BigInteger(), nullable=False), sa.Column('created_at', sa.DateTime(timezone=True), nullable=False, server_default=sa.func.now()), sa.CheckConstraint('duration_ms > 0 AND duration_ms <= 300000', name='watch_event_duration_check'))


def downgrade():
    op.drop_table('watch_events')
    op.drop_index('ix_review_events_user_id', table_name='review_events')
    op.drop_table('review_events')
    op.drop_table('user_avatars')
    op.drop_constraint('vocabulary_cefr_level_check', 'vocabulary', type_='check')
    op.drop_column('vocabulary', 'cefr_level')
