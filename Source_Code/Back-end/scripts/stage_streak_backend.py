"""Apply the streak-only changes to a copy of the deployed backend."""
import sys
from pathlib import Path

root = Path(sys.argv[1])

def replace(path, old, new):
    path = root / path
    text = path.read_text(encoding="utf-8")
    if text.count(old) != 1:
        raise RuntimeError(f"Unexpected deployment source: {path}")
    path.write_text(text.replace(old, new, 1), encoding="utf-8")

replace("app/models/__init__.py", "from app.models.learning_progress import LearningProgress # noqa: F401", "from app.models.learning_progress import LearningProgress # noqa: F401\nfrom app.models.video_completion import VideoCompletion # noqa: F401")
replace("app/api/v1/endpoints/progress.py", "from app.models.video import Video", "from app.models.video import Video\nfrom app.models.video_completion import VideoCompletion\nfrom app.services.streak import VIETNAM\nfrom sqlalchemy.dialects.postgresql import insert")
replace("app/api/v1/endpoints/progress.py", "    now = datetime.now(timezone.utc)\n    row = db.scalar(\n        select(LearningProgress)", "    now = datetime.now(timezone.utc)\n    db.execute(select(User.id).where(User.id == current_user.id).with_for_update())\n    row = db.scalar(\n        select(LearningProgress)")
replace("app/api/v1/endpoints/progress.py", "    if row is None:\n        row = LearningProgress(", "    newly_completed = body.is_completed and (row is None or not row.is_completed)\n    if row is None:\n        row = LearningProgress(")
replace("app/api/v1/endpoints/progress.py", "    db.commit()\n    db.refresh(row)", "    if newly_completed:\n        db.execute(insert(VideoCompletion).values(user_id=current_user.id, video_id=video_id, activity_date=now.astimezone(VIETNAM).date(), completed_at=now).on_conflict_do_nothing())\n    db.commit()\n    db.refresh(row)")
replace("app/api/v1/endpoints/statistics.py", "from app.models.learning_day import LearningDay", "from app.models.learning_day import LearningDay\nfrom app.models.video_completion import VideoCompletion")
replace("app/api/v1/endpoints/statistics.py", "    return {\"current_streak\": count, \"today\": today.isoformat(), \"week\": [\n        {\"date\": day.isoformat(), \"active\": active} for day, active in week]}", "    completed = dict(db.execute(select(VideoCompletion.activity_date, func.count()).where(VideoCompletion.user_id == current_user.id, VideoCompletion.activity_date >= week[0][0], VideoCompletion.activity_date <= week[-1][0]).group_by(VideoCompletion.activity_date)).all())\n    return {\"current_streak\": count, \"today\": today.isoformat(), \"week\": [\n        {\"date\": day.isoformat(), \"active\": active, \"completed_videos\": completed.get(day, 0)} for day, active in week]}")
