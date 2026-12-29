package io.finaceplay.sample.publishedhost;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.ComponentActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.finaceplay.android.core.config.FrameworkConfig;
import com.finaceplay.android.core.runtime.PollingController;
import com.finaceplay.android.core.uikit.UiRow;
import com.finaceplay.android.core.uikit.UiRowAdapter;

/** Consumer app resolves framework modules from Maven coordinates, not project dependencies. */
public final class PublishedHostActivity extends ComponentActivity {
    private PollingController polling;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        FrameworkConfig config = FrameworkConfig.builder()
                .debug(BuildConfig.DEBUG)
                .timeSource(System::currentTimeMillis)
                .build();

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int padding = (int) (16 * getResources().getDisplayMetrics().density);
        root.setPadding(padding, padding, padding, padding);

        TextView clock = new TextView(this);
        clock.setText(config.isDebug() ? "Published modules loaded" : "Published host");
        root.addView(clock);

        RecyclerView list = new RecyclerView(this);
        list.setLayoutManager(new LinearLayoutManager(this));
        UiRowAdapter adapter = new UiRowAdapter();
        adapter.setToneColors(0xff16834a, 0xffc43b3b, 0xff444444, 0xff315fba);
        adapter.submitRows(java.util.Collections.singletonList(
                new UiRow("sample-row", "Maven consumer", "Published artifact", "0.1.0-SNAPSHOT",
                        "Resolved without project dependencies", UiRow.Tone.ACCENT, null)));
        list.setAdapter(adapter);
        root.addView(list, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);

        polling = new PollingController(this, new Handler(Looper.getMainLooper()));
        polling.startClock(clock);
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        polling = null; // PollingController observes this Activity's Lifecycle and cancels itself.
    }
}
