package io.finaceplay.sample.publishedhost;

import androidx.activity.ComponentActivity;

import io.navcore.router.facade.annotation.Route;

/** A tiny destination used to prove annotation processing in an external Maven consumer. */
@Route(path = "/published/host", name = "Published host smoke route")
public final class PublishedSampleRouteActivity extends ComponentActivity {
}
