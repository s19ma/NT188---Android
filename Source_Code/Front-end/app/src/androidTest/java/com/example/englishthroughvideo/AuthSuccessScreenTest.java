package com.example.englishthroughvideo;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Intent;
import android.widget.TextView;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class AuthSuccessScreenTest {
    @Test public void registrationSuccessHasWorkingLoginButton() {
        checkScreen(RegisterSuccessActivity.class, "Xác minh thành công");
    }

    @Test public void passwordResetSuccessHasWorkingLoginButton() {
        checkScreen(ResetPasswordSuccessActivity.class, "Đổi mật khẩu thành công");
    }

    private void checkScreen(Class<? extends Activity> screen, String expectedTitle) {
        Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
        Intent intent = new Intent(instrumentation.getTargetContext(), screen);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        Activity activity = instrumentation.startActivitySync(intent);
        instrumentation.waitForIdleSync();
        TextView title = activity.findViewById(R.id.auth_success_title);
        assertNotNull(title);
        assertTrue(title.getText().toString().contains(expectedTitle));
        assertTrue(activity.findViewById(R.id.auth_success_login).hasOnClickListeners());
        instrumentation.runOnMainSync(() -> activity.findViewById(R.id.auth_success_login).performClick());
        instrumentation.waitForIdleSync();
        assertTrue(activity.isFinishing());
    }
}
