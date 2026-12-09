package com.example.englishthroughvideo;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.graphics.Color;
import org.json.JSONObject;
import org.json.JSONArray;
import androidx.appcompat.app.AppCompatActivity;

public class ProgressActivity extends AppCompatActivity {
    private TextView streakHeading;
    private LinearLayout streakDays;
    private TextView lessonSummary;
    private ProgressBar weeklyBar;
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        androidx.core.view.WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView()).setAppearanceLightStatusBars(true);
        setContentView(R.layout.layout_8_ti_n_h_c_t_p);
        View screen = ((android.view.ViewGroup) findViewById(android.R.id.content)).getChildAt(0);
        int bottomPadding = screen.getPaddingBottom();
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(screen, (view, insets) -> {
            int bottom = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars()).bottom;
            view.setPadding(view.getPaddingLeft(), view.getPaddingTop(), view.getPaddingRight(), bottomPadding + bottom);
            return insets;
        });
        androidx.core.view.ViewCompat.requestApplyInsets(screen);
        TextView summary = findViewById(R.id.tv_progress_summary);
        if (summary != null && summary.getParent() instanceof LinearLayout) {
            LinearLayout summaryCard = (LinearLayout) summary.getParent();
            summaryCard.setVisibility(View.GONE);
            summaryCard.setBackgroundResource(R.drawable.bg_practice_soft);
            summary.setTextColor(Color.parseColor("#1E1B4B"));
            for (int i = 0; i < summaryCard.getChildCount(); i++) {
                View child = summaryCard.getChildAt(i);
                if (child instanceof TextView && child != summary) ((TextView) child).setTextColor(Color.parseColor("#64748B"));
            }
        }
        if (summary != null && summary.getParent() instanceof View
                && ((View) summary.getParent()).getParent() instanceof LinearLayout) {
            LinearLayout content = (LinearLayout) ((View) summary.getParent()).getParent();
            int summaryIndex = content.indexOfChild((View) summary.getParent());
            if (summaryIndex > 0 && content.getChildAt(summaryIndex - 1) instanceof TextView) {
                TextView heading = (TextView) content.getChildAt(summaryIndex - 1);
                String header = "▶  English Through Video\n\nTiến độ học tập\nTheo dõi hành trình học mỗi ngày";
                android.text.SpannableString styled = new android.text.SpannableString(header);
                styled.setSpan(new android.text.style.RelativeSizeSpan(0.62f), 0,
                        "▶  English Through Video".length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                int captionStart = header.indexOf("Theo dõi");
                styled.setSpan(new android.text.style.RelativeSizeSpan(0.56f), captionStart,
                        header.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                styled.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.NORMAL), captionStart,
                        header.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                heading.setText(styled);
                heading.setTextColor(Color.WHITE);
                heading.setTextSize(22);
                heading.setBackgroundResource(R.drawable.bg_hero_gradient);
                int inset = Math.round(20 * getResources().getDisplayMetrics().density);
                heading.setPadding(inset, inset, inset, inset);
                LinearLayout.LayoutParams params = (LinearLayout.LayoutParams) heading.getLayoutParams();
                params.width = LinearLayout.LayoutParams.MATCH_PARENT;
                heading.setLayoutParams(params);
            }
        }
        View due = findViewById(R.id.tv_stat_due_cards);
        if (due != null && due.getParent() instanceof View && ((View) due.getParent()).getParent() instanceof View) {
            View row = (View) ((View) due.getParent()).getParent();
            if (row.getParent() instanceof LinearLayout) {
                int padding = Math.round(16 * getResources().getDisplayMetrics().density);
                LinearLayout streakCard = new LinearLayout(this);
                streakCard.setOrientation(LinearLayout.VERTICAL);
                streakCard.setPadding(padding, padding, padding, padding);
                streakCard.setBackgroundResource(R.drawable.bg_card_white);
                streakCard.setElevation(2 * getResources().getDisplayMetrics().density);
                streakHeading = new TextView(this);
                streakHeading.setText("Chuỗi học tập · Đang tải…");
                streakHeading.setTextColor(Color.parseColor("#0F172A"));
                streakHeading.setTextSize(16);
                streakHeading.setTypeface(null, android.graphics.Typeface.BOLD);
                streakCard.addView(streakHeading);
                streakDays = new LinearLayout(this);
                streakDays.setOrientation(LinearLayout.HORIZONTAL);
                streakDays.setPadding(0, padding / 2, 0, 0);
                streakCard.addView(streakDays);
                LinearLayout.LayoutParams streakParams = new LinearLayout.LayoutParams(-1, -2);
                streakParams.topMargin = padding;
                LinearLayout parent = (LinearLayout) row.getParent();
                parent.addView(streakCard, parent.indexOfChild(row) + 1, streakParams);
                lessonSummary = new TextView(this);
                lessonSummary.setTextSize(15);
                lessonSummary.setTextColor(Color.parseColor("#1E1B4B"));
                lessonSummary.setPadding(padding, padding, padding, padding);
                lessonSummary.setBackgroundResource(R.drawable.bg_card_white);
                lessonSummary.setVisibility(View.GONE);
                LinearLayout.LayoutParams overviewParams = new LinearLayout.LayoutParams(-1, -2);
                overviewParams.topMargin = padding;
                LinearLayout overview = new LinearLayout(this);
                overview.setOrientation(LinearLayout.VERTICAL);
                overview.setPadding(padding, padding, padding, padding);
                overview.setBackgroundResource(R.drawable.bg_card_white);
                overview.setElevation(2 * getResources().getDisplayMetrics().density);
                TextView overviewTitle = new TextView(this);
                overviewTitle.setText("◎  Tiến độ tổng quan");
                overviewTitle.setTextColor(Color.parseColor("#0F172A"));
                overviewTitle.setTextSize(16);
                overviewTitle.setTypeface(null, android.graphics.Typeface.BOLD);
                overview.addView(overviewTitle);
                lessonSummary.setPadding(0, padding / 2, 0, padding / 2);
                lessonSummary.setBackgroundColor(Color.TRANSPARENT);
                overview.addView(lessonSummary);
                weeklyBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
                weeklyBar.setMax(7);
                weeklyBar.setProgressTintList(android.content.res.ColorStateList.valueOf(Color.parseColor("#4F46E5")));
                overview.addView(weeklyBar, new LinearLayout.LayoutParams(-1, Math.round(6 * getResources().getDisplayMetrics().density)));
                parent.addView(overview, parent.indexOfChild(streakCard), overviewParams);
            }
        }
        int[] statIds = {R.id.tv_stat_learned_words, R.id.tv_stat_completed_videos,
                R.id.tv_stat_saved_words, R.id.tv_stat_due_cards};
        int[] colors = {0xFFE3F7DF, 0xFFE0EFFD, 0xFFE4F2FF, 0xFFEDE5FF};
        String[] labels = {"ngày liên tiếp", "bài học hoàn thành", "video đã xem", "quiz gần đây"};
        String[] icons = {"🔥", "⚑", "▶", "☑"};
        for (int i = 0; i < statIds.length; i++) {
            View value = findViewById(statIds[i]);
            if (value != null && value.getParent() instanceof View) {
                android.graphics.drawable.GradientDrawable tile = new android.graphics.drawable.GradientDrawable();
                tile.setColor(colors[i]); tile.setCornerRadius(18 * getResources().getDisplayMetrics().density);
                LinearLayout tileView = (LinearLayout) value.getParent();
                tileView.setBackground(tile);
                tileView.setElevation(2 * getResources().getDisplayMetrics().density);
                TextView icon = new TextView(this);
                icon.setText(icons[i]); icon.setTextSize(21); icon.setTextColor(0xFF4F46E5);
                tileView.addView(icon, 0);
                ((TextView) value).setText("–");
                ((TextView) value).setTextSize(28);
                ((TextView) value).setTextColor(0xFF0F172A);
                if (tileView.getChildCount() > 2 && tileView.getChildAt(2) instanceof TextView) {
                    ((TextView) tileView.getChildAt(2)).setText(labels[i]);
                    ((TextView) tileView.getChildAt(2)).setTextColor(0xFF0F172A);
                    ((TextView) tileView.getChildAt(2)).setTextSize(13);
                }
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
        if (BackendApi.token == null) {
            ((TextView) findViewById(R.id.tv_progress_summary)).setText("Đăng nhập để xem tiến độ học tập.");
            if (streakHeading != null) streakHeading.setText("Chuỗi học tập · Chưa đăng nhập");
            return;
        }
        loadStreak();
        loadLessonSummary();
        BackendApi.run(this, () -> (JSONObject) BackendApi.send("/users/me/statistics", "GET", null, null, BackendApi.token), stats -> {
            ((TextView) findViewById(R.id.tv_stat_saved_words)).setText(String.valueOf(
                    stats.optInt("videos_completed") + stats.optInt("videos_in_progress")));
            ((TextView) findViewById(R.id.tv_progress_summary)).setText(
                    stats.optInt("videos_in_progress") + " video đang học · " + stats.optInt("total_reviews") + " lượt ôn từ đã lưu");
        }, error -> ((TextView) findViewById(R.id.tv_progress_summary)).setText(error));
    }

    private void loadLessonSummary() {
        if (lessonSummary == null) return;
        BackendApi.run(this, () -> (JSONObject) BackendApi.send("/users/me/lesson-practice-summary", "GET", null, null, BackendApi.token), data -> {
            JSONObject quiz = data.optJSONObject("latest_quiz");
            ((TextView) findViewById(R.id.tv_stat_completed_videos)).setText(String.valueOf(data.optInt("lessons_completed")));
            ((TextView) findViewById(R.id.tv_stat_due_cards)).setText(quiz == null ? "–" : quiz.optInt("quiz_correct") + "/" + quiz.optInt("quiz_total"));
        }, error -> lessonSummary.setVisibility(View.GONE));
    }

    private void loadStreak() {
        if (streakHeading == null || streakDays == null) return;
        BackendApi.run(this, () -> (JSONObject) BackendApi.send("/users/me/streak", "GET", null, null, BackendApi.token), data -> {
            ((TextView) findViewById(R.id.tv_stat_learned_words)).setText(String.valueOf(data.optInt("current_streak")));
            streakHeading.setText("▦  Chuỗi học tập · Tuần này");
            streakDays.removeAllViews();
            JSONArray week = data.optJSONArray("week");
            if (week == null) return;
            String[] labels = {"T2", "T3", "T4", "T5", "T6", "T7", "CN"};
            int activeDays = 0;
            for (int i = 0; i < week.length(); i++) {
                JSONObject d = week.optJSONObject(i);
                if (d != null && d.optBoolean("active")) activeDays++;
            }
            lessonSummary.setText("Ngày có hoạt động trong tuần: " + activeDays + "/7");
            lessonSummary.setVisibility(View.VISIBLE);
            weeklyBar.setProgress(activeDays);
            for (int i = 0; i < week.length() && i < labels.length; i++) {
                JSONObject day = week.optJSONObject(i);
                if (day == null) continue;
                boolean active = day.optBoolean("active");
                TextView chip = new TextView(this);
                String label = labels[i];
                try {
                    java.text.SimpleDateFormat parser = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US);
                    java.util.Calendar calendar = java.util.Calendar.getInstance();
                    calendar.setTime(parser.parse(day.optString("date")));
                    label = labels[(calendar.get(java.util.Calendar.DAY_OF_WEEK) + 5) % 7];
                } catch (java.text.ParseException ignored) { }
                chip.setText(label + "\n" + (active ? "✓" : "○"));
                chip.setGravity(android.view.Gravity.CENTER);
                chip.setTextSize(12);
                chip.setTextColor(active ? Color.parseColor("#15803D") : Color.parseColor("#94A3B8"));
                chip.setBackgroundResource(active ? R.drawable.bg_practice_green : R.drawable.bg_chip_unselected);
                chip.setOnClickListener(v -> new androidx.appcompat.app.AlertDialog.Builder(this)
                        .setTitle("Ngày " + day.optString("date"))
                        .setMessage("Video hoàn thành: " + day.optInt("completed_videos")
                                + "\nChỉ tính video được ghi nhận từ khi bật tính năng.")
                        .setPositiveButton("Đóng", null).show());
                chip.setContentDescription("Xem video hoàn thành ngày " + day.optString("date"));
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0,
                        Math.round(48 * getResources().getDisplayMetrics().density), 1);
                params.setMarginEnd(Math.round(4 * getResources().getDisplayMetrics().density));
                streakDays.addView(chip, params);
            }
        }, error -> streakHeading.setText("Chuỗi học tập · Chưa tải được"));
    }

}
