package com.timespace.mailbox;

import android.os.Bundle;
import androidx.appcompat.app.AppCompatActivity;
import com.timespace.mailbox.databinding.ActivityAboutBinding;

/** 关于时空信箱：Logo、名称、版本与产品介绍。 */
public final class AboutActivity extends AppCompatActivity {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        ActivityAboutBinding binding = ActivityAboutBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        binding.back.setOnClickListener(v -> finish());
        binding.version.setText("版本 " + BuildConfig.VERSION_NAME);
    }
}
