package com.timespace.mailbox;

import android.os.Bundle;
import android.view.View;
import androidx.fragment.app.Fragment;
import com.timespace.mailbox.databinding.FragmentPlaceholderBinding;

public abstract class PlaceholderFragment extends Fragment {
    private final int title;
    protected PlaceholderFragment(int title) {
        super(R.layout.fragment_placeholder);
        this.title = title;
    }
    @Override public void onViewCreated(View view, Bundle state) {
        FragmentPlaceholderBinding.bind(view).title.setText(title);
    }
}
