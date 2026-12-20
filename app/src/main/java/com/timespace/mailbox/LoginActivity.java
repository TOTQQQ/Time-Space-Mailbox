package com.timespace.mailbox;

import android.os.Bundle;
import androidx.appcompat.app.AppCompatActivity;
import com.timespace.mailbox.databinding.FragmentPlaceholderBinding;

/** Login screen integration point for member E. */
public final class LoginActivity extends AppCompatActivity {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        FragmentPlaceholderBinding binding = FragmentPlaceholderBinding.inflate(getLayoutInflater());
        binding.title.setText(R.string.login_expired);
        setContentView(binding.getRoot());
    }
}
