package com.example.englishthroughvideo;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

public class ProfileActivity extends AppCompatActivity {

    private static final int PICK_IMAGE_REQUEST = 1001;
    private ImageView ivAvatar;
    private TextView tvProfileName, tvProfileEmail;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.layout_11_h_s_c_nh_n);

        ivAvatar = findViewById(R.id.iv_avatar);
        tvProfileName = findViewById(R.id.tv_profile_name);
        tvProfileEmail = findViewById(R.id.tv_profile_email);

        View btnChangeAvatar = findViewById(R.id.btn_change_avatar);
        View btnEditProfile = findViewById(R.id.btn_edit_profile);
        View btnLogout = findViewById(R.id.btn_logout);
        View btnSpacedRepetition = findViewById(R.id.btn_spaced_repetition);
        View btnAdminPanel = findViewById(R.id.btn_admin_panel);

        View.OnClickListener changeAvatarListener = v -> {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.setType("image/*");
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            startActivityForResult(intent, PICK_IMAGE_REQUEST);
        };
        if (btnChangeAvatar != null) btnChangeAvatar.setOnClickListener(changeAvatarListener);
        if (ivAvatar != null) ivAvatar.setOnClickListener(changeAvatarListener);

        // Click to Edit Profile Information
        if (btnEditProfile != null) {
            btnEditProfile.setOnClickListener(v -> showEditProfileDialog());
        }

        if (btnSpacedRepetition != null) {
            btnSpacedRepetition.setOnClickListener(v ->
                    startActivity(new Intent(this, SpacedRepetitionActivity.class)));
        }

        if (btnAdminPanel != null) {
            btnAdminPanel.setOnClickListener(v -> {
                if (BackendApi.token == null) {
                    Toast.makeText(this, "Bạn cần đăng nhập lại.", Toast.LENGTH_SHORT).show();
                    return;
                }
                BackendApi.run(this, () -> (org.json.JSONObject) BackendApi.send(
                        "/admin/overview", "GET", null, null, BackendApi.token), result ->
                        startActivity(new Intent(this, AdminActivity.class)),
                        error -> Toast.makeText(this, error, Toast.LENGTH_LONG).show());
            });
        }

        // Click Logout -> Open Login screen
        if (btnLogout != null) {
            btnLogout.setOnClickListener(v -> {
                BackendApi.token = null;
                SessionManager.clear(this);
                Toast.makeText(ProfileActivity.this, "Đã đăng xuất tài khoản", Toast.LENGTH_SHORT).show();
                Intent intent = new Intent(ProfileActivity.this, LoginActivity.class);
                intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                startActivity(intent);
            });
        }

        // Bottom Navigation Bar Tabs
        View navHome = findViewById(R.id.nav_home);
        if (navHome != null) navHome.setOnClickListener(v -> startActivity(new Intent(ProfileActivity.this, HomeActivity.class)));

        View navVocabulary = findViewById(R.id.nav_vocabulary);
        if (navVocabulary != null) navVocabulary.setOnClickListener(v -> startActivity(new Intent(ProfileActivity.this, VocabularyActivity.class)));

        View navFlashcard = findViewById(R.id.nav_flashcard);
        if (navFlashcard != null) navFlashcard.setOnClickListener(v -> startActivity(new Intent(ProfileActivity.this, FlashcardActivity.class)));

        View navProgress = findViewById(R.id.nav_progress);
        if (navProgress != null) navProgress.setOnClickListener(v -> startActivity(new Intent(ProfileActivity.this, ProgressActivity.class)));
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (BackendApi.token == null) BackendApi.token = SessionManager.load(this);
        if (BackendApi.token == null) return;
        final String avatarToken = BackendApi.token;
        BackendApi.run(this, () -> BackendApi.getAvatar(avatarToken), bytes -> {
            if (avatarToken.equals(BackendApi.token) && bytes != null && ivAvatar != null)
                ivAvatar.setImageBitmap(android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.length));
        }, error -> { });
        BackendApi.run(this, () -> (org.json.JSONObject) BackendApi.send(
                "/users/me", "GET", null, null, BackendApi.token), user -> {
            if (tvProfileName != null) tvProfileName.setText(user.isNull("display_name") ? "" : user.optString("display_name", ""));
            if (tvProfileEmail != null) tvProfileEmail.setText(user.optString("email", ""));
        });
    }

    private void showEditProfileDialog() {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle("Chỉnh sửa thông tin cá nhân");

        final EditText inputName = new EditText(this);
        inputName.setHint("Họ và tên");
        if (tvProfileName != null) inputName.setText(tvProfileName.getText().toString());

        final EditText inputEmail = new EditText(this);
        inputEmail.setHint("Email");
        if (tvProfileEmail != null) inputEmail.setText(tvProfileEmail.getText().toString());

        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(40, 20, 40, 20);
        layout.addView(inputName);
        layout.addView(inputEmail);
        builder.setView(layout);

        builder.setPositiveButton("Lưu", (dialog, which) -> {
            String newName = inputName.getText().toString().trim();
            String newEmail = inputEmail.getText().toString().trim();

            if (newName.isEmpty()) return;
            BackendApi.run(ProfileActivity.this, () -> BackendApi.send("/users/me", "PATCH", "application/json",
                    new org.json.JSONObject().put("display_name", newName).toString(), BackendApi.token), result -> {
                if (tvProfileName != null) tvProfileName.setText(newName);
                if (!newEmail.equals(tvProfileEmail == null ? "" : tvProfileEmail.getText().toString())) {
                    Toast.makeText(ProfileActivity.this, "Backend chưa hỗ trợ đổi email.", Toast.LENGTH_LONG).show();
                }
            });
        });

        builder.setNegativeButton("Hủy", (dialog, which) -> dialog.cancel());
        builder.show();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == PICK_IMAGE_REQUEST && resultCode == RESULT_OK && data != null && data.getData() != null) {
            Uri imageUri = data.getData();
            final String token = BackendApi.token;
            if (token == null) return;
            BackendApi.run(this, () -> {
                android.graphics.BitmapFactory.Options bounds = new android.graphics.BitmapFactory.Options();
                bounds.inJustDecodeBounds = true;
                try (java.io.InputStream in = getContentResolver().openInputStream(imageUri)) {
                    android.graphics.BitmapFactory.decodeStream(in, null, bounds);
                }
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw new java.io.IOException("Invalid image");
                android.graphics.BitmapFactory.Options options = new android.graphics.BitmapFactory.Options();
                options.inSampleSize = 1;
                while (bounds.outWidth / options.inSampleSize > 1024 || bounds.outHeight / options.inSampleSize > 1024) options.inSampleSize *= 2;
                android.graphics.Bitmap bitmap;
                try (java.io.InputStream in = getContentResolver().openInputStream(imageUri)) {
                    bitmap = android.graphics.BitmapFactory.decodeStream(in, null, options);
                }
                if (bitmap == null) throw new java.io.IOException("Invalid image");
                java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream();
                bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, output);
                bitmap.recycle();
                byte[] uploadedBytes = output.toByteArray();
                BackendApi.sendMultipart("/users/me/avatar", "file", "avatar.jpg", "image/jpeg",
                        new java.io.ByteArrayInputStream(uploadedBytes), token);
                return uploadedBytes;
            }, bytes -> {
                if (!token.equals(BackendApi.token)) return;
                if (bytes != null && ivAvatar != null) {
                    ivAvatar.setImageBitmap(android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.length));
                }
                Toast.makeText(this, "Đã lưu ảnh đại diện.", Toast.LENGTH_SHORT).show();
                BackendApi.run(this, () -> BackendApi.getAvatar(token), syncedBytes -> {
                    if (token.equals(BackendApi.token) && syncedBytes != null && ivAvatar != null) {
                        ivAvatar.setImageBitmap(android.graphics.BitmapFactory.decodeByteArray(
                                syncedBytes, 0, syncedBytes.length));
                    }
                }, error -> { });
            }, error -> Toast.makeText(this, "Không thể lưu ảnh đại diện: " + error, Toast.LENGTH_LONG).show());
        }
    }
}
