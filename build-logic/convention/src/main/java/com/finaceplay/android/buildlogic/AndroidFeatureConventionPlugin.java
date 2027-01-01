package com.finaceplay.android.buildlogic;

import java.util.Map;

import com.android.build.api.dsl.LibraryExtension;
import org.gradle.api.Plugin;
import org.gradle.api.Project;
import org.gradle.api.artifacts.VersionCatalog;
import org.gradle.api.tasks.testing.Test;

/**
 * Feature modules (mirror of android-play-java {@code playhm.android.feature}):
 * features depend on the declared core surface only — never on other features
 * or on network implementations. Cross-feature navigation goes through the
 * {@code FinanceNavigator} interface in core:ui, wired up by :app.
 */
public class AndroidFeatureConventionPlugin implements Plugin<Project> {
    @Override
    public void apply(Project target) {
        target.getPluginManager().apply("finace.android.library.viewbinding");

        var deps = target.getDependencies();
        deps.add("api", deps.project(Map.of("path", ":core:common")));
        deps.add("api", deps.project(Map.of("path", ":core:model")));
        deps.add("implementation", deps.project(Map.of("path", ":core:data")));
        deps.add("implementation", deps.project(Map.of("path", ":core:datastore")));
        deps.add("api", deps.project(Map.of("path", ":core:designsystem")));
        deps.add("api", deps.project(Map.of("path", ":core:ui")));

        VersionCatalog libs = ProjectExtensions.libs(target);
        String[] implLibs = {
            "androidx.core",
            "androidx.appcompat",
            "androidx.activity",
            "androidx.fragment",
            "androidx.lifecycle.runtime",
            "androidx.lifecycle.viewmodel",
            "androidx.lifecycle.livedata",
            "androidx.recyclerview",
            "androidx.swiperefreshlayout",
            "google.material",
            "gson",
            "jsoup",
        };
        for (String alias : implLibs) {
            deps.add("implementation", libs.findLibrary(alias).orElseThrow());
        }

        deps.add("testImplementation", libs.findLibrary("junit4").orElseThrow());

        // Gradle 9 fails a Test task when its configured test source roots exist
        // but no tests are discovered. Some feature modules intentionally have
        // no unit-test source files yet. Permit an empty suite only in that case;
        // as soon as a Java/Kotlin test source is added, Gradle's default
        // failOnNoDiscoveredTests=true remains in force and catches bad runners,
        // naming, or test-framework configuration.
        var testSources = target.fileTree("src").matching(patterns -> {
            patterns.include("**/test*/**/*.java");
            patterns.include("**/test*/**/*.kt");
        });
        target.getTasks().withType(Test.class).configureEach(test -> {
            if (testSources.isEmpty()) {
                test.getFailOnNoDiscoveredTests().set(false);
            }
        });

        // Vendored NavCore compiler (source-level integration): every feature module
        // runs the route processor; module name = project name feeds the generated
        // NavCore$$Root$$<module> class registered in LogisticsCenter.loadRouterMap().
        deps.add("annotationProcessor", deps.project(Map.of("path", ":core:router-compiler")));
        target.getExtensions().configure(LibraryExtension.class, ext ->
            ext.getDefaultConfig().getJavaCompileOptions().getAnnotationProcessorOptions().getArguments()
                .put("NAVCORE_MODULE_NAME", target.getName()));
    }
}
