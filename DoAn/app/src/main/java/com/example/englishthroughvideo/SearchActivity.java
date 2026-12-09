package com.example.englishthroughvideo;

import android.os.Bundle;
import android.view.View;
import android.widget.Toast;
import android.content.Intent;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;

public class SearchActivity extends AppCompatActivity {
    private int searchGeneration;
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad, pad, pad);

        TextView heading = new TextView(this);
        heading.setText("Tìm kiếm video");
        heading.setTextSize(24);
        root.addView(heading);

        EditText query = new EditText(this);
        query.setHint("Nhập tiêu đề, mô tả hoặc chủ đề");
        root.addView(query);

        Button search = new Button(this);
        search.setText("Tìm kiếm");
        root.addView(search);

        TextView status = new TextView(this);
        root.addView(status);

        ListView results = new ListView(this);
        root.addView(results);
        setContentView(root);

        search.setOnClickListener(v -> {
            int generation = ++searchGeneration;
            String keyword = query.getText().toString().trim();
            results.setOnItemClickListener(null);
            results.setAdapter(null);
            if (keyword.isEmpty()) {
                status.setText("Nhập từ khóa để tìm.");
                return;
            }
            status.setText("Đang tìm...");
            BackendApi.run(this, () -> (JSONArray) BackendApi.send(
                    "/videos/search?q=" + java.net.URLEncoder.encode(keyword, "UTF-8") + "&limit=30",
                    "GET", null, null, null), rows -> {
                if (generation != searchGeneration) return;
                ArrayList<String> labels = new ArrayList<>();
                ArrayList<String> ids = new ArrayList<>();
                ArrayList<String> titles = new ArrayList<>();
                for (int i = 0; i < rows.length(); i++) {
                    JSONObject item = rows.optJSONObject(i);
                    if (item != null) {
                        labels.add(item.optString("title") + " · " + item.optString("subtitle"));
                        ids.add(item.optString("id"));
                        titles.add(item.optString("title"));
                    }
                }
                if (labels.isEmpty()) {
                    status.setText("Không tìm thấy video phù hợp.");
                    results.setAdapter(new ArrayAdapter<>(this,
                            android.R.layout.simple_list_item_1,
                            new ArrayList<>(java.util.Collections.singletonList(
                                    "Thử từ khóa khác hoặc kiểm tra tiêu đề video."))));
                    return;
                }
                results.setAdapter(new ArrayAdapter<>(this,
                        android.R.layout.simple_list_item_1, labels));
                results.setOnItemClickListener((parent, view, position, id) -> {
                    Intent intent = new Intent(this, PlayerTranscriptActivity.class);
                    intent.putExtra("VIDEO_ID", ids.get(position));
                    intent.putExtra("VIDEO_TITLE", titles.get(position));
                    startActivity(intent);
                });
                status.setText(labels.size() + " kết quả");
            }, error -> {
                if (generation == searchGeneration) status.setText(error);
            });
        });
    }
}
