package com.example.englishthroughvideo;

import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import org.json.JSONArray;
import org.json.JSONObject;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/** Schedule uses the same authenticated due queue as the review screen. */
public class SpacedRepetitionActivity extends AppCompatActivity {
    private LinearLayout content;
    private int loadVersion;
    private final TimeZone vietnam = TimeZone.getTimeZone("Asia/Ho_Chi_Minh");
    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }
    private TextView text(String value, int size, int color, boolean bold) {
        TextView view = new TextView(this); view.setText(value); view.setTextSize(size); view.setTextColor(color);
        if (bold) view.setTypeface(null, Typeface.BOLD); view.setLineSpacing(dp(3), 1f); return view;
    }
    private LinearLayout card() {
        LinearLayout view = new LinearLayout(this); view.setOrientation(LinearLayout.VERTICAL);
        view.setPadding(dp(18), dp(16), dp(18), dp(16)); view.setBackgroundResource(R.drawable.bg_card_white);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.bottomMargin = dp(16);
        content.addView(view, lp); return view;
    }
    private void renderShell() {
        ScrollView scroll = new ScrollView(this); scroll.setFillViewport(true); scroll.setBackgroundColor(0xFFF8FAFC);
        content = new LinearLayout(this); content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(20), dp(32), dp(20), dp(32)); scroll.addView(content); setContentView(scroll);
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(scroll, (view, insets) -> {
            androidx.core.graphics.Insets bars = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom); return insets;
        });
        TextView back = text("‹  Quay lại", 16, 0xFF4F46E5, true); back.setPadding(0, 0, 0, dp(16));
        back.setOnClickListener(v -> finish()); content.addView(back);
        TextView hero = text("Lịch ôn tập\nTheo dõi những từ cần ôn mỗi ngày", 20, Color.WHITE, true);
        hero.setPadding(dp(18), dp(18), dp(18), dp(18)); hero.setBackgroundResource(R.drawable.bg_hero_gradient);
        LinearLayout.LayoutParams heroParams = new LinearLayout.LayoutParams(-1, -2); heroParams.bottomMargin = dp(18); content.addView(hero, heroParams);
    }
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        androidx.core.view.WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView()).setAppearanceLightStatusBars(true);
        renderShell();
    }
    @Override protected void onResume() { super.onResume(); load(); }
    private void load() {
        if (BackendApi.token == null) BackendApi.token = SessionManager.load(this);
        if (BackendApi.token == null) { startActivity(new Intent(this, LoginActivity.class)); finish(); return; }
        int version = ++loadVersion; renderShell();
        TextView loading = text("Đang tải lịch ôn…", 15, 0xFF64748B, false); content.addView(loading);
        String token = BackendApi.token;
        BackendApi.run(this, () -> {
            JSONObject overview = (JSONObject) BackendApi.send("/users/me/flashcards/overview", "GET", null, null, token);
            JSONArray due = (JSONArray) BackendApi.send("/users/me/flashcards?due_only=true&limit=30", "GET", null, null, token);
            List<JSONObject> upcoming = new ArrayList<>();
            for (int skip = 0; ; skip += 100) {
                JSONArray page = (JSONArray) BackendApi.send("/users/me/vocabulary?skip=" + skip + "&limit=100", "GET", null, null, token);
                for (int i = 0; i < page.length(); i++) {
                    JSONObject row = page.optJSONObject(i); if (row == null) continue;
                    Date next = parseTime(row.optString("next_review_at", ""));
                    if (next != null && next.getTime() > System.currentTimeMillis()) upcoming.add(row);
                }
                if (page.length() < 100) break;
            }
            upcoming.sort((a, b) -> parseTime(a.optString("next_review_at")).compareTo(parseTime(b.optString("next_review_at"))));
            return new Schedule(overview, due, upcoming);
        }, data -> { if (version == loadVersion) showSchedule(data); }, error -> {
            if (version != loadVersion) return;
            loading.setText("Không tải được lịch ôn. " + error + "\nChạm để thử lại."); loading.setTextColor(0xFFB91C1C); loading.setOnClickListener(v -> load());
        });
    }
    private Date parseTime(String value) {
        if (value == null || value.isEmpty() || value.equals("null")) return null;
        String normalized = value.replaceFirst("(\\.\\d{3})\\d+", "$1");
        for (String pattern : new String[]{"yyyy-MM-dd'T'HH:mm:ss.SSSXXX", "yyyy-MM-dd'T'HH:mm:ssXXX"}) {
            try {
                SimpleDateFormat parser = new SimpleDateFormat(pattern, Locale.US);
                parser.setLenient(false);
                return parser.parse(normalized);
            } catch (java.text.ParseException ignored) { }
        }
        return null;
    }
    private void showSchedule(Schedule schedule) {
        renderShell();
        int due = schedule.overview.optInt("due"), total = schedule.overview.optInt("daily_goal_total"), remaining = schedule.overview.optInt("daily_goal_remaining");
        LinearLayout overview = card(); overview.setBackgroundResource(R.drawable.bg_practice_soft);
        overview.addView(text("Tổng quan hôm nay", 17, 0xFF1E1B4B, true));
        TextView stats = text(due + " thẻ đến hạn  ·  " + remaining + "/" + total + " thẻ còn trong mục tiêu", 15, 0xFF4338CA, false);
        stats.setPadding(0, dp(8), 0, 0); overview.addView(stats);
        TextView note = text("Mục tiêu tối đa 30 thẻ mỗi ngày. Thẻ chọn Lặp lại sẽ đến hạn sau 10 phút.", 13, 0xFF64748B, false);
        note.setPadding(0, dp(8), 0, 0); overview.addView(note);
        LinearLayout dueCard = card(); dueCard.addView(text("●  Thẻ đến hạn (" + schedule.due.length() + ")", 17, 0xFF0F172A, true));
        if (schedule.due.length() == 0) addEmpty(dueCard, "Chưa có thẻ đến hạn. Hãy quay lại khi đến giờ ôn.");
        else for (int i = 0; i < schedule.due.length(); i++) addWord(dueCard, schedule.due.optJSONObject(i), "Đến hạn", true);
        LinearLayout future = card(); future.addView(text("◷  Lịch sắp tới", 17, 0xFF0F172A, true));
        if (schedule.upcoming.isEmpty()) addEmpty(future, "Chưa có thẻ nào được hẹn ôn sau.");
        else {
            int shown = Math.min(10, schedule.upcoming.size());
            SimpleDateFormat format = new SimpleDateFormat("HH:mm · dd/MM/yyyy", new Locale("vi", "VN")); format.setTimeZone(vietnam);
            for (int i = 0; i < shown; i++) {
                JSONObject item = schedule.upcoming.get(i); Date when = parseTime(item.optString("next_review_at"));
                addWord(future, item, format.format(when), false);
            }
            if (schedule.upcoming.size() > shown) addEmpty(future, "Hiển thị 10 thẻ gần nhất trong " + schedule.upcoming.size() + " thẻ sắp tới.");
        }
        TextView start = text("Bắt đầu ôn tập", 16, Color.WHITE, true); start.setGravity(Gravity.CENTER);
        start.setPadding(dp(16), dp(15), dp(16), dp(15)); start.setBackgroundResource(R.drawable.bg_chip_selected);
        start.setEnabled(due > 0); start.setAlpha(due > 0 ? 1f : 0.45f);
        start.setOnClickListener(v -> startActivity(new Intent(this, FlashcardActivity.class)));
        content.addView(start, new LinearLayout.LayoutParams(-1, -2));
    }
    private void addEmpty(LinearLayout target, String message) {
        TextView value = text(message, 14, 0xFF64748B, false); value.setPadding(0, dp(12), 0, 0); target.addView(value);
    }
    private void addWord(LinearLayout target, JSONObject row, String when, boolean isDue) {
        if (row == null) return; JSONObject vocab = row.optJSONObject("vocabulary");
        String word = vocab == null ? "Từ vựng" : vocab.optString("lemma", "Từ vựng");
        LinearLayout line = new LinearLayout(this); line.setOrientation(LinearLayout.HORIZONTAL); line.setGravity(Gravity.CENTER_VERTICAL);
        line.setPadding(dp(12), dp(12), dp(12), dp(12)); line.setBackgroundResource(isDue ? R.drawable.bg_practice_green : R.drawable.bg_practice_soft);
        TextView name = text(word, 15, 0xFF0F172A, true); line.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
        TextView date = text(when, 12, isDue ? 0xFF15803D : 0xFF4338CA, true); date.setGravity(Gravity.END); line.addView(date);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.topMargin = dp(10); target.addView(line, lp);
    }
    private static final class Schedule {
        final JSONObject overview; final JSONArray due; final List<JSONObject> upcoming;
        Schedule(JSONObject overview, JSONArray due, List<JSONObject> upcoming) { this.overview = overview; this.due = due; this.upcoming = upcoming; }
    }
}
