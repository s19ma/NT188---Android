from datetime import datetime
from typing import Optional

from pydantic import BaseModel


class LearningStatisticsResponse(BaseModel):
    saved_words: int
    new_words: int
    learning_words: int
    learned_words: int
    due_flashcards: int
    total_reviews: int
    videos_in_progress: int
    videos_completed: int
    last_activity_at: Optional[datetime] = None
    measured_reviews: int = 0
    successful_reviews: int = 0
    review_accuracy: Optional[float] = None
    watch_time_ms: int = 0
    cefr_counts: dict[str, int] = {}
    unclassified_words: int = 0
    daily_goal_remaining: int = 0
