package com.example.englishthroughvideo;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Intent;
import android.graphics.Bitmap;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import android.os.ParcelFileDescriptor;
import java.io.InputStream;

/** Checks the player layout without a signed-in session or fake backend content. */
@RunWith(AndroidJUnit4.class)
public class LessonLayoutTest {
    @Test public void playerRendersLessonActions() throws Exception {
        Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
        Intent intent = new Intent(instrumentation.getTargetContext(), PlayerTranscriptActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        intent.putExtra("VIDEO_ID", "8e8083b6-f635-4a83-8b38-efccd9d2bdbf");
        intent.putExtra("VIDEO_TITLE", "Can climate change affect our mental health?");
        Activity activity = instrumentation.startActivitySync(intent);
        instrumentation.waitForIdleSync();
        assertNotNull(activity.findViewById(R.id.video_view));
        assertTrue(hasText(activity.getWindow().getDecorView(), "Ôn flashcard"));
        assertTrue(hasText(activity.getWindow().getDecorView(), "Làm trắc nghiệm"));
        capture(instrumentation, "/sdcard/lesson-layout-unauthenticated.png");
        activity.finish();
    }

    @Test public void progressRendersStatisticsTiles() throws Exception {
        Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
        Intent intent = new Intent(instrumentation.getTargetContext(), ProgressActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        Activity activity = instrumentation.startActivitySync(intent);
        instrumentation.waitForIdleSync();
        assertNotNull(activity.findViewById(R.id.tv_stat_completed_videos));
        assertNotNull(activity.findViewById(R.id.tv_stat_saved_words));
        assertNotNull(activity.findViewById(R.id.tv_stat_due_cards));
        capture(instrumentation, "/sdcard/progress-layout-unauthenticated.png");
        activity.finish();
    }

    private void capture(Instrumentation instrumentation, String filename) throws Exception {
        Bitmap screenshot = instrumentation.getUiAutomation().takeScreenshot();
        assertNotNull(screenshot);
        ParcelFileDescriptor fd = instrumentation.getUiAutomation().executeShellCommand("screencap -p " + filename);
        try (InputStream stream = new ParcelFileDescriptor.AutoCloseInputStream(fd)) {
            while (stream.read() != -1) { /* wait for screencap to finish */ }
        }
    }

    private boolean hasText(View view, String value) {
        if (view instanceof TextView && ((TextView) view).getText().toString().contains(value)) return true;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) if (hasText(group.getChildAt(i), value)) return true;
        }
        return false;
    }

}
