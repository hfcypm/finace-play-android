package com.finaceplay.android.buildlogic;

import com.android.build.api.dsl.LibraryExtension;
import org.gradle.api.Plugin;
import org.gradle.api.Project;

public class AndroidLibraryViewBindingConventionPlugin implements Plugin<Project> {
    @Override
    public void apply(Project target) {
        target.getPluginManager().apply("finace.android.library");
        target.getExtensions().configure(LibraryExtension.class, ext -> {
            ext.getBuildFeatures().setViewBinding(true);
        });
    }
}
