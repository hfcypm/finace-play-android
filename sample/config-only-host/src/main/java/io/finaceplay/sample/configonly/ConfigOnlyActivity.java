package io.finaceplay.sample.configonly;

import android.app.Activity;
import android.os.Bundle;
import android.widget.TextView;

import com.finaceplay.android.core.config.FrameworkConfig;

/**
 * A deliberately tiny external host that adopts exactly one Framework artifact.
 *
 * <p>The Activity, Android lifecycle, UI, logging adapter and time policy remain
 * owned by this host. No Framework Android runtime or UI module is required.
 */
public final class ConfigOnlyActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        FrameworkConfig config = FrameworkConfig.builder()
                .debug(BuildConfig.DEBUG)
                .logger((level, tag, message, error) ->
                        android.util.Log.println(
                                level == FrameworkConfig.LogLevel.ERROR ? android.util.Log.ERROR
                                        : level == FrameworkConfig.LogLevel.WARN ? android.util.Log.WARN
                                        : level == FrameworkConfig.LogLevel.INFO ? android.util.Log.INFO
                                        : android.util.Log.DEBUG,
                                tag,
                                message))
                .timeSource(System::currentTimeMillis)
                .build();

        TextView content = new TextView(this);
        int padding = (int) (20 * getResources().getDisplayMetrics().density);
        content.setPadding(padding, padding, padding, padding);
        content.setText("One-module Framework consumer\n"
                + "Resolved artifact: core-config only\n"
                + "Debug: " + config.isDebug() + "\n"
                + "Host owns Activity, UI, logger and clock.");
        setContentView(content);
    }
}
