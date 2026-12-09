package com.example.englishthroughvideo;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Build;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.method.LinkMovementMethod;
import android.text.style.ClickableSpan;
import android.text.TextPaint;
import android.util.Log;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.LinearLayout;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.DefaultRenderersFactory;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo;
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector;
import androidx.media3.ui.PlayerView;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import androidx.appcompat.app.AppCompatActivity;

public class PlayerTranscriptActivity extends AppCompatActivity {

    private static final String PLAYER_TAG = "EnglishVideoPlayer";
    private static final ExecutorService PROGRESS_WRITES = Executors.newSingleThreadExecutor();
    private String videoTitle;
    private String videoId;
    private String token;
    private boolean prepared;
    private boolean completed;
    private boolean completionSaved;
    private boolean foreground;
    private boolean pendingStart;
    private boolean resumePlayback = true;
    private int resumePosition;
    private ExoPlayer player;
    private PlayerView playerView;
    private TextView watchStatus;
    private TextView lessonTitle, cardsStatus, quizStatus;
    private android.widget.ProgressBar lessonBar;
    private boolean lessonPracticeAvailable, cardsCompleted, quizCompleted;
    private JSONArray transcriptSegments = new JSONArray();
    private int activeContentTab = R.id.tab_transcript;
    private int restoredScroll;
    private long watchStartElapsed;
    private final android.os.Handler watchHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable completionCheck = new Runnable() {
        @Override public void run() {
            checkHalfwayCompletion();
            if (player != null && player.isPlaying() && !completed) {
                watchHandler.postDelayed(this, 1000);
            }
        }
    };

    private void checkHalfwayCompletion() {
        if (completed || player == null || !prepared) return;
        long duration = player.getDuration();
        long position = player.getCurrentPosition();
        if (duration > 0 && position >= (duration + 1) / 2) {
            completed = true;
            completionSaved = true;
            if (watchStatus != null) {
                watchStatus.setText("✓   Xem video · Đã xem 50%");
                watchStatus.setTextColor(Color.parseColor("#15803D"));
                watchStatus.setBackgroundResource(R.drawable.bg_practice_green);
            }
            updateLessonStatus();
            saveProgress((int) Math.min(Integer.MAX_VALUE, position));
        }
    }

    private final Runnable watchHeartbeat = new Runnable() {
        @Override public void run() {
            if (watchStartElapsed != 0) {
                flushWatchTime();
                watchStartElapsed = android.os.SystemClock.elapsedRealtime();
                watchHandler.postDelayed(this, 60000);
            }
        }
    };

    @Override
    @androidx.annotation.OptIn(markerClass = androidx.media3.common.util.UnstableApi.class)
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        androidx.core.view.WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView()).setAppearanceLightStatusBars(true);
        setContentView(R.layout.layout_4_1_player_transcript);
        View screenRoot = ((android.view.ViewGroup) findViewById(android.R.id.content)).getChildAt(0);
        final int initialLeft = screenRoot.getPaddingLeft(), initialTop = screenRoot.getPaddingTop();
        final int initialRight = screenRoot.getPaddingRight(), initialBottom = screenRoot.getPaddingBottom();
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(screenRoot, (view, insets) -> {
            androidx.core.graphics.Insets bars = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars());
            view.setPadding(initialLeft + bars.left, initialTop + bars.top,
                    initialRight + bars.right, initialBottom + bars.bottom);
            return insets;
        });
        androidx.core.view.ViewCompat.requestApplyInsets(screenRoot);

        videoId = getIntent().getStringExtra("VIDEO_ID");
        token = BackendApi.token;
        videoTitle = getIntent().getStringExtra("VIDEO_TITLE");
        if (videoTitle == null) videoTitle = "Video";
        resumePosition = savedInstanceState == null ? getIntent().getIntExtra("POSITION_MS", 0) : savedInstanceState.getInt("player_position");
        completed = savedInstanceState == null ? getIntent().getBooleanExtra("VIDEO_COMPLETED", false) : savedInstanceState.getBoolean("player_completed");
        restoredScroll = savedInstanceState == null ? 0 : savedInstanceState.getInt("transcript_scroll");
        if (savedInstanceState != null) resumePlayback = savedInstanceState.getBoolean("player_was_playing", true);
        ((TextView) findViewById(R.id.tv_player_video_title)).setText(videoTitle);

        playerView = findViewById(R.id.video_view);
        // AVDs and a few low-end devices can expose an H.264 decoder that fails after
        // preparation. Decoder fallback retries an alternative (including software)
        // decoder instead of stopping playback.
        DefaultRenderersFactory renderersFactory = new DefaultRenderersFactory(this)
                .setEnableDecoderFallback(true);
        if (Build.FINGERPRINT.contains("generic") || Build.FINGERPRINT.contains("sdk_gphone")
                || Build.HARDWARE.contains("goldfish") || Build.HARDWARE.contains("ranchu")) {
            renderersFactory.setMediaCodecSelector((mimeType, requiresSecureDecoder,
                                                     requiresTunnelingDecoder) -> {
                List<MediaCodecInfo> decoders = new ArrayList<>(
                        MediaCodecSelector.DEFAULT.getDecoderInfos(mimeType,
                                requiresSecureDecoder, requiresTunnelingDecoder));
                if ("video/avc".equals(mimeType)) {
                    decoders.sort((first, second) -> Boolean.compare(
                            isAndroidSoftwareDecoder(second.name),
                            isAndroidSoftwareDecoder(first.name)));
                }
                return decoders;
            });
        }
        player = new ExoPlayer.Builder(this, renderersFactory).build();
        playerView.setPlayer(player);
        player.addListener(new Player.Listener() {
            @Override
            public void onPlaybackStateChanged(int state) {
                Log.i(PLAYER_TAG, "playback state=" + state + ", position=" + player.getCurrentPosition());
                if (state == Player.STATE_READY) {
                    prepared = true;
                    if (resumePosition > 0 && resumePosition < player.getDuration()) {
                        player.seekTo(resumePosition);
                        resumePosition = 0;
                    }
                    if (resumePlayback && (foreground || pendingStart)) {
                        pendingStart = false;
                        player.play();
                    }
                } else if (state == Player.STATE_ENDED && !completionSaved) {
                    completed = true;
                    completionSaved = true;
                    if (watchStatus != null) {
                        watchStatus.setText("✓   Xem video · Đã xem 50%");
                        watchStatus.setTextColor(Color.parseColor("#15803D"));
                        watchStatus.setBackgroundResource(R.drawable.bg_practice_green);
                    }
                    updateLessonStatus();
                    saveProgress((int) Math.min(Integer.MAX_VALUE,
                            Math.max(0L, player.getDuration())));
                }
            }

            @Override
            public void onPlayerError(PlaybackException error) {
                prepared = false;
                Log.e(PLAYER_TAG, "Playback failed: " + error.getErrorCodeName(), error);
                Toast.makeText(PlayerTranscriptActivity.this,
                        "Không thể phát video: " + error.getErrorCodeName(),
                        Toast.LENGTH_LONG).show();
            }

            @Override
            public void onIsPlayingChanged(boolean isPlaying) {
                Log.i(PLAYER_TAG, "isPlaying=" + isPlaying + ", position=" + player.getCurrentPosition());
                if (isPlaying && foreground) {
                    if (watchStartElapsed == 0) watchStartElapsed = android.os.SystemClock.elapsedRealtime();
                    watchHandler.removeCallbacks(watchHeartbeat);
                    watchHandler.postDelayed(watchHeartbeat, 60000);
                    watchHandler.removeCallbacks(completionCheck);
                    watchHandler.post(completionCheck);
                } else {
                    watchHandler.removeCallbacks(watchHeartbeat);
                    watchHandler.removeCallbacks(completionCheck);
                    checkHalfwayCompletion();
                    flushWatchTime();
                }
            }
        });
        if (videoId != null && token != null) {
            String path = "/videos/" + videoId;
            boolean loadSavedProgress = savedInstanceState == null && !getIntent().hasExtra("POSITION_MS");
            BackendApi.run(this, () -> {
                JSONObject savedProgress = null;
                if (loadSavedProgress) {
                    try {
                        savedProgress = (JSONObject) BackendApi.send("/users/me/progress/" + videoId,
                                "GET", null, null, token);
                    } catch (BackendApi.ApiException error) {
                        if (error.status != 404) throw error;
                    }
                }
                JSONObject playback = (JSONObject) BackendApi.send(path + "/playback", "GET", null, null, token);
                return new JSONObject().put("playback", playback).put("progress", savedProgress);
            }, result -> {
                JSONObject progress = result.optJSONObject("progress");
                if (progress != null) {
                    completed = progress.optBoolean("is_completed", false);
                    resumePosition = completed ? 0 : Math.max(0, progress.optInt("position_ms", 0));
                    if (completed && watchStatus != null) {
                        watchStatus.setText("✓   Xem video · Đã xem 50%");
                        watchStatus.setTextColor(Color.parseColor("#15803D"));
                        watchStatus.setBackgroundResource(R.drawable.bg_practice_green);
                    }
                    updateLessonStatus();
                }
                JSONObject playback = result.optJSONObject("playback");
                if (playback == null) {
                    Toast.makeText(this, "Không tải được địa chỉ video.", Toast.LENGTH_LONG).show();
                    return;
                }
                String playbackUrl = playback.optString("playback_url");
                if (!playbackUrl.startsWith("https://")) {
                    Toast.makeText(this, "Địa chỉ video không hợp lệ.", Toast.LENGTH_LONG).show();
                    return;
                }
                player.setMediaItem(MediaItem.fromUri(playbackUrl));
                player.setPlayWhenReady(resumePlayback);
                player.prepare();
                if (foreground && resumePlayback) player.play();
                else pendingStart = resumePlayback;
            });
            loadTranscript(path);
        } else {
            ((TextView) findViewById(R.id.transcript_status)).setText("Thiếu dữ liệu video hoặc phiên đăng nhập.");
        }

        // Back button click
        View btnBack = findViewById(R.id.btn_back);
        if (btnBack != null) {
            btnBack.setOnClickListener(v -> finish());
        }

        TextView tabTranscript = findViewById(R.id.tab_transcript);
        TextView tabSummary = findViewById(R.id.tab_summary);
        TextView tabVocab = findViewById(R.id.tab_vocab);
        View tabBar = (View) tabTranscript.getParent();
        LinearLayout content = (LinearLayout) tabBar.getParent();
        configureLessonHeader(content, tabBar);
        int insertAt = content.indexOfChild(tabBar);
        LinearLayout lesson = new LinearLayout(this);
        lesson.setOrientation(LinearLayout.VERTICAL);
        lesson.setBackgroundResource(R.drawable.bg_card_white);
        int inset = Math.round(14 * getResources().getDisplayMetrics().density);
        lesson.setPadding(inset, inset, inset, inset);
        lessonTitle = new TextView(this);
        lessonTitle.setText("Bài học của bạn");
        lessonTitle.setTextSize(16);
        lessonTitle.setTextColor(Color.parseColor("#0F172A"));
        lessonTitle.setTypeface(null, android.graphics.Typeface.BOLD);
        lesson.addView(lessonTitle);
        lessonBar = new android.widget.ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        lessonBar.setMax(3);
        lessonBar.setProgressTintList(android.content.res.ColorStateList.valueOf(Color.parseColor("#4F46E5")));
        lessonBar.setVisibility(View.GONE);
        LinearLayout.LayoutParams barParams = new LinearLayout.LayoutParams(-1, Math.round(6 * getResources().getDisplayMetrics().density));
        barParams.topMargin = Math.round(8 * getResources().getDisplayMetrics().density);
        lesson.addView(lessonBar, barParams);
        watchStatus = new TextView(this);
        watchStatus.setText(completed ? "✓   Xem video · Đã xem 50%" : "○   Xem video");
        watchStatus.setTextSize(14);
        watchStatus.setTextColor(completed ? Color.parseColor("#15803D") : Color.parseColor("#475569"));
        if (completed) watchStatus.setBackgroundResource(R.drawable.bg_practice_green);
        watchStatus.setPadding(inset / 2, inset / 2, inset / 2, inset / 2);
        LinearLayout.LayoutParams watchParams = new LinearLayout.LayoutParams(-1, -2);
        watchParams.topMargin = inset / 2;
        lesson.addView(watchStatus, watchParams);
        LinearLayout lessonActions = new LinearLayout(this);
        boolean landscape = getResources().getConfiguration().orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
        lessonActions.setOrientation(landscape ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        lessonActions.setPadding(0, inset / 3, 0, 0);
        TextView cardsAction = lessonAction("○   Ôn flashcard  ›");
        TextView quizAction = lessonAction("○   Làm trắc nghiệm  ›");
        cardsStatus = cardsAction; quizStatus = quizAction;
        cardsAction.setOnClickListener(v -> openVideoPractice("cards"));
        quizAction.setOnClickListener(v -> openVideoPractice("quiz"));
        lessonActions.addView(cardsAction, landscape ? new LinearLayout.LayoutParams(0, -2, 1) : new LinearLayout.LayoutParams(-1, -2));
        lessonActions.addView(quizAction, landscape ? new LinearLayout.LayoutParams(0, -2, 1) : new LinearLayout.LayoutParams(-1, -2));
        lesson.addView(lessonActions);
        LinearLayout.LayoutParams lessonParams = new LinearLayout.LayoutParams(-1, -2);
        lessonParams.bottomMargin = Math.round(10 * getResources().getDisplayMetrics().density);
        content.addView(lesson, insertAt, lessonParams);
        TextView practice = new TextView(this);
        practice.setText("Ôn tập bài học  ›");
        practice.setTextColor(Color.WHITE);
        practice.setTextSize(15);
        practice.setTypeface(null, android.graphics.Typeface.BOLD);
        practice.setGravity(android.view.Gravity.CENTER);
        practice.setBackgroundResource(R.drawable.bg_chip_selected);
        practice.setClickable(true);
        practice.setFocusable(true);
        int densityHeight = Math.round(48 * getResources().getDisplayMetrics().density);
        LinearLayout.LayoutParams practiceParams = new LinearLayout.LayoutParams(-1, densityHeight);
        practiceParams.bottomMargin = Math.round(12 * getResources().getDisplayMetrics().density);
        content.addView(practice, content.indexOfChild(tabBar), practiceParams);
        practice.setOnClickListener(v -> openVideoPractice("menu"));
        practice.setEnabled(videoId != null && !videoId.isEmpty());
        if (tabTranscript != null) tabTranscript.setOnClickListener(v -> renderTranscript());
        if (tabSummary != null) tabSummary.setOnClickListener(v -> renderSummary());
        if (tabVocab != null) tabVocab.setOnClickListener(v -> renderVocabulary());
    }

    private TextView lessonAction(String label) {
        TextView action = new TextView(this);
        action.setText(label);
        action.setTextColor(Color.parseColor("#4338CA"));
        action.setTextSize(13);
        action.setTypeface(null, android.graphics.Typeface.BOLD);
        action.setGravity(android.view.Gravity.CENTER_VERTICAL);
        int inset = Math.round(7 * getResources().getDisplayMetrics().density);
        action.setPadding(inset, inset, inset, inset);
        action.setMinHeight(Math.round(44 * getResources().getDisplayMetrics().density));
        action.setClickable(true); action.setFocusable(true);
        action.setEnabled(videoId != null && !videoId.isEmpty());
        return action;
    }

    private void openVideoPractice(String mode) {
        Intent intent = new Intent(this, VideoPracticeActivity.class);
        intent.putExtra("VIDEO_ID", videoId);
        intent.putExtra("VIDEO_TITLE", videoTitle);
        intent.putExtra("PRACTICE_MODE", mode);
        startActivity(intent);
    }

    private void loadLessonPractice() {
        if (videoId == null || token == null) return;
        BackendApi.run(this, () -> (JSONArray) BackendApi.send("/users/me/lesson-practice", "GET", null, null, token), rows -> {
            cardsCompleted = quizCompleted = false;
            for (int i = 0; i < rows.length(); i++) {
                JSONObject row = rows.optJSONObject(i);
                if (row != null && videoId.equals(row.optString("video_id"))) {
                    cardsCompleted = row.optBoolean("flashcard_completed");
                    quizCompleted = row.optBoolean("quiz_completed");
                    break;
                }
            }
            lessonPracticeAvailable = true;
            updateLessonStatus();
        }, error -> { lessonPracticeAvailable = false; updateLessonStatus(); });
    }

    private void updateLessonStatus() {
        if (lessonTitle == null || cardsStatus == null || quizStatus == null) return;
        int steps = (completed ? 1 : 0) + (cardsCompleted ? 1 : 0) + (quizCompleted ? 1 : 0);
        lessonTitle.setText(lessonPracticeAvailable ? "Tiến độ bài học · " + steps + "/3 bước" : "Bài học của bạn");
        if (lessonBar != null) {
            lessonBar.setVisibility(lessonPracticeAvailable ? View.VISIBLE : View.GONE);
            lessonBar.setProgress(steps);
        }
        cardsStatus.setText((cardsCompleted ? "✓" : "○") + "   Ôn flashcard  ›");
        quizStatus.setText((quizCompleted ? "✓" : "○") + "   Làm trắc nghiệm  ›");
        styleLessonAction(cardsStatus, cardsCompleted);
        styleLessonAction(quizStatus, quizCompleted);
    }

    private void styleLessonAction(TextView action, boolean isCompleted) {
        action.setTextColor(Color.parseColor(isCompleted ? "#15803D" : "#4338CA"));
        action.setBackgroundResource(isCompleted ? R.drawable.bg_practice_green : 0);
        int inset = Math.round(7 * getResources().getDisplayMetrics().density);
        action.setPadding(inset, inset, inset, inset);
    }

    private void configureLessonHeader(LinearLayout content, View tabBar) {
        if (getResources().getConfiguration().orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE) return;
        View back = findViewById(R.id.btn_back);
        TextView title = findViewById(R.id.tv_player_video_title);
        if (!(playerView.getParent() instanceof android.widget.RelativeLayout)) return;
        android.widget.RelativeLayout playerContainer = (android.widget.RelativeLayout) playerView.getParent();
        if (!(playerContainer.getParent() instanceof LinearLayout)) return;
        LinearLayout screen = (LinearLayout) playerContainer.getParent();
        playerContainer.removeView(back);
        playerContainer.removeView(title);
        LinearLayout toolbar = new LinearLayout(this);
        toolbar.setOrientation(LinearLayout.HORIZONTAL);
        toolbar.setGravity(android.view.Gravity.CENTER_VERTICAL);
        toolbar.setBackgroundColor(Color.WHITE);
        int height = Math.round(48 * getResources().getDisplayMetrics().density);
        back.setPadding(0, 0, 0, 0);
        ((TextView) back).setTextColor(Color.parseColor("#0F172A"));
        ((TextView) back).setTextSize(30);
        ((TextView) back).setGravity(android.view.Gravity.CENTER);
        toolbar.addView(back, new LinearLayout.LayoutParams(height, height));
        TextView toolbarTitle = new TextView(this);
        toolbarTitle.setText("Bài học của bạn");
        toolbarTitle.setTextColor(Color.parseColor("#0F172A"));
        toolbarTitle.setTextSize(18);
        toolbarTitle.setTypeface(null, android.graphics.Typeface.BOLD);
        toolbar.addView(toolbarTitle, new LinearLayout.LayoutParams(-1, -2));
        screen.addView(toolbar, screen.indexOfChild(playerContainer), new LinearLayout.LayoutParams(-1, height));
        title.setBackgroundColor(Color.TRANSPARENT);
        title.setTextColor(Color.parseColor("#0F172A"));
        title.setTextSize(18);
        title.setPadding(0, 0, 0, Math.round(12 * getResources().getDisplayMetrics().density));
        content.addView(title, content.indexOfChild(tabBar), new LinearLayout.LayoutParams(-1, -2));
    }

    private void loadTranscript(String path) {
        TextView status = findViewById(R.id.transcript_status);
        status.setText("Đang tải transcript…");
        BackendApi.run(this, () -> {
            try {
                JSONObject response = (JSONObject) BackendApi.send(
                        path + "/subtitles", "GET", null, null, token);
                return response.getJSONArray("segments");
            } catch (BackendApi.ApiException error) {
                if (error.status == 404) return new JSONArray();
                throw error;
            }
        }, segments -> {
            transcriptSegments = segments;
            if (activeContentTab == R.id.tab_transcript) renderTranscript();
        }, error -> { if (activeContentTab == R.id.tab_transcript) status.setText(error); });
    }

    private void renderTranscript() {
        selectContentTab(R.id.tab_transcript);
        TextView status = findViewById(R.id.transcript_status);
        LinearLayout list = findViewById(R.id.transcript_list);
        list.removeAllViews();
        status.setText(transcriptSegments.length() == 0 ? "Chưa có transcript." : "Chạm một từ để tra nghĩa.");
        int padding = Math.round(12 * getResources().getDisplayMetrics().density);
        for (int i = 0; i < transcriptSegments.length(); i++) {
            JSONObject segment = transcriptSegments.optJSONObject(i);
            if (segment == null) continue;
            String content = segment.optString("content");
            TextView row = panelRow(content, padding);
            bindTranscriptWords(row, 0, content, segment.optLong("id"));
            list.addView(row);
        }
        if (restoredScroll > 0) {
            android.widget.ScrollView scroll = findViewById(R.id.transcript_scroll);
            int position = restoredScroll;
            restoredScroll = 0;
            scroll.post(() -> scroll.scrollTo(0, position));
        }
    }

    private void renderSummary() {
        selectContentTab(R.id.tab_summary);
        TextView status = findViewById(R.id.transcript_status);
        LinearLayout list = findViewById(R.id.transcript_list);
        list.removeAllViews();
        status.setText("Đang tải tóm tắt…");
        BackendApi.run(this, () -> (JSONObject) BackendApi.send("/videos/" + videoId + "/summary",
                "GET", null, null, token), summary -> {
            if (activeContentTab != R.id.tab_summary) return;
            JSONArray points = summary.optJSONArray("key_points");
            String summaryText = summary.isNull("summary_text") ? "" : summary.optString("summary_text", "").trim();
            if (summaryText.isEmpty() && (points == null || points.length() == 0)) {
                status.setText("Video này chưa có tóm tắt.");
                return;
            }
            status.setText(summaryText.isEmpty() ? "Các ý chính của video" : summaryText);
            int padding = Math.round(12 * getResources().getDisplayMetrics().density);
            for (int i = 0; points != null && i < points.length(); i++) {
                String point = points.optString(i);
                if (point.isEmpty()) continue;
                TextView row = panelRow(point, padding);
                row.setTextSize(15);
                row.setTextColor(Color.parseColor("#334155"));
                row.setLineSpacing(0, 1.25f);
                list.addView(row);
            }
        }, error -> {
            if (activeContentTab == R.id.tab_summary)
                status.setText(error.contains("404") ? "Video này chưa có tóm tắt." : error);
        });
    }

    private void renderVocabulary() {
        selectContentTab(R.id.tab_vocab);
        TextView status = findViewById(R.id.transcript_status);
        LinearLayout list = findViewById(R.id.transcript_list);
        list.removeAllViews();
        status.setText("Đang tải từ vựng và ngữ pháp…");
        BackendApi.run(this, () -> {
            try {
                return (JSONObject) BackendApi.send("/videos/" + videoId + "/learning-content",
                        "GET", null, null, token);
            } catch (BackendApi.ApiException error) {
                if (error.status == 404) return new JSONObject();
                throw error;
            }
        }, content -> {
            if (activeContentTab != R.id.tab_vocab) return;
            JSONArray vocabulary = content.optJSONArray("vocabulary");
            JSONArray grammar = content.optJSONArray("grammar");
            if ((vocabulary == null || vocabulary.length() == 0)
                    && (grammar == null || grammar.length() == 0)) {
                renderLegacyVocabulary(status, list);
                return;
            }
            list.removeAllViews();
            status.setText("Nội dung học theo video");
            int padding = Math.round(12 * getResources().getDisplayMetrics().density);
            renderLearningItems(list, vocabulary, false, padding);
            renderLearningItems(list, grammar, true, padding);
        }, error -> { if (activeContentTab == R.id.tab_vocab) status.setText(error); });
    }

    private void renderLearningItems(LinearLayout list, JSONArray items, boolean grammar, int padding) {
        if (items == null || items.length() == 0) return;
        for (int i = 0; i < items.length(); i++) {
            JSONObject item = items.optJSONObject(i);
            if (item == null) continue;
            String title = item.optString("title", "");
            String example = item.optString("example", "");
            if ("null".equals(example)) example = "";
            String label = grammar ? "Ngữ pháp" : "Từ vựng";
            String text = label + "\n" + title + "\n" + item.optString("explanation_vi", "");
            if (!example.isEmpty()) text += "\nVí dụ: " + example;
            if ("original_analysis".equals(item.optString("source_kind"))) text += "\nPhân tích bổ sung";
            TextView row = panelRow(text, padding);
            SpannableString styled = new SpannableString(text);
            styled.setSpan(new android.text.style.RelativeSizeSpan(0.8f), 0, label.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            styled.setSpan(new android.text.style.ForegroundColorSpan(Color.parseColor("#64748B")), 0, label.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            row.setText(styled);
            if (!grammar && title.matches("[A-Za-z]+(?:['-][A-Za-z]+)*")) {
                row.setOnClickListener(v -> {
                    Intent popup = new Intent(this, DictionaryPopupActivity.class);
                    popup.putExtra("CLICKED_WORD", title);
                    popup.putExtra("CLICKED_SENTENCE", "Từ trong video: " + videoTitle);
                    popup.putExtra("VIDEO_ID", videoId);
                    startActivity(popup);
                });
            }
            list.addView(row);
        }
    }

    private void renderLegacyVocabulary(TextView status, LinearLayout list) {
        BackendApi.run(this, () -> (JSONArray) BackendApi.send("/videos/" + videoId + "/vocabulary?limit=30",
                "GET", null, null, token), words -> {
            if (activeContentTab != R.id.tab_vocab) return;
            list.removeAllViews();
            status.setText(words.length() == 0 ? "Chưa có từ vựng cho video này." : "Chạm một từ để tra và lưu.");
            int padding = Math.round(12 * getResources().getDisplayMetrics().density);
            for (int i = 0; i < words.length(); i++) {
                JSONObject item = words.optJSONObject(i);
                if (item == null) continue;
                String word = item.optString("lemma");
                TextView row = panelRow(word + "  " + item.optString("phonetic") + "\n"
                        + item.optString("part_of_speech") + " — " + item.optString("definition"), padding);
                row.setOnClickListener(v -> {
                    Intent popup = new Intent(this, DictionaryPopupActivity.class);
                    popup.putExtra("CLICKED_WORD", word);
                    popup.putExtra("CLICKED_SENTENCE", "Từ trong video: " + videoTitle);
                    popup.putExtra("VIDEO_ID", videoId);
                    startActivity(popup);
                });
                list.addView(row);
            }
        }, error -> { if (activeContentTab == R.id.tab_vocab) status.setText(error); });
    }

    private TextView panelRow(String text, int padding) {
        TextView row = new TextView(this);
        row.setText(text);
        row.setPadding(padding, padding, padding, padding);
        row.setBackgroundResource(R.drawable.bg_card_white);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.bottomMargin = padding;
        row.setLayoutParams(params);
        return row;
    }

    /** Keeps the selected content tab visibly tied to the panel being shown. */
    private void selectContentTab(int selectedId) {
        activeContentTab = selectedId;
        TextView status = findViewById(R.id.transcript_status);
        boolean summary = selectedId == R.id.tab_summary;
        status.setTextSize(summary ? 16 : 14);
        status.setTextColor(Color.parseColor(summary ? "#1E293B" : "#475569"));
        status.setLineSpacing(0, summary ? 1.35f : 1f);
        int vertical = summary ? Math.round(12 * getResources().getDisplayMetrics().density) : 0;
        status.setPadding(0, vertical, 0, vertical);
        int[] tabIds = {R.id.tab_transcript, R.id.tab_summary, R.id.tab_vocab};
        for (int tabId : tabIds) {
            TextView tab = findViewById(tabId);
            if (tab == null) continue;
            boolean selected = tabId == selectedId;
            tab.setBackgroundResource(selected ? R.drawable.bg_chip_selected : R.drawable.bg_chip_unselected);
            tab.setTextColor(Color.parseColor(selected ? "#FFFFFFFF" : "#FF64748B"));
        }
    }

    private void bindTranscriptWords(TextView row, int offset, String sentence, long segmentId) {
        SpannableString text = new SpannableString(row.getText());
        Matcher matcher = Pattern.compile("[A-Za-z]+(?:['-][A-Za-z]+)*").matcher(sentence);
        while (matcher.find()) {
            final String selectedWord = matcher.group();
            text.setSpan(new ClickableSpan() {
                @Override public void onClick(View widget) {
                    Intent popup = new Intent(PlayerTranscriptActivity.this, DictionaryPopupActivity.class);
                    popup.putExtra("CLICKED_WORD", selectedWord);
                    popup.putExtra("CLICKED_SENTENCE", sentence);
                    popup.putExtra("VIDEO_ID", videoId);
                    popup.putExtra("TRANSCRIPT_SEGMENT_ID", segmentId);
                    startActivity(popup);
                }
                @Override public void updateDrawState(TextPaint paint) {
                    paint.setColor(getResources().getColor(android.R.color.holo_blue_dark));
                    paint.setUnderlineText(false);
                }
            }, offset + matcher.start(), offset + matcher.end(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        row.setText(text);
        row.setMovementMethod(LinkMovementMethod.getInstance());
        row.setHighlightColor(0x22000000);
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        outState.putInt("player_position", prepared ? (int) player.getCurrentPosition() : resumePosition);
        outState.putBoolean("player_completed", completed);
        outState.putBoolean("player_was_playing", resumePlayback);
        android.widget.ScrollView scroll = findViewById(R.id.transcript_scroll);
        if (scroll != null) outState.putInt("transcript_scroll", scroll.getScrollY());
        super.onSaveInstanceState(outState);
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadLessonPractice();
        foreground = true;
        if (pendingStart) {
            pendingStart = false;
            player.play();
        }
    }

    @Override
    protected void onPause() {
        foreground = false;
        watchHandler.removeCallbacks(watchHeartbeat);
        watchHandler.removeCallbacks(completionCheck);
        checkHalfwayCompletion();
        flushWatchTime();
        if (prepared) {
            resumePlayback = player.getPlayWhenReady();
            resumePosition = (int) player.getCurrentPosition();
            if (resumePosition > 0) saveProgress(resumePosition);
            player.pause();
        }
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        if (player != null) player.release();
        super.onDestroy();
    }

    private void saveProgress(int position) {
        if (videoId == null || token == null) return;
        boolean watchedToEnd = completed;
        PROGRESS_WRITES.execute(() -> {
            try {
                JSONObject body = new JSONObject().put("position_ms", position)
                        .put("is_completed", watchedToEnd);
                BackendApi.send("/users/me/progress/" + videoId, "PUT", "application/json",
                        body.toString(), token);
            } catch (Exception error) {
                runOnUiThread(() -> Toast.makeText(getApplicationContext(),
                        "Không lưu được tiến độ xem.", Toast.LENGTH_SHORT).show());
            }
        });
    }

    private void flushWatchTime() {
        if (watchStartElapsed == 0) return;
        long elapsed = android.os.SystemClock.elapsedRealtime() - watchStartElapsed;
        watchStartElapsed = 0;
        if (elapsed <= 0 || videoId == null || token == null) return;
        final long duration = Math.min(elapsed, 300000);
        final String eventId = java.util.UUID.randomUUID().toString();
        final String currentVideo = videoId, currentToken = token;
        PROGRESS_WRITES.execute(() -> {
            try {
                JSONObject body = new JSONObject().put("event_id", eventId).put("duration_ms", duration);
                try {
                    BackendApi.send("/users/me/progress/" + currentVideo + "/watch-events", "POST", "application/json", body.toString(), currentToken);
                } catch (java.io.IOException first) {
                    if (first instanceof BackendApi.ApiException) throw first;
                    BackendApi.send("/users/me/progress/" + currentVideo + "/watch-events", "POST", "application/json", body.toString(), currentToken);
                }
            } catch (Exception error) {
                Log.w(PLAYER_TAG, "Unable to save watch time");
            }
        });
    }

    private static boolean isAndroidSoftwareDecoder(String name) {
        return name.startsWith("OMX.google.") || name.startsWith("c2.android.");
    }
}
