package com.example.englishthroughvideo;

import android.graphics.Color;
import android.graphics.Typeface;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;

/** Quiz content hosted inside the review screen; it does not alter the personal flashcard session. */
final class InlineVideoQuiz {
    private final AppCompatActivity activity;
    private final ScrollView panel;
    private LinearLayout content;
    private JSONArray videos;
    private final List<String> terms = new ArrayList<>(), meanings = new ArrayList<>();
    private String videoId, videoTitle, selected;
    private int index, score, generation;
    private boolean answered, initialized, saved, saving;

    InlineVideoQuiz(AppCompatActivity activity, ScrollView panel) { this.activity = activity; this.panel = panel; }
    private int dp(int n) { return Math.round(n * activity.getResources().getDisplayMetrics().density); }
    private TextView text(String value, int size, int color, boolean bold) {
        TextView result = new TextView(activity); result.setText(value); result.setTextSize(size); result.setTextColor(color);
        if (bold) result.setTypeface(null, Typeface.BOLD); return result;
    }
    private void reset() {
        panel.removeAllViews(); content = new LinearLayout(activity); content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(0, dp(12), 0, dp(12)); panel.addView(content); panel.scrollTo(0, 0);
    }
    private void button(String label, boolean primary, Runnable action) {
        TextView v = text(label, 15, primary ? Color.WHITE : 0xFF0F172A, primary);
        v.setBackgroundResource(primary ? R.drawable.bg_chip_selected : R.drawable.bg_card_white);
        v.setPadding(dp(15), dp(14), dp(15), dp(14)); v.setOnClickListener(w -> action.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.bottomMargin = dp(10); content.addView(v, lp);
    }
    void start() { if (!initialized) { initialized = true; showSelector(); } }
    private void showSelector() {
        generation++; videoId = null; reset();
        content.addView(text("Chọn video để làm trắc nghiệm", 17, 0xFF0F172A, true));
        EditText search = new EditText(activity); search.setSingleLine(true); search.setHint("Tìm video"); content.addView(search);
        TextView status = text("Đang tải video…", 14, 0xFF64748B, false); content.addView(status);
        LinearLayout list = new LinearLayout(activity); list.setOrientation(LinearLayout.VERTICAL); content.addView(list);
        Runnable render = () -> {
            if (videos == null) return;
            list.removeAllViews(); String query = search.getText().toString().trim().toLowerCase(Locale.ROOT); int count = 0;
            for (int i = 0; i < videos.length(); i++) {
                JSONObject video = videos.optJSONObject(i); if (video == null) continue;
                String id = video.optString("id", ""), title = video.optString("title", "Video");
                if (id.isEmpty() || !title.toLowerCase(Locale.ROOT).contains(query)) continue;
                count++; TextView row = text(title + "  ›", 15, 0xFF0F172A, false);
                row.setBackgroundResource(R.drawable.bg_card_white); row.setPadding(dp(14), dp(13), dp(14), dp(13));
                row.setOnClickListener(v -> loadVideo(id, title));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.bottomMargin = dp(8); list.addView(row, lp);
            }
            status.setText(count == 0 ? "Không tìm thấy video." : count + " video");
        };
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            public void onTextChanged(CharSequence s, int start, int before, int count) { render.run(); }
            public void afterTextChanged(Editable e) { }
        });
        if (videos != null) { render.run(); return; }
        int current = generation;
        BackendApi.run(activity, () -> (JSONArray) BackendApi.send("/videos", "GET", null, null, null), result -> {
            if (current != generation) return; videos = result; render.run();
        }, error -> { if (current == generation) status.setText("Không tải được video: " + error); });
    }
    private void addItems(JSONArray array) {
        if (array == null) return;
        for (int i = 0; i < array.length(); i++) {
            JSONObject item = array.optJSONObject(i); if (item == null) continue;
            String term = item.optString("title", "").trim(), meaning = item.optString("explanation_vi", "").trim();
            if (!term.isEmpty() && !meaning.isEmpty() && !"null".equals(meaning)) { terms.add(term); meanings.add(meaning); }
        }
    }
    private void loadVideo(String id, String title) {
        videoId = id; videoTitle = title; index = score = 0; answered = saved = saving = false; selected = null;
        int current = ++generation; reset(); TextView status = text("Đang tải nội dung bài học…", 15, 0xFF64748B, false); content.addView(status);
        String token = BackendApi.token;
        BackendApi.run(activity, () -> {
            JSONObject data;
            try { data = (JSONObject) BackendApi.send("/videos/" + id + "/learning-content", "GET", null, null, token); }
            catch (BackendApi.ApiException error) { if (error.status != 404) throw error; data = new JSONObject(); }
            JSONArray vocab = data.optJSONArray("vocabulary"), grammar = data.optJSONArray("grammar");
            if ((vocab == null || vocab.length() == 0) && (grammar == null || grammar.length() == 0)) {
                JSONArray old = (JSONArray) BackendApi.send("/videos/" + id + "/vocabulary?limit=50", "GET", null, null, token);
                JSONArray converted = new JSONArray();
                for (int i = 0; i < old.length(); i++) { JSONObject word = old.optJSONObject(i); if (word != null) converted.put(new JSONObject().put("title", word.optString("lemma", "")).put("explanation_vi", word.optString("definition", ""))); }
                data = new JSONObject().put("vocabulary", converted);
            }
            return data;
        }, data -> {
            if (current != generation) return; terms.clear(); meanings.clear(); addItems(data.optJSONArray("vocabulary")); addItems(data.optJSONArray("grammar"));
            if (new LinkedHashSet<>(meanings).size() < 2) { reset(); content.addView(text("Bài này chưa đủ nội dung để tạo câu hỏi.", 15, 0xFF64748B, false)); button("Chọn video khác", false, this::showSelector); }
            else showQuestion();
        }, error -> { if (current == generation) { status.setText("Không tải được bài học: " + error); button("Chọn video khác", false, this::showSelector); } });
    }
    private void showQuestion() {
        reset();
        TextView title = text(videoTitle, 14, 0xFF64748B, false); title.setPadding(0, 0, 0, dp(10)); content.addView(title);
        button("‹ Chọn video khác", false, this::showSelector);
        if (index >= terms.size()) { showResult(); return; }
        TextView count = text("Câu " + (index + 1) + " / " + terms.size(), 14, 0xFF64748B, false); count.setPadding(0, dp(6), 0, dp(10)); content.addView(count);
        content.addView(text("Chọn nghĩa phù hợp:", 15, 0xFF64748B, false));
        TextView term = text(terms.get(index), 22, 0xFF4F46E5, true); term.setPadding(0, dp(8), 0, dp(16)); content.addView(term);
        String correct = meanings.get(index);
        List<String> choices = VideoPracticeOptions.build(correct, meanings, index * 37L + videoId.hashCode());
        for (String choice : choices) {
            String label = answered && choice.equals(correct) ? "✓  " + choice : answered && choice.equals(selected) ? "✗  " + choice : choice;
            TextView v = text(label, 15, 0xFF0F172A, false);
            v.setBackgroundResource(answered && choice.equals(correct) ? R.drawable.bg_practice_green
                    : answered && choice.equals(selected) ? R.drawable.bg_practice_wrong : R.drawable.bg_card_white);
            if (answered && choice.equals(selected) && !choice.equals(correct)) v.setTextColor(0xFFB91C1C);
            v.setPadding(dp(18), dp(17), dp(18), dp(17)); v.setLineSpacing(dp(4), 1f);
            v.setOnClickListener(w -> { if (!answered) { answered = true; selected = choice; if (choice.equals(correct)) score++; showQuestion(); } });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.bottomMargin = dp(14); content.addView(v, lp);
        }
        if (answered) {
            TextView feedback = text(correct.equals(selected) ? "Chính xác!" : "Đáp án đúng: " + correct, 15, 0xFF15803D, true);
            feedback.setPadding(0, dp(4), 0, dp(12)); content.addView(feedback);
            button(index == terms.size() - 1 ? "Xem kết quả" : "Câu tiếp theo ›", true, () -> { index++; answered = false; selected = null; showQuestion(); });
        }
    }
    private void showResult() {
        content.addView(text("Bạn trả lời đúng " + score + " / " + terms.size() + " câu.", 20, 0xFF0F172A, true));
        TextView status = text(saved ? "Đã lưu tiến độ bài học." : "Đang lưu tiến độ…", 14, 0xFF64748B, false); status.setPadding(0, dp(10), 0, dp(10)); content.addView(status);
        if (!saved && !saving) save(status);
        button("Ôn lại", true, () -> { generation++; index = score = 0; answered = saved = saving = false; selected = null; showQuestion(); });
        button("Chọn video khác", false, this::showSelector);
    }
    private void save(TextView status) {
        saving = true; int current = generation, correct = score, total = terms.size(); String id = videoId, token = BackendApi.token;
        BackendApi.run(activity, () -> BackendApi.send("/users/me/lesson-practice/" + id, "PUT", "application/json",
                new JSONObject().put("activity", "quiz").put("quiz_correct", correct).put("quiz_total", total).toString(), token), result -> {
            if (current != generation) return; saving = false; saved = true; status.setText("Đã lưu tiến độ bài học.");
        }, error -> { if (current != generation) return; saving = false; status.setText("Chưa lưu được. Chạm để thử lại."); status.setOnClickListener(v -> save(status)); });
    }
}
