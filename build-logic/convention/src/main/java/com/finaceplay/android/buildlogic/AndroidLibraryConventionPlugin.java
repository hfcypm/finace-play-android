package com.finaceplay.android.buildlogic;

import com.android.build.api.dsl.LibraryExtension;
import org.gradle.api.Plugin;
import org.gradle.api.Project;
import org.gradle.api.artifacts.VersionCatalog;
import org.gradle.api.tasks.testing.Test;

public class AndroidLibraryConventionPlugin implements Plugin<Project> {
    @Override
    public void apply(Project target) {
        target.getPluginManager().apply("com.android.library");

        target.getExtensions().configure(LibraryExtension.class, ext -> {
            JavaAndroid.configureJavaAndroid(target, ext);
            ext.getTestOptions().setTargetSdk(AndroidBuildConfig.TARGET_SDK);
            ext.getLint().setTargetSdk(AndroidBuildConfig.TARGET_SDK);
            ext.getDefaultConfig().setTestInstrumentationRunner("androidx.test.runner.AndroidJUnitRunner");
            if (target.file("consumer-rules.pro").exists()) {
                ext.getDefaultConfig().consumerProguardFiles("consumer-rules.pro");
            }
            ext.getTestOptions().setAnimationsDisabled(true);
            JavaAndroid.configureUnitTests(target, ext.getTestOptions().getUnitTests());
        });

        // Gradle 9 fails a Test task when configured test source roots exist but
        // no tests are discovered. Apply this guard to every Android library,
        // not only feature modules. Empty test suites are permitted only when
        // the module has no Java/Kotlin test source files; modules that do have
        // test sources retain Gradle's strict discovery check.
        var testSources = target.fileTree("src").matching(patterns -> {
            patterns.include("**/test*/**/*.java");
            patterns.include("**/test*/**/*.kt");
        });
        target.getTasks().withType(Test.class).configureEach(test -> {
            if (testSources.isEmpty()) {
                test.getFailOnNoDiscoveredTests().set(false);
            }
        });

        VersionCatalog libs = ProjectExtensions.libs(target);
        target.getDependencies().add("testImplementation", libs.findLibrary("junit4").orElseThrow());
    }
}
