package com.example.englishthroughvideo;

import android.content.Intent;
import android.os.Bundle;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;

public class ResetPasswordSuccessActivity extends AppCompatActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.layout_auth_success);
        ((TextView) findViewById(R.id.auth_success_title)).setText("Đổi mật khẩu thành công!");
        ((TextView) findViewById(R.id.auth_success_message)).setText("Hãy đăng nhập bằng mật khẩu mới để tiếp tục học.");
        findViewById(R.id.auth_success_login).setOnClickListener(v -> {
            Intent intent = new Intent(this, LoginActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            startActivity(intent);
            finish();
        });
    }
}
