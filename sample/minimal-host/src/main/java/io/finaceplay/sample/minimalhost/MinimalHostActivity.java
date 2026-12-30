package io.finaceplay.sample.minimalhost;

import android.app.Activity;
import android.os.Bundle;
import android.widget.TextView;

import com.finaceplay.android.core.config.FrameworkConfig;
import com.finaceplay.android.core.network.core.NetworkRequest;
import com.finaceplay.android.core.network.core.NetworkTransport;
import com.finaceplay.android.core.kernel.state.DataState;
import com.finaceplay.android.core.store.DataStore;

/**
 * Minimal external host proving that Framework adoption does not require the
 * sample app's AndroidX Activity, RecyclerView, NavCore, OkHttp or Runtime stack.
 *
 * <p>The host owns its Application/UI composition, transport implementation,
 * data failure representation, clock, executors and diagnostics policy.
 */
public final class MinimalHostActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        FrameworkConfig config = FrameworkConfig.builder()
                .debug(BuildConfig.DEBUG)
                .logger((level, tag, message, error) -> android.util.Log.println(
                        level == FrameworkConfig.LogLevel.ERROR ? android.util.Log.ERROR
                                : level == FrameworkConfig.LogLevel.WARN ? android.util.Log.WARN
                                : level == FrameworkConfig.LogLevel.INFO ? android.util.Log.INFO
                                : android.util.Log.DEBUG,
                        tag, message))
                .build();

        // The host chooses and owns its HTTP implementation. This sample uses
        // the platform HttpURLConnection adapter rather than the optional OkHttp module.
        NetworkTransport transport = new UrlConnectionTransport();
        NetworkRequest requestShape = NetworkRequest.builder("GET", "https://example.invalid/status")
                .header("Accept", "application/json")
                .timeoutMillis(5_000L)
                .build();

        // This host uses String as its own error type. The store does not know
        // Finance ApiError, LiveState, retry policy or any product message.
        DataStore<String, String, String> store = new DataStore<>(
                Runnable::run,
                Runnable::run,
                DataStore.TimeSource.system(),
                32,
                Throwable::getMessage,
                DataStore.Diagnostics.noop());
        final String[] storeState = {"not loaded"};
        store.load("welcome", "host fallback", 60_000L,
                () -> "host-owned store value",
                false,
                state -> storeState[0] = state.status + ": " + state.data);

        TextView content = new TextView(this);
        int padding = (int) (20 * getResources().getDisplayMetrics().density);
        content.setPadding(padding, padding, padding, padding);
        content.setText("Minimal Framework consumer\n"
                + "FrameworkConfig: " + (config.isDebug() ? "debug" : "release") + "\n"
                + "Transport: host-owned HttpURLConnection\n"
                + "Request contract: " + requestShape.method() + " " + requestShape.url() + "\n"
                + "Neutral DataStore: " + storeState[0] + "\n"
                + "Optional modules: NavCore / OkHttp / UIKit / Runtime not installed");
        setContentView(content);
    }
}
