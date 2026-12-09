package com.example.englishthroughvideo;

import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import android.widget.LinearLayout;
import android.widget.HorizontalScrollView;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.ArrayList;
import java.util.List;
import java.lang.ref.WeakReference;
import android.util.LruCache;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

public class HomeActivity extends AppCompatActivity {

    private TextView tabAll, tabLearning, tabCompleted, status;
    private LinearLayout videoList;
    private EditText search;
    private JSONArray videos;
    private final Map<String, JSONObject> progress = new HashMap<>();
    private final Map<String, JSONObject> lessonPractice = new HashMap<>();
    private boolean lessonPracticeAvailable;
    private int selectedTab;
    private int loadVersion;
    private boolean resumePromptShown;
    private JSONObject tagsByVideo = new JSONObject();
    private JSONArray availableTags = new JSONArray();
    private String selectedTag = "";
    private LinearLayout tagBar;
    private final Map<String, List<WeakReference<ImageView>>> pendingImages = new HashMap<>();
    private final LruCache<String, Bitmap> imageCache = new LruCache<String, Bitmap>(12 * 1024 * 1024) {
        @Override protected int sizeOf(String key, Bitmap bitmap) { return bitmap.getAllocationByteCount(); }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        androidx.core.view.WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView()).setAppearanceLightStatusBars(true);
        setContentView(R.layout.layout_4_home_th_vi_n_video);
        View screen = ((android.view.ViewGroup) findViewById(android.R.id.content)).getChildAt(0);
        int bottomPadding = screen.getPaddingBottom();
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(screen, (view, insets) -> {
            int bottom = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars()).bottom;
            view.setPadding(view.getPaddingLeft(), view.getPaddingTop(), view.getPaddingRight(), bottomPadding + bottom);
            return insets;
        });
        androidx.core.view.ViewCompat.requestApplyInsets(screen);

        tabAll = findViewById(R.id.tab_all);
        tabLearning = findViewById(R.id.tab_learning);
        tabCompleted = findViewById(R.id.tab_completed);
        status = findViewById(R.id.video_status);
        videoList = findViewById(R.id.video_list);
        search = findViewById(R.id.et_search);
        View searchRow = (View) search.getParent();
        if (searchRow.getParent() instanceof LinearLayout) {
            LinearLayout content = (LinearLayout) searchRow.getParent();
            int searchIndex = content.indexOfChild(searchRow);
            if (searchIndex > 0 && content.getChildAt(searchIndex - 1) instanceof TextView) {
                TextView heading = (TextView) content.getChildAt(searchIndex - 1);
                String header = "▶  English Through Video\n\nKhám phá video\nHọc tiếng Anh qua những video thú vị";
                android.text.SpannableString styled = new android.text.SpannableString(header);
                styled.setSpan(new android.text.style.RelativeSizeSpan(0.62f), 0,
                        "▶  English Through Video".length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                int captionStart = header.indexOf("Học tiếng Anh");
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
                LinearLayout.LayoutParams headingParams = (LinearLayout.LayoutParams) heading.getLayoutParams();
                headingParams.width = LinearLayout.LayoutParams.MATCH_PARENT;
                heading.setLayoutParams(headingParams);
            }
        }
        View streakCard = findViewById(R.id.streak_card);
        streakCard.setOnClickListener(v -> startActivity(new Intent(this, ProgressActivity.class)));
        if (status.getParent() instanceof LinearLayout) {
            LinearLayout parent = (LinearLayout) status.getParent();
            HorizontalScrollView scroll = new HorizontalScrollView(this);
            scroll.setHorizontalScrollBarEnabled(false);
            tagBar = new LinearLayout(this);
            tagBar.setOrientation(LinearLayout.HORIZONTAL);
            scroll.addView(tagBar);
            View stateRow = (View) tabAll.getParent();
            int beforeHeading = parent.indexOfChild(stateRow) - 1;
            parent.addView(scroll, Math.max(0, beforeHeading));
        }
        tabAll.setOnClickListener(v -> selectTab(0));
        tabLearning.setOnClickListener(v -> selectTab(1));
        tabCompleted.setOnClickListener(v -> selectTab(2));

        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                renderVideos();
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        // Bottom Navigation Bar Tabs
        View navVocabulary = findViewById(R.id.nav_vocabulary);
        if (navVocabulary != null) navVocabulary.setOnClickListener(v -> startActivity(new Intent(HomeActivity.this, VocabularyActivity.class)));
        View navFlashcard = findViewById(R.id.nav_flashcard);
        if (navFlashcard != null) navFlashcard.setOnClickListener(v -> startActivity(new Intent(HomeActivity.this, FlashcardActivity.class)));
        View navProgress = findViewById(R.id.nav_progress);
        if (navProgress != null) navProgress.setOnClickListener(v -> startActivity(new Intent(HomeActivity.this, ProgressActivity.class)));
        View navProfile = findViewById(R.id.nav_profile);
        if (navProfile != null) navProfile.setOnClickListener(v -> startActivity(new Intent(HomeActivity.this, ProfileActivity.class)));
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (BackendApi.token == null) BackendApi.token = SessionManager.load(this);
        String token = BackendApi.token;
        if (token == null) {
            startActivity(new Intent(this, LoginActivity.class));
            finish();
            return;
        }
        int version = ++loadVersion;
        offerFlashcardResume(token, version);
        loadStreak(token, version);
        loadTags(version);
        status.setText("Đang tải video…");
        status.setOnClickListener(null);
        BackendApi.run(this, () -> {
            JSONArray catalog = (JSONArray) BackendApi.send("/videos", "GET", null, null, null);
            Map<String, JSONObject> positions = new HashMap<>();
            for (int skip = 0; ; skip += 100) {
                JSONArray page = (JSONArray) BackendApi.send(
                        "/users/me/progress?limit=100&skip=" + skip, "GET", null, null, token);
                for (int i = 0; i < page.length(); i++) {
                    JSONObject row = page.getJSONObject(i);
                    positions.put(row.getString("video_id"), row);
                }
                if (page.length() < 100) break;
            }
            JSONArray practice = null;
            try { practice = (JSONArray) BackendApi.send("/users/me/lesson-practice", "GET", null, null, token); }
            catch (BackendApi.ApiException error) {
                if (error.status == 401 || error.status == 403) throw error;
                android.util.Log.w("HomeActivity", "Lesson progress unavailable (HTTP " + error.status + ")");
            } catch (java.io.IOException error) {
                android.util.Log.w("HomeActivity", "Unable to load lesson progress");
            }
            return new Catalog(catalog, positions, practice);
        }, result -> {
            if (version != loadVersion) return;
            videos = result.videos;
            progress.clear();
            progress.putAll(result.progress);
            lessonPractice.clear();
            lessonPracticeAvailable = result.practice != null;
            if (result.practice != null) for (int i = 0; i < result.practice.length(); i++) {
                JSONObject row = result.practice.optJSONObject(i);
                if (row != null) lessonPractice.put(row.optString("video_id"), row);
            }
            renderVideos();
        }, error -> {
            if (version != loadVersion) return;
            status.setText(error + " Chạm để đăng nhập lại hoặc tải lại.");
            status.setOnClickListener(v -> {
                if (error.startsWith("Sai email")) {
                    BackendApi.token = null;
                    startActivity(new Intent(this, LoginActivity.class));
                    finish();
                } else {
                    recreate();
                }
            });
        });
    }

    private void offerFlashcardResume(String token, int version) {
        if (resumePromptShown) return;
        BackendApi.run(this, () -> (JSONObject) BackendApi.send("/users/me", "GET", null, null, token), user -> {
            String owner = user.optString("id");
            JSONObject snapshot = FlashcardSessionStore.read(this, owner);
            if (version != loadVersion || isFinishing() || owner.isEmpty() || snapshot == null
                    || !owner.equals(snapshot.optString("owner")) || snapshot.optJSONArray("cards") == null
                    || snapshot.optJSONArray("cards").length() == 0) return;
            resumePromptShown = true;
            new androidx.appcompat.app.AlertDialog.Builder(this)
                    .setTitle("Tiếp tục học")
                    .setMessage("Bạn có một phiên flashcard chưa hoàn thành.")
                    .setPositiveButton("Tiếp tục học", (dialog, which) -> {
                        Intent intent = new Intent(this, FlashcardActivity.class);
                        intent.putExtra("resume_flashcard_session", true);
                        startActivity(intent);
                    })
                    .setNegativeButton("Bỏ phiên", (dialog, which) -> {
                        if (!FlashcardSessionStore.clear(this, owner)) android.widget.Toast.makeText(this, "Không thể xóa phiên trên thiết bị.", android.widget.Toast.LENGTH_LONG).show();
                    })
                    .setNeutralButton("Để sau", (dialog, which) -> { })
                    .show();
        }, error -> { });
    }

    private void loadStreak(String token, int version) {
        TextView count = findViewById(R.id.streak_count);
        count.setText("Đang tải…");
        BackendApi.run(this, () -> (JSONObject) BackendApi.send("/users/me/streak", "GET", null, null, token), result -> {
            if (version != loadVersion) return;
            count.setText(result.optInt("current_streak") + " ngày liên tiếp");
        }, error -> { if (version == loadVersion) count.setText("Chưa tải được số ngày liên tiếp"); });
    }

    private void selectTab(int index) {
        selectedTab = index;
        TextView[] tabs = {tabAll, tabLearning, tabCompleted};
        for (int i = 0; i < tabs.length; i++) {
            tabs[i].setBackgroundResource(i == index ? R.drawable.bg_chip_selected : R.drawable.bg_chip_unselected);
            tabs[i].setTextColor(i == index ? Color.WHITE : Color.parseColor("#64748B"));
        }
        renderVideos();
    }

    private void loadTags(int version) {
        BackendApi.run(this, () -> (JSONObject) BackendApi.send("/video-tags", "GET", null, null, null), result -> {
            if (version != loadVersion) return;
            JSONObject mapping = result.optJSONObject("videos");
            tagsByVideo = mapping == null ? new JSONObject() : mapping;
            JSONArray tags = result.optJSONArray("tags");
            availableTags = tags == null ? new JSONArray() : tags;
            boolean exists = selectedTag.isEmpty();
            for (int i = 0; i < availableTags.length(); i++) if (selectedTag.equals(availableTags.optString(i))) exists = true;
            if (!exists) selectedTag = "";
            renderTagBar(); renderVideos();
        }, error -> {
            if (version == loadVersion && tagBar != null) {
                tagBar.removeAllViews();
                TextView retry = new TextView(this);
                retry.setText("Không tải được bộ lọc · Chạm để thử lại");
                retry.setTextColor(Color.parseColor("#64748B"));
                retry.setPadding(0, 8, 0, 16);
                retry.setOnClickListener(v -> loadTags(version));
                tagBar.addView(retry);
            }
        });
    }

    private void renderTagBar() {
        if (tagBar == null) return;
        tagBar.removeAllViews();
        addTagChip("Tất cả", "");
        for (int i = 0; i < availableTags.length(); i++) {
            String tag = availableTags.optString(i, "");
            if (!tag.isEmpty()) addTagChip(tag, tag);
        }
    }

    private void addTagChip(String label, String tag) {
        TextView chip = new TextView(this);
        boolean selected = selectedTag.equals(tag);
        chip.setText(label);
        chip.setTextColor(selected ? Color.WHITE : Color.parseColor("#475569"));
        chip.setBackgroundResource(selected ? R.drawable.bg_chip_selected : R.drawable.bg_chip_unselected);
        int px = Math.round(12 * getResources().getDisplayMetrics().density);
        chip.setPadding(px, px / 2, px, px / 2);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.setMargins(0, 0, px / 2, px);
        chip.setLayoutParams(lp);
        chip.setOnClickListener(v -> { selectedTag = tag; renderTagBar(); renderVideos(); });
        tagBar.addView(chip);
    }

    private void renderVideos() {
        if (videos == null) return;
        videoList.removeAllViews();
        boolean landscape = getResources().getConfiguration().orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
        LinearLayout rowContainer = null;
        int visibleCards = 0;
        String query = search.getText().toString().trim().toLowerCase(Locale.ROOT);
        for (int i = 0; i < videos.length(); i++) {
            JSONObject video = videos.optJSONObject(i);
            if (video == null) continue;
            String id = video.optString("id");
            String title = video.optString("title");
            JSONArray tags = tagsByVideo.optJSONArray(id);
            if (!selectedTag.isEmpty()) {
                boolean matched = false;
                if (tags != null) for (int t = 0; t < tags.length(); t++) if (selectedTag.equals(tags.optString(t))) matched = true;
                if (!matched) continue;
            }
            JSONObject position = progress.get(id);
            boolean completed = position != null && position.optBoolean("is_completed");
            if (selectedTab == 1 && (position == null || completed)) continue;
            if (selectedTab == 2 && !completed) continue;
            if (!title.toLowerCase(Locale.ROOT).contains(query)) continue;

            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.HORIZONTAL);
            card.setBackgroundResource(R.drawable.bg_card_white);
            card.setClickable(true);
            card.setFocusable(true);
            String level = video.isNull("cefr_level") ? "" : video.optString("cefr_level", "");
            int padding = Math.round(10 * getResources().getDisplayMetrics().density);
            card.setPadding(padding, padding, padding, padding);
            LinearLayout details = new LinearLayout(this);
            details.setOrientation(LinearLayout.VERTICAL);
            String thumbnailUrl = video.optString("thumbnail_url", "");
            if (!thumbnailUrl.isEmpty()) {
                ImageView thumbnail = new ImageView(this);
                thumbnail.setScaleType(ImageView.ScaleType.CENTER_CROP);
                thumbnail.setBackgroundResource(R.drawable.bg_practice_soft);
                thumbnail.setClipToOutline(true);
                thumbnail.setContentDescription("Thumbnail: " + title);
                android.widget.FrameLayout imageFrame = new android.widget.FrameLayout(this);
                imageFrame.addView(thumbnail, new android.widget.FrameLayout.LayoutParams(-1, -1));
                int seconds = video.optInt("duration_seconds", 0);
                if (seconds > 0) {
                    TextView duration = new TextView(this);
                    duration.setText(String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60));
                    duration.setTextSize(10); duration.setTextColor(Color.WHITE);
                    duration.setBackgroundColor(0xCC0F172A);
                    int gap = Math.round(3 * getResources().getDisplayMetrics().density);
                    duration.setPadding(gap, gap, gap, gap);
                    android.widget.FrameLayout.LayoutParams durationParams = new android.widget.FrameLayout.LayoutParams(-2, -2,
                            android.view.Gravity.BOTTOM | android.view.Gravity.END);
                    durationParams.setMargins(gap, gap, gap, gap);
                    imageFrame.addView(duration, durationParams);
                }
                LinearLayout.LayoutParams imageLayout = new LinearLayout.LayoutParams(
                        Math.round(110 * getResources().getDisplayMetrics().density),
                        Math.round(78 * getResources().getDisplayMetrics().density));
                imageLayout.setMarginEnd(padding);
                card.addView(imageFrame, imageLayout);
                loadThumbnail(thumbnailUrl, thumbnail);
            }
            card.addView(details, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
            TextView titleView = new TextView(this);
            titleView.setText(title);
            titleView.setTextColor(Color.parseColor("#0F172A"));
            titleView.setTextSize(16);
            titleView.setTypeface(null, android.graphics.Typeface.BOLD);
            details.addView(titleView);
            if ((tags != null && tags.length() > 0) || !level.isEmpty()) {
                HorizontalScrollView chipScroll = new HorizontalScrollView(this);
                chipScroll.setHorizontalScrollBarEnabled(false);
                LinearLayout chipRow = new LinearLayout(this);
                chipRow.setOrientation(LinearLayout.HORIZONTAL);
                chipScroll.addView(chipRow);
                LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(-1, -2);
                rowParams.topMargin = Math.round(6 * getResources().getDisplayMetrics().density);
                details.addView(chipScroll, rowParams);
                if (tags != null) for (int t = 0; t < tags.length(); t++) {
                    String tag = tags.optString(t, "");
                    if (!tag.isEmpty()) addVideoBadge(chipRow, tag, false);
                }
                if (!level.isEmpty() && !"null".equals(level)) addVideoBadge(chipRow, level, true);
            }

            TextView learningBadge = new TextView(this);
            boolean started = position != null && position.optInt("position_ms", 0) > 0;
            String badgeText = completed ? "Hoàn thành" : (started ? "Đang học" : "Chưa học");
            int badgeColor = completed ? Color.parseColor("#15803D")
                    : (started ? Color.parseColor("#D97706") : Color.parseColor("#64748B"));
            learningBadge.setText(badgeText);
            JSONObject practice = lessonPractice.get(id);
            int steps = (completed ? 1 : 0) + (practice != null && practice.optBoolean("flashcard_completed") ? 1 : 0)
                    + (practice != null && practice.optBoolean("quiz_completed") ? 1 : 0);
            if (lessonPracticeAvailable) learningBadge.setText((steps == 3 ? "Bài hoàn thành" : badgeText) + " · " + steps + "/3 bước");
            learningBadge.setTextSize(12);
            learningBadge.setTextColor(badgeColor);
            learningBadge.setPadding(0, Math.round(6 * getResources().getDisplayMetrics().density), 0, 0);
            details.addView(learningBadge);
            if (lessonPracticeAvailable) {
                android.widget.ProgressBar bar = new android.widget.ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
                bar.setMax(3); bar.setProgress(steps);
                bar.setProgressTintList(android.content.res.ColorStateList.valueOf(Color.parseColor("#4F46E5")));
                LinearLayout.LayoutParams barParams = new LinearLayout.LayoutParams(-1, Math.round(5 * getResources().getDisplayMetrics().density));
                barParams.topMargin = Math.round(5 * getResources().getDisplayMetrics().density);
                details.addView(bar, barParams);
            }
            LinearLayout.LayoutParams layout = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            layout.bottomMargin = padding / 2;
            if (landscape) {
                if (visibleCards % 2 == 0) {
                    rowContainer = new LinearLayout(this);
                    rowContainer.setOrientation(LinearLayout.HORIZONTAL);
                    videoList.addView(rowContainer, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
                }
                LinearLayout.LayoutParams gridParams = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                gridParams.setMargins(0, 0, padding / 2, padding / 2);
                rowContainer.addView(card, gridParams);
                visibleCards++;
            } else videoList.addView(card, layout);
            card.setOnClickListener(v -> {
                Intent intent = new Intent(this, PlayerTranscriptActivity.class);
                intent.putExtra("VIDEO_ID", id);
                intent.putExtra("VIDEO_TITLE", title);
                intent.putExtra("VIDEO_COMPLETED", completed);
                intent.putExtra("POSITION_MS", position == null || completed ? 0 : position.optInt("position_ms"));
                startActivity(intent);
            });
        }
        if (landscape && visibleCards % 2 != 0 && rowContainer != null) {
            rowContainer.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        }
        status.setText(videoList.getChildCount() == 0 ? "Không có video phù hợp." : "");
    }

    private void addVideoBadge(LinearLayout row, String label, boolean level) {
        TextView badge = new TextView(this);
        badge.setText(label);
        badge.setTextSize(11);
        badge.setTextColor(level ? Color.parseColor("#15803D") : Color.parseColor("#4338CA"));
        badge.setBackgroundResource(level ? R.drawable.bg_practice_green : R.drawable.bg_practice_soft);
        int px = Math.round(7 * getResources().getDisplayMetrics().density);
        badge.setPadding(px, px / 3, px, px / 3);
        badge.setSingleLine(true);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-2, -2);
        params.setMarginEnd(px / 2);
        row.addView(badge, params);
    }

    private void loadThumbnail(String imageUrl, ImageView target) {
        Bitmap cached = imageCache.get(imageUrl);
        if (cached != null) { target.setImageBitmap(cached); return; }
        List<WeakReference<ImageView>> waiting = pendingImages.get(imageUrl);
        if (waiting != null) { waiting.add(new WeakReference<>(target)); return; }
        waiting = new ArrayList<>();
        waiting.add(new WeakReference<>(target));
        pendingImages.put(imageUrl, waiting);
        BackendApi.run(this, () -> {
            HttpURLConnection connection = (HttpURLConnection) new URL(imageUrl).openConnection();
            connection.setConnectTimeout(12000);
            connection.setReadTimeout(15000);
            try {
                try (InputStream input = connection.getInputStream()) {
                    Bitmap bitmap = BitmapFactory.decodeStream(input);
                    if (bitmap == null) throw new IllegalStateException("Không đọc được thumbnail.");
                    return bitmap;
                }
            } finally {
                connection.disconnect();
            }
        }, bitmap -> {
            imageCache.put(imageUrl, bitmap);
            List<WeakReference<ImageView>> targets = pendingImages.remove(imageUrl);
            if (targets != null) for (WeakReference<ImageView> ref : targets) {
                ImageView view = ref.get(); if (view != null) view.setImageBitmap(bitmap);
            }
        }, error -> {
            List<WeakReference<ImageView>> targets = pendingImages.remove(imageUrl);
            if (targets != null) for (WeakReference<ImageView> ref : targets) {
                ImageView view = ref.get(); if (view != null) view.setVisibility(View.GONE);
            }
        });
    }

    private static final class Catalog {
        final JSONArray videos;
        final Map<String, JSONObject> progress;
        final JSONArray practice;

        Catalog(JSONArray videos, Map<String, JSONObject> progress, JSONArray practice) {
            this.videos = videos;
            this.progress = progress;
            this.practice = practice;
        }
    }
}
