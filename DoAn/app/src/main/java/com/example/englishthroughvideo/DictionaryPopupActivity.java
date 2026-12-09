package com.example.englishthroughvideo;

import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import org.json.JSONArray;
import org.json.JSONObject;

public class DictionaryPopupActivity extends AppCompatActivity {

    private TextView tvWord, tvPhonetic, tvMeaning, tvSentence, tvRelated;
    private boolean saveInFlight;
    private String vocabularyId;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.layout_4_2_tra_t);

        tvWord = findViewById(R.id.tv_popup_word);
        tvPhonetic = findViewById(R.id.tv_popup_phonetic);
        tvMeaning = findViewById(R.id.tv_popup_meaning);
        tvSentence = findViewById(R.id.tv_popup_sentence);
        tvRelated = findViewById(R.id.tv_popup_related);
        View backToVideo = findViewById(R.id.btn_popup_back);
        if (backToVideo != null) backToVideo.setOnClickListener(v -> finish());

        String word = getIntent().getStringExtra("CLICKED_WORD");
        String sentence = getIntent().getStringExtra("CLICKED_SENTENCE");

        if (word == null || word.trim().isEmpty()) {
            Toast.makeText(this, "Không có từ để tra cứu.", Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        if (tvWord != null) tvWord.setText(word);
        if (tvSentence != null) tvSentence.setText(sentence == null || sentence.trim().isEmpty()
                ? "Chưa có câu ngữ cảnh." : sentence);

        // Use the project backend vocabulary database, not an unrelated public dictionary or local fallback.
        fetchVocabularyFromBackend(word);

        // Click Save to Flashcard & Dictionary button
        View btnSaveVocab = findViewById(R.id.btn_save_vocab);
        if (btnSaveVocab != null) {
            btnSaveVocab.setOnClickListener(v -> {
                if (BackendApi.token == null) {
                    Toast.makeText(this, "Hãy đăng nhập để lưu từ.", Toast.LENGTH_LONG).show();
                    return;
                }
                if (saveInFlight) return;
                saveInFlight = true;
                BackendApi.run(this, () -> {
                    if (vocabularyId == null || vocabularyId.isEmpty()) {
                        throw new BackendApi.ApiException(409, "Hãy chờ tra từ xong trước khi lưu.");
                    }
                    JSONObject payload = new JSONObject().put("context_sentence", getIntent().getStringExtra("CLICKED_SENTENCE"));
                    String videoId = getIntent().getStringExtra("VIDEO_ID");
                    if (videoId != null && !videoId.isEmpty()) payload.put("video_id", videoId);
                    long segmentId = getIntent().getLongExtra("TRANSCRIPT_SEGMENT_ID", -1);
                    if (segmentId > 0) payload.put("transcript_segment_id", segmentId);
                    return BackendApi.send("/vocabulary/" + vocabularyId + "/save", "POST", "application/json",
                            payload.toString(), BackendApi.token);
                }, result -> {
                    Toast.makeText(this, "Đã lưu từ vào danh sách ôn tập.", Toast.LENGTH_SHORT).show();
                    finish();
                }, error -> {
                    saveInFlight = false;
                    Toast.makeText(this, error, Toast.LENGTH_LONG).show();
                });
            });
        }
    }

    private void fetchVocabularyFromBackend(String word) {
        vocabularyId = null;
        if (tvPhonetic != null) tvPhonetic.setText("Đang tra từ điển…");
        if (tvMeaning != null) tvMeaning.setText("Đang tải định nghĩa…");
        if (tvMeaning != null) tvMeaning.setOnClickListener(null);
        if (tvRelated != null) tvRelated.setText("Đang tải…");
        View save = findViewById(R.id.btn_save_vocab);
        if (save != null) save.setEnabled(false);
        BackendApi.run(this, () -> (JSONObject) BackendApi.send("/dictionary/"
                + java.net.URLEncoder.encode(word.trim(), "UTF-8"), "GET", null, null, null), item -> {
            vocabularyId = item.isNull("vocabulary_id") ? "" : item.optString("vocabulary_id", "");
            if (tvWord != null) tvWord.setText(item.optString("word", word));
            String phonetic = item.isNull("phonetic") ? "" : item.optString("phonetic", "");
            String partOfSpeech = item.isNull("part_of_speech") ? "" : item.optString("part_of_speech", "");
            String pronunciation = phonetic + (!phonetic.isEmpty() && !partOfSpeech.isEmpty() ? "  ·  " : "") + partOfSpeech;
            if (tvPhonetic != null) tvPhonetic.setText(pronunciation.isEmpty() ? "Chưa có phiên âm hoặc từ loại" : pronunciation);
            String definition = item.isNull("english_definition") ? "Chưa có định nghĩa." : item.optString("english_definition");
            String example = item.isNull("example") ? "" : item.optString("example");
            if (tvMeaning != null) tvMeaning.setText(definition + (example.isEmpty() ? "" : "\nVí dụ: " + example));
            if (tvRelated != null) {
                String synonyms = joinWords(item.optJSONArray("synonyms"));
                String antonyms = joinWords(item.optJSONArray("antonyms"));
                tvRelated.setText((synonyms.isEmpty() ? "Không có đồng nghĩa" : synonyms)
                        + "  /  " + (antonyms.isEmpty() ? "Không có trái nghĩa" : antonyms));
            }
            if (save != null) save.setEnabled(!vocabularyId.isEmpty());
        }, error -> {
            if (tvPhonetic != null) tvPhonetic.setText("Chưa tải được thông tin từ điển.");
            if (tvMeaning != null) {
                tvMeaning.setText(error + "\nChạm để thử lại.");
                tvMeaning.setOnClickListener(v -> fetchVocabularyFromBackend(word));
            }
            if (tvRelated != null) tvRelated.setText("");
        });
    }

    private String joinWords(JSONArray words) {
        if (words == null || words.length() == 0) return "";
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < words.length(); i++) {
            String word = words.optString(i);
            if (word.isEmpty()) continue;
            if (result.length() > 0) result.append(", ");
            result.append(word);
        }
        return result.toString();
    }

}
