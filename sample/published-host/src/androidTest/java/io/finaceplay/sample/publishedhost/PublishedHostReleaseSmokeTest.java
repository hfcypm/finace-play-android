package io.finaceplay.sample.publishedhost;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.lifecycle.Lifecycle;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;

/**
 * Runs against the minified Release APK to prove the published NavCore consumer
 * rules retain generated route roots and to exercise real Android lifecycle changes.
 */
@RunWith(AndroidJUnit4.class)
public final class PublishedHostReleaseSmokeTest {

    @Test
    public void minifiedReleaseLaunchesAndRetainsGeneratedRoute() {
        try (ActivityScenario<PublishedHostActivity> scenario =
                     ActivityScenario.launch(PublishedHostActivity.class)) {
            scenario.onActivity(activity -> {
                ViewGroup content = activity.findViewById(android.R.id.content);
                assertNotNull("Activity content root must exist", content);
                LinearLayout root = (LinearLayout) content.getChildAt(0);
                TextView status = (TextView) root.getChildAt(0);
                assertTrue("Generated NavCore route must survive R8",
                        status.getText().toString().contains("NavCore route verified"));
            });

            // Drive the real Activity through stop/start so the lifecycle-aware
            // scheduler is attached to a real Android LifecycleOwner.
            scenario.moveToState(Lifecycle.State.CREATED);
            scenario.moveToState(Lifecycle.State.RESUMED);
            scenario.onActivity(activity ->
                    assertNotNull("Activity must remain usable after lifecycle restart",
                            activity.findViewById(android.R.id.content)));
        }
    }
}
