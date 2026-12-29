package io.finaceplay.sample.host;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.ComponentActivity;
import androidx.annotation.Nullable;

import com.finaceplay.android.core.config.FrameworkConfig;
import com.finaceplay.android.core.runtime.PollingController;
import com.finaceplay.android.core.uikit.SparklineView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Minimal host proving framework adoption without finance business dependencies. */
public final class SampleHostActivity extends ComponentActivity {
    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        FrameworkConfig config = FrameworkConfig.builder()
                .debug(BuildConfig.DEBUG)
                .logger((level, tag, message, error) -> {
                    String text = message == null ? "" : message;
                    switch (level) {
                        case DEBUG: Log.d(tag, text, error); break;
                        case INFO: Log.i(tag, text, error); break;
                        case WARN: Log.w(tag, text, error); break;
                        case ERROR: Log.e(tag, text, error); break;
                    }
                })
                .timeSource(System::currentTimeMillis)
                .build();

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setGravity(Gravity.CENTER);
        int padding = (int) (24 * getResources().getDisplayMetrics().density);
        content.setPadding(padding, padding, padding, padding);

        TextView title = new TextView(this);
        title.setText("Framework Sample Host");
        title.setTextSize(22);
        content.addView(title);

        TextView status = new TextView(this);
        status.setText(config.isDebug()
                ? "FrameworkConfig initialized · Debug"
                : "FrameworkConfig initialized · Release");
        status.setPadding(0, padding, 0, padding / 2);
        content.addView(status);

        TextView clock = new TextView(this);
        clock.setTextSize(18);
        content.addView(clock);

        SparklineView sparkline = new SparklineView(this);
        sparkline.setContentDescription("Sample framework sparkline");
        sparkline.setValues(java.util.Arrays.asList(2d, 3d, 2.5d, 4d, 3.6d, 5d));
        content.addView(sparkline, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, padding * 4));
        setContentView(content);

        PollingController polling = new PollingController(
                this,
                new Handler(Looper.getMainLooper()),
                (key, requestedMs, nowMs) -> requestedMs,
                ignored -> new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
                        .format(new Date(config.timeSource().nowMillis()))
        );
        polling.startClock(clock);
        polling.start(() -> config.logger().log(
                FrameworkConfig.LogLevel.INFO,
                "SampleHost",
                "Lifecycle-aware sample task executed",
                null
        ), 5_000L, "sample-heartbeat");
    }
}
