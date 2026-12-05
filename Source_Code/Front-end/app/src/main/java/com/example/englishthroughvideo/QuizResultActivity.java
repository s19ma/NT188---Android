package com.example.englishthroughvideo;

import android.content.Intent;
import android.os.Bundle;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;

public class QuizResultActivity extends AppCompatActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.quiz_result_actual);
        int score = getIntent().getIntExtra("SCORE", -1);
        int total = getIntent().getIntExtra("TOTAL", -1);
        TextView percentage = findViewById(R.id.quiz_result_percentage);
        TextView details = findViewById(R.id.quiz_result_details);
        if (total > 0 && score >= 0 && score <= total) {
            percentage.setText(getString(R.string.quiz_result_percentage, Math.round(100f * score / total)));
            details.setText(getString(R.string.quiz_result_score, score, total));
        } else {
            percentage.setText(R.string.quiz_result_unavailable_short);
            details.setText(R.string.quiz_result_unavailable);
        }
        findViewById(R.id.quiz_result_home).setOnClickListener(v -> {
            Intent intent = new Intent(this, HomeActivity.class);
            intent.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            startActivity(intent);
            finish();
        });
    }
}
