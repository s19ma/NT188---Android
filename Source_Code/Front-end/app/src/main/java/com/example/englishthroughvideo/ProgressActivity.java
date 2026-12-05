package com.example.englishthroughvideo;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.graphics.Color;
import org.json.JSONObject;
import androidx.appcompat.app.AppCompatActivity;

public class ProgressActivity extends AppCompatActivity {
    private LinearLayout metrics;
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.layout_8_ti_n_h_c_t_p);
        View due = findViewById(R.id.tv_stat_due_cards);
        if (due != null && due.getParent() instanceof View && ((View) due.getParent()).getParent() instanceof View) {
            View row = (View) ((View) due.getParent()).getParent();
            if (row.getParent() instanceof LinearLayout) {
                metrics = new LinearLayout(this);
                metrics.setOrientation(LinearLayout.VERTICAL);
                int padding = Math.round(16 * getResources().getDisplayMetrics().density);
                metrics.setPadding(padding, padding, padding, padding);
                metrics.setBackgroundResource(R.drawable.bg_card_white);
                ((LinearLayout) row.getParent()).addView(metrics);
            }
        }

        // Bottom Navigation Bar Setup
        View navHome = findViewById(R.id.nav_home);
        if (navHome != null) {
            navHome.setOnClickListener(v -> startActivity(new Intent(ProgressActivity.this, HomeActivity.class)));
        }

        View navVocabulary = findViewById(R.id.nav_vocabulary);
        if (navVocabulary != null) {
            navVocabulary.setOnClickListener(v -> startActivity(new Intent(ProgressActivity.this, VocabularyActivity.class)));
        }

        View navFlashcard = findViewById(R.id.nav_flashcard);
        if (navFlashcard != null) {
            navFlashcard.setOnClickListener(v -> startActivity(new Intent(ProgressActivity.this, FlashcardActivity.class)));
        }

        View navProgress = findViewById(R.id.nav_progress);
        if (navProgress != null) {
            navProgress.setOnClickListener(v -> {
                // Already on Progress
            });
        }

        View navProfile = findViewById(R.id.nav_profile);
        if (navProfile != null) {
            navProfile.setOnClickListener(v -> startActivity(new Intent(ProgressActivity.this, ProfileActivity.class)));
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (BackendApi.token == null) BackendApi.token = SessionManager.load(this);
        if (BackendApi.token == null) return;
        BackendApi.run(this, () -> (JSONObject) BackendApi.send("/users/me/statistics", "GET", null, null, BackendApi.token), stats -> {
            ((TextView) findViewById(R.id.tv_stat_learned_words)).setText(String.valueOf(stats.optInt("learned_words")));
            ((TextView) findViewById(R.id.tv_stat_completed_videos)).setText(String.valueOf(stats.optInt("videos_completed")));
            ((TextView) findViewById(R.id.tv_stat_saved_words)).setText(String.valueOf(stats.optInt("saved_words")));
            ((TextView) findViewById(R.id.tv_stat_due_cards)).setText(String.valueOf(stats.optInt("due_flashcards")));
            ((TextView) findViewById(R.id.tv_progress_summary)).setText(
                    stats.optInt("videos_in_progress") + " video đang học · " + stats.optInt("total_reviews") + " lượt ôn");
            renderMetrics(stats);
        }, error -> ((TextView) findViewById(R.id.tv_progress_summary)).setText(error));
    }

    private void renderMetrics(JSONObject stats) {
        if (metrics == null) return;
        metrics.removeAllViews();
        addLine("Thống kê từ khi cập nhật", true);
        if (stats.isNull("review_accuracy")) addLine("Tỷ lệ ghi nhớ: Chưa có dữ liệu", false);
        else addLine("Tỷ lệ ghi nhớ: " + stats.optDouble("review_accuracy") + "% (" + stats.optInt("successful_reviews") + "/" + stats.optInt("measured_reviews") + ")", false);
        long minutes = stats.optLong("watch_time_ms") / 60000;
        addLine("Thời gian xem: " + (minutes / 60) + " giờ " + (minutes % 60) + " phút", false);
        addLine("Trình độ từ vựng (CEFR)", true);
        JSONObject counts = stats.optJSONObject("cefr_counts");
        int total = stats.optInt("saved_words");
        for (String level : new String[]{"A1", "A2", "B1", "B2", "C1", "C2"}) {
            int count = counts == null ? 0 : counts.optInt(level);
            addLine(level + ": " + count + " từ", false);
            ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
            bar.setMax(Math.max(1, total)); bar.setProgress(count);
            metrics.addView(bar, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, Math.round(8 * getResources().getDisplayMetrics().density)));
        }
        addLine("Chưa phân loại: " + stats.optInt("unclassified_words") + " từ", false);
        addLine("Còn " + stats.optInt("daily_goal_remaining") + " thẻ trong mục tiêu hôm nay", false);
    }

    private void addLine(String value, boolean bold) {
        TextView line = new TextView(this);
        line.setText(value); line.setTextColor(Color.parseColor("#334155"));
        line.setTextSize(bold ? 16 : 14);
        if (bold) line.setTypeface(null, android.graphics.Typeface.BOLD);
        line.setPadding(0, 12, 0, 8);
        metrics.addView(line);
    }
}
