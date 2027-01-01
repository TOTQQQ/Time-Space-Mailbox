package com.timespace.mailbox;

import android.os.Bundle;
import android.view.View;
import android.content.SharedPreferences;
import android.content.Intent;
import androidx.appcompat.app.AppCompatActivity;
import androidx.fragment.app.Fragment;
import com.timespace.mailbox.databinding.ActivityMainBinding;

public final class MainActivity extends AppCompatActivity {
    private ActivityMainBinding binding;
    private SessionManager session;
    private final SharedPreferences.OnSharedPreferenceChangeListener listener = (prefs, key) -> updateBanner();

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        session = SessionManager.get(this);
        boolean debugPreview = BuildConfig.DEBUG && SessionManager.EMULATOR_SERVER.equals(session.serverUrl());
        if (session.token().trim().isEmpty() && !debugPreview) {
            startActivity(new Intent(this, LoginActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP));
            finish();
            return;
        }
        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        NotificationChannels.ensure(this);
        if (session.userId() > 0) {
            ReadyCheckScheduler.schedule(this);
        }

        binding.navigation.setOnItemSelectedListener(item -> {
            int id = item.getItemId();
            Fragment page = id == R.id.profile ? new ProfileFragment()
                    : id == R.id.timeline ? new TimelineFragment() : new HomeFragment();
            getSupportFragmentManager().beginTransaction()
                    .setTransition(androidx.fragment.app.FragmentTransaction.TRANSIT_FRAGMENT_FADE)
                    .replace(R.id.content, page).commit();
            return true;
        });
        if (state == null) binding.navigation.setSelectedItemId(
                getIntent().getBooleanExtra("openProfile", false) ? R.id.profile : R.id.home);
    }

    @Override protected void onNewIntent(android.content.Intent intent) {
        super.onNewIntent(intent);
        if (binding != null && intent.getBooleanExtra("openProfile", false))
            binding.navigation.setSelectedItemId(R.id.profile);
    }

    @Override protected void onStart() {
        super.onStart();
        if (binding == null) return;
        session.prefs.registerOnSharedPreferenceChangeListener(listener);
        updateBanner();
    }

    @Override protected void onStop() {
        if (binding != null) session.prefs.unregisterOnSharedPreferenceChangeListener(listener);
        super.onStop();
    }

    private void updateBanner() {
        binding.demoBanner.setVisibility(session.isDemoAccount() ? View.VISIBLE : View.GONE);
    }
}