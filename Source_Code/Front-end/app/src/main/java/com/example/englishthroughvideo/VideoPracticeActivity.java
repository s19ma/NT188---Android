package com.example.englishthroughvideo;

import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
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

/** A separate practice session for the learning content of one video. */
public class VideoPracticeActivity extends AppCompatActivity {
    private static final int INK = 0xFF0F172A, PURPLE = 0xFF4F46E5, MUTED = 0xFF64748B;
    private final List<Item> items = new ArrayList<>();
    private LinearLayout root;
    private String videoId, videoTitle, mode = "menu";
    private int index, score;
    private int cardIndex, quizIndex, quizScore;
    private boolean cardFlipped, quizAnswered, cardSaved, quizSaved;
    private String quizSelected;
    private final java.util.Set<Integer> viewedCards = new java.util.HashSet<>();
    private boolean flipped, answered;
    private String selectedAnswer;
    private boolean resultSaved, resultSaving;
    private int resultGeneration;
    private TextToSpeech speech;
    private boolean speechReady;
    private boolean openedFromVideo;

    private static final class Item {
        final String title, meaning, example, kind;
        Item(String title, String meaning, String example, String kind) {
            this.title = title; this.meaning = meaning; this.example = example; this.kind = kind;
        }
    }

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        androidx.core.view.WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView()).setAppearanceLightStatusBars(true);
        speech = new TextToSpeech(this, result -> {
            if (result == TextToSpeech.SUCCESS && speech != null) {
                int language = speech.setLanguage(Locale.US);
                speechReady = language != TextToSpeech.LANG_MISSING_DATA && language != TextToSpeech.LANG_NOT_SUPPORTED;
            }
        });
        videoId = getIntent().getStringExtra("VIDEO_ID");
        openedFromVideo = videoId != null && !videoId.isEmpty();
        videoTitle = getIntent().getStringExtra("VIDEO_TITLE");
        String requestedMode = getIntent().getStringExtra("PRACTICE_MODE");
        mode = "quiz".equals(requestedMode) ? "quiz" : "cards";
        if (saved != null) {
            videoId = saved.getString("video_id", videoId);
            videoTitle = saved.getString("video_title", videoTitle);
            mode = saved.getString("mode", "menu");
            index = saved.getInt("index"); score = saved.getInt("score");
            flipped = saved.getBoolean("flipped"); answered = saved.getBoolean("answered");
            selectedAnswer = saved.getString("selected_answer");
            resultSaved = saved.getBoolean("result_saved");
            cardIndex = saved.getInt("card_index"); quizIndex = saved.getInt("quiz_index"); quizScore = saved.getInt("quiz_score");
            cardFlipped = saved.getBoolean("card_flipped"); quizAnswered = saved.getBoolean("quiz_answered");
            cardSaved = saved.getBoolean("card_saved"); quizSaved = saved.getBoolean("quiz_saved"); quizSelected = saved.getString("quiz_selected");
            int[] viewed = saved.getIntArray("viewed_cards"); if (viewed != null) for (int value : viewed) viewedCards.add(value);
        }
        if (BackendApi.token == null) BackendApi.token = SessionManager.load(this);
        if (BackendApi.token == null) {
            startActivity(new Intent(this, LoginActivity.class)); finish(); return;
        }
        if (videoId == null || videoId.isEmpty()) showVideoSelector();
        else loadVideo();
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        out.putString("video_id", videoId); out.putString("video_title", videoTitle);
        out.putString("mode", mode); out.putInt("index", index); out.putInt("score", score);
        out.putBoolean("flipped", flipped); out.putBoolean("answered", answered);
        out.putString("selected_answer", selectedAnswer);
        out.putBoolean("result_saved", resultSaved);
        out.putInt("card_index", cardIndex); out.putInt("quiz_index", quizIndex); out.putInt("quiz_score", quizScore);
        out.putBoolean("card_flipped", cardFlipped); out.putBoolean("quiz_answered", quizAnswered);
        out.putBoolean("card_saved", cardSaved); out.putBoolean("quiz_saved", quizSaved); out.putString("quiz_selected", quizSelected);
        int[] viewed = new int[viewedCards.size()]; int at = 0; for (Integer value : viewedCards) viewed[at++] = value;
        out.putIntArray("viewed_cards", viewed);
        super.onSaveInstanceState(out);
    }

    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }

    private void page(String heading, String caption) {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true); scroll.setBackgroundColor(0xFFF8FAFC);
        root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(30), dp(20), dp(24));
        scroll.addView(root); setContentView(scroll);
        TextView back = text("‹  Quay lại", 15, PURPLE, true);
        back.setPadding(0, dp(4), 0, dp(16));
        back.setOnClickListener(v -> finish());
        root.addView(back);
        root.addView(text(heading, 24, INK, true));
        if (caption != null && !caption.isEmpty()) {
            TextView detail = text(caption, 14, MUTED, false);
            detail.setPadding(0, dp(8), 0, dp(16)); root.addView(detail);
        }
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView view = new TextView(this); view.setText(value); view.setTextSize(size);
        view.setTextColor(color); if (bold) view.setTypeface(null, Typeface.BOLD);
        view.setLineSpacing(dp(2), 1f); return view;
    }

    private TextView action(String value, boolean primary, Runnable click) {
        TextView view = text(value, 16, primary ? Color.WHITE : INK, primary);
        view.setGravity(Gravity.CENTER_VERTICAL); view.setPadding(dp(16), dp(14), dp(16), dp(14));
        view.setBackgroundResource(primary ? R.drawable.bg_chip_selected : R.drawable.bg_card_white);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.bottomMargin = dp(10);
        view.setLayoutParams(lp); view.setClickable(true); view.setFocusable(true);
        view.setOnClickListener(v -> click.run()); return view;
    }

    private void showVideoSelector() {
        mode = "menu"; page("Ôn tập theo video", "Chọn video để học bằng flashcard hoặc trắc nghiệm.");
        EditText search = new EditText(this); search.setSingleLine(true); search.setHint("Tìm video");
        search.setTextSize(16); root.addView(search);
        TextView status = text("Đang tải danh sách…", 14, MUTED, false); root.addView(status);
        LinearLayout list = new LinearLayout(this); list.setOrientation(LinearLayout.VERTICAL); root.addView(list);
        BackendApi.run(this, () -> (JSONArray) BackendApi.send("/videos", "GET", null, null, null), videos -> {
            Runnable render = () -> {
                list.removeAllViews(); String query = search.getText().toString().trim().toLowerCase(Locale.ROOT);
                int count = 0;
                for (int i = 0; i < videos.length(); i++) {
                    JSONObject video = videos.optJSONObject(i); if (video == null) continue;
                    String id = video.optString("id", ""), title = video.optString("title", "Video");
                    if (id.isEmpty() || !title.toLowerCase(Locale.ROOT).contains(query)) continue;
                    count++; list.addView(action(title + "  ›", false, () -> {
                        videoId = id; videoTitle = title;
                        mode = "quiz".equals(getIntent().getStringExtra("SELECTOR_MODE")) ? "quiz" : "cards";
                        loadVideo();
                    }));
                }
                status.setText(count == 0 ? "Không tìm thấy video." : count + " video");
            };
            search.addTextChangedListener(new TextWatcher() {
                public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
                public void onTextChanged(CharSequence s, int start, int before, int count) { render.run(); }
                public void afterTextChanged(Editable value) { }
            }); render.run();
        }, status::setText);
    }

    private void loadVideo() {
        page("Ôn tập theo video", videoTitle == null ? "Đang tải…" : videoTitle);
        TextView status = text("Đang tải nội dung học…", 15, MUTED, false); root.addView(status);
        String token = BackendApi.token;
        BackendApi.run(this, () -> {
            JSONObject content;
            try { content = (JSONObject) BackendApi.send("/videos/" + videoId + "/learning-content", "GET", null, null, token); }
            catch (BackendApi.ApiException error) { if (error.status != 404) throw error; content = new JSONObject(); }
            JSONArray vocabulary = content.optJSONArray("vocabulary"), grammar = content.optJSONArray("grammar");
            if ((vocabulary == null || vocabulary.length() == 0) && (grammar == null || grammar.length() == 0)) {
                JSONArray old = (JSONArray) BackendApi.send("/videos/" + videoId + "/vocabulary?limit=50", "GET", null, null, token);
                JSONArray converted = new JSONArray();
                for (int i = 0; i < old.length(); i++) {
                    JSONObject word = old.optJSONObject(i); if (word == null) continue;
                    converted.put(new JSONObject().put("title", word.optString("lemma", ""))
                            .put("explanation_vi", word.optString("definition", "")));
                }
                content = new JSONObject().put("vocabulary", converted).put("grammar", new JSONArray());
            }
            return content;
        }, content -> {
            items.clear(); addItems(content.optJSONArray("vocabulary"), "Từ vựng");
            addItems(content.optJSONArray("grammar"), "Ngữ pháp");
            if (index < 0 || index > items.size()) index = 0;
            if ("quiz".equals(mode) && !items.isEmpty() && uniqueMeanings() < 2) {
                showMenu();
                new androidx.appcompat.app.AlertDialog.Builder(this).setMessage("Cần ít nhất hai nghĩa khác nhau để tạo câu hỏi.").setPositiveButton("Đóng", null).show();
            } else if ("cards".equals(mode)) showCard(); else if ("quiz".equals(mode)) showQuestion(); else showMenu();
        }, status::setText);
    }

    private void addItems(JSONArray array, String kind) {
        if (array == null) return;
        for (int i = 0; i < array.length(); i++) {
            JSONObject entry = array.optJSONObject(i); if (entry == null) continue;
            String title = entry.optString("title", "").trim(), meaning = entry.optString("explanation_vi", "").trim();
            if (title.isEmpty() || meaning.isEmpty() || "null".equals(meaning)) continue;
            String example = entry.isNull("example") ? "" : entry.optString("example", "");
            items.add(new Item(title, meaning, example, kind));
        }
    }

    private void showMenu() {
        mode = "menu"; index = score = 0; flipped = answered = false; selectedAnswer = null; resultSaved = resultSaving = false; resultGeneration++;
        page("Ôn tập theo video", videoTitle);
        if (items.isEmpty()) { root.addView(text("Video này chưa có nội dung học để ôn tập.", 16, MUTED, false)); return; }
        TextView count = text(items.size() + " mục từ vựng và ngữ pháp", 15, MUTED, false);
        count.setPadding(0, 0, 0, dp(14));
        root.addView(count);
        root.addView(action("Lật flashcard  ›", true, () -> { mode = "cards"; index = 0; showCard(); }));
        root.addView(action("Trắc nghiệm  ›", false, () -> {
            if (uniqueMeanings() < 2) {
                new androidx.appcompat.app.AlertDialog.Builder(this).setMessage("Cần ít nhất hai nghĩa khác nhau để tạo câu hỏi.").setPositiveButton("Đóng", null).show();
                return;
            }
            mode = "quiz"; index = score = 0; answered = false; showQuestion();
        }));
        TextView note = text("Phiên ôn theo video không thay đổi lịch ôn từ đã lưu.", 13, MUTED, false);
        note.setPadding(0, dp(8), 0, 0); root.addView(note);
    }

    private int uniqueMeanings() {
        LinkedHashSet<String> values = new LinkedHashSet<>();
        for (Item item : items) values.add(item.meaning);
        return values.size();
    }

    private void addPracticeTabs(boolean cardsSelected) {
        LinearLayout tabs = new LinearLayout(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams row = new LinearLayout.LayoutParams(-1, -2);
        row.bottomMargin = dp(14);
        root.addView(tabs, row);
        TextView cardsTab = action("Flashcard", cardsSelected, () -> {
            if (!"cards".equals(mode)) { switchMode("cards"); showCard(); }
        });
        TextView quizTab = action("Trắc nghiệm", !cardsSelected, () -> {
            if ("quiz".equals(mode)) return;
            if (uniqueMeanings() < 2) {
                new androidx.appcompat.app.AlertDialog.Builder(this).setMessage("Cần ít nhất hai nghĩa khác nhau để tạo câu hỏi.").setPositiveButton("Đóng", null).show();
                return;
            }
            switchMode("quiz"); showQuestion();
        });
        cardsTab.setGravity(Gravity.CENTER); quizTab.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams first = new LinearLayout.LayoutParams(0, -2, 1);
        first.setMarginEnd(dp(6));
        tabs.addView(cardsTab, first);
        tabs.addView(quizTab, new LinearLayout.LayoutParams(0, -2, 1));
    }

    private void switchMode(String nextMode) {
        if ("cards".equals(mode)) { cardIndex = index; cardFlipped = flipped; cardSaved = resultSaved; }
        else if ("quiz".equals(mode)) { quizIndex = index; quizScore = score; quizAnswered = answered; quizSelected = selectedAnswer; quizSaved = resultSaved; }
        mode = nextMode; resultSaving = false;
        if ("cards".equals(mode)) { index = cardIndex; flipped = cardFlipped; resultSaved = cardSaved; }
        else { index = quizIndex; score = quizScore; answered = quizAnswered; selectedAnswer = quizSelected; resultSaved = quizSaved; }
    }

    private void flipCard() {
        flipped = !flipped;
        if (flipped) viewedCards.add(index);
        showCard();
    }

    private void showCard() {
        if (items.isEmpty()) { showMenu(); return; }
        if (index >= items.size()) { showFinished(false); return; }
        Item item = items.get(index); page("Ôn tập bài học", videoTitle);
        addPracticeTabs(true);
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundResource(R.drawable.bg_card_white);
        card.setPadding(dp(18), dp(16), dp(18), dp(18));
        card.setClickable(true); card.setFocusable(true);
        card.setOnClickListener(v -> flipCard());
        root.addView(card, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout cardHeader = new LinearLayout(this);
        cardHeader.setGravity(Gravity.CENTER_VERTICAL);
        card.addView(cardHeader, new LinearLayout.LayoutParams(-1, -2));
        TextView count = text((index + 1) + " / " + items.size() + "  ·  " + item.kind, 13, MUTED, false);
        cardHeader.addView(count, new LinearLayout.LayoutParams(0, -2, 1));
        if ("Từ vựng".equals(item.kind)) {
            TextView listen = text("🔊  Nghe", 14, PURPLE, true);
            listen.setPadding(dp(12), dp(8), dp(4), dp(8));
            listen.setContentDescription("Nghe phát âm " + item.title);
            listen.setClickable(true); listen.setFocusable(true);
            listen.setOnClickListener(v -> {
                if (speechReady && speech != null) speech.speak(item.title, TextToSpeech.QUEUE_FLUSH, null, "lesson-word");
                else android.widget.Toast.makeText(this, "Thiết bị chưa sẵn sàng phát âm tiếng Anh.", android.widget.Toast.LENGTH_SHORT).show();
            });
            cardHeader.addView(listen);
        }
        TextView term = text(item.title, 27, PURPLE, true);
        term.setGravity(Gravity.CENTER); term.setMinHeight(dp(160));
        card.addView(term, new LinearLayout.LayoutParams(-1, -2));
        TextView meaning = text(flipped ? item.meaning + (item.example.isEmpty() ? "" : "\n\nVí dụ: " + item.example)
                : "Chạm thẻ hoặc nút bên dưới để xem nghĩa", flipped ? 20 : 14, flipped ? 0xFF166534 : MUTED, flipped);
        meaning.setGravity(Gravity.CENTER); meaning.setPadding(dp(16), dp(20), dp(16), dp(20));
        meaning.setMinHeight(dp(110)); meaning.setBackgroundResource(R.drawable.bg_practice_green);
        card.addView(meaning, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams buttonRow = new LinearLayout.LayoutParams(-1, -2);
        buttonRow.topMargin = dp(16);
        root.addView(buttons, buttonRow);
        TextView previous = action("‹", false, () -> { if (index > 0) { index--; flipped = false; showCard(); } });
        previous.setGravity(Gravity.CENTER);
        previous.setEnabled(index > 0);
        previous.setAlpha(index > 0 ? 1f : 0.45f);
        TextView flip = action(flipped ? "Ẩn nghĩa" : "⟳  Lật thẻ", true, this::flipCard);
        flip.setGravity(Gravity.CENTER);
        TextView next = action(index == items.size() - 1 ? "✓" : "›", false, () -> { index++; flipped = false; showCard(); });
        next.setGravity(Gravity.CENTER);
        next.setEnabled(viewedCards.contains(index));
        next.setAlpha(viewedCards.contains(index) ? 1f : 0.45f);
        LinearLayout.LayoutParams side = new LinearLayout.LayoutParams(dp(55), -2);
        buttons.addView(previous, side);
        LinearLayout.LayoutParams middle = new LinearLayout.LayoutParams(0, -2, 1);
        middle.setMargins(dp(8), 0, dp(8), 0);
        buttons.addView(flip, middle);
        buttons.addView(next, new LinearLayout.LayoutParams(dp(55), -2));
        TextView note = text("💡  Lật thẻ xem nghĩa trước khi chuyển tiếp. Lượt này không thay đổi lịch ôn từ đã lưu.", 13, 0xFF4338CA, false);
        note.setPadding(dp(14), dp(12), dp(14), dp(12));
        note.setBackgroundResource(R.drawable.bg_practice_soft);
        root.addView(note);
    }

    private void showQuestion() {
        if (items.isEmpty()) { showMenu(); return; }
        if (index >= items.size()) { showFinished(true); return; }
        Item item = items.get(index); page("Ôn tập bài học", videoTitle);
        addPracticeTabs(false);
        TextView count = text("Câu " + (index + 1) + " / " + items.size() + " · " + item.kind, 14, MUTED, false);
        count.setPadding(0, dp(4), 0, dp(16)); root.addView(count);
        root.addView(text("Chọn nghĩa phù hợp:", 15, MUTED, false));
        TextView prompt = text(item.title, 22, INK, true); prompt.setPadding(0, dp(12), 0, dp(22)); root.addView(prompt);
        List<String> meanings = new ArrayList<>();
        for (Item other : items) meanings.add(other.meaning);
        List<String> choices = VideoPracticeOptions.build(item.meaning, meanings, index * 37L + videoId.hashCode());
        for (String choice : choices) {
            String label = choice;
            if (answered && choice.equals(item.meaning)) label = "✓  " + label;
            else if (answered && choice.equals(selectedAnswer)) label = "✗  " + label;
            TextView option = action(label, false, () -> {
                if (answered) return; answered = true; selectedAnswer = choice;
                if (choice.equals(item.meaning)) score++; showQuestion();
            });
            option.setPadding(dp(18), dp(17), dp(18), dp(17));
            option.setLineSpacing(dp(4), 1f);
            LinearLayout.LayoutParams optionParams = (LinearLayout.LayoutParams) option.getLayoutParams();
            optionParams.bottomMargin = dp(14);
            option.setLayoutParams(optionParams);
            if (answered && choice.equals(item.meaning)) option.setBackgroundResource(R.drawable.bg_practice_green);
            else if (answered && choice.equals(selectedAnswer)) {
                option.setBackgroundResource(R.drawable.bg_practice_wrong);
                option.setTextColor(0xFFB91C1C);
            }
            root.addView(option);
        }
        if (answered) {
            TextView feedback = text(item.meaning.equals(selectedAnswer) ? "Chính xác!" : "Đáp án đúng: " + item.meaning, 15, item.meaning.equals(selectedAnswer) ? 0xFF15803D : 0xFFB45309, true);
            feedback.setPadding(0, dp(4), 0, dp(12));
            root.addView(feedback);
            root.addView(action(index == items.size() - 1 ? "Xem kết quả" : "Câu tiếp theo  ›", true, () -> {
                index++; answered = false; selectedAnswer = null; showQuestion();
            }));
        }
    }

    private void showFinished(boolean quiz) {
        page("Hoàn thành!", videoTitle);
        root.addView(text(quiz ? "Bạn trả lời đúng " + score + " / " + items.size() + " câu." : "Bạn đã xem " + viewedCards.size() + "/" + items.size() + " thẻ.", 20, INK, true));
        TextView saveStatus = text(resultSaved ? "Đã lưu tiến độ bài học." : "Đang lưu tiến độ…", 14, MUTED, false);
        saveStatus.setPadding(0, dp(12), 0, dp(12)); root.addView(saveStatus);
        if (!resultSaved && !resultSaving) saveLessonResult(quiz, saveStatus);
        if (!quiz && uniqueMeanings() >= 2) root.addView(action("Làm trắc nghiệm  ›", true, () -> { switchMode("quiz"); showQuestion(); }));
        root.addView(action(openedFromVideo ? "Quay lại video" : "Quay lại", false, this::finish));
        root.addView(action("Ôn lại", false, () -> {
            resultGeneration++; resultSaved = resultSaving = false;
            index = score = 0; flipped = answered = false; selectedAnswer = null;
            if (quiz) { quizIndex = quizScore = 0; quizAnswered = quizSaved = false; quizSelected = null; showQuestion(); }
            else { cardIndex = 0; cardFlipped = cardSaved = false; viewedCards.clear(); showCard(); }
        }));
    }

    private void saveLessonResult(boolean quiz, TextView status) {
        resultSaving = true;
        final int generation = resultGeneration;
        final String path = "/users/me/lesson-practice/" + videoId;
        final String sessionToken = BackendApi.token;
        final int correct = score, total = items.size();
        BackendApi.run(this, () -> {
            JSONObject body = new JSONObject().put("activity", quiz ? "quiz" : "flashcard");
            if (quiz) body.put("quiz_correct", correct).put("quiz_total", total);
            return BackendApi.send(path, "PUT", "application/json", body.toString(), sessionToken);
        }, result -> {
            if (generation != resultGeneration) return;
            if (quiz) quizSaved = true; else cardSaved = true;
            if ((quiz && "quiz".equals(mode)) || (!quiz && "cards".equals(mode))) {
                resultSaving = false; resultSaved = true;
                status.setText("Đã lưu tiến độ bài học."); status.setOnClickListener(null);
            }
        }, error -> {
            if (generation != resultGeneration) return;
            if ((quiz && !"quiz".equals(mode)) || (!quiz && !"cards".equals(mode))) return;
            resultSaving = false;
            if (BackendApi.token == null) {
                status.setText("Phiên đăng nhập đã hết hạn. Chạm để đăng nhập lại; sau đó quay lại đây và chạm để lưu.");
                status.setOnClickListener(v -> {
                    if (BackendApi.token == null) startActivity(new Intent(this, LoginActivity.class));
                    else { status.setText("Đang lưu tiến độ…"); saveLessonResult(quiz, status); }
                });
            } else {
                status.setText("Chưa lưu được tiến độ: " + error + " Chạm để thử lại.");
                status.setOnClickListener(v -> { status.setText("Đang lưu tiến độ…"); saveLessonResult(quiz, status); });
            }
        });
    }

    @Override protected void onDestroy() {
        if (speech != null) { speech.stop(); speech.shutdown(); speech = null; }
        super.onDestroy();
    }
}
