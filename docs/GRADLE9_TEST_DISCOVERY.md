# Gradle 9: Android feature modules without unit tests

Gradle 9 makes a test task fail when test source roots are configured but no
tests are discovered. This is useful because it catches mismatched test
frameworks, missing JUnit engines, and incorrect test task configuration.

Some Android feature modules in this repository are UI/navigation shells and
currently contain no Java or Kotlin unit-test source files. Their Android
Gradle Plugin test source roots still exist as part of the conventional module
layout, so Gradle 9 can report an empty test-discovery failure even though the
module has no tests intended to run.

The `finace.android.feature` convention plugin handles this narrowly:

- It checks the module's `src` tree for Java/Kotlin files under test source
  directories (`test`, `testDebug`, `testRelease`, and similarly named
  variant test roots).
- Only when no such source file exists does it set
  `failOnNoDiscoveredTests=false` for that module's `Test` tasks.
- If any Java/Kotlin test source exists, Gradle's default strict behavior is
  retained. A misconfigured runner or undiscovered test therefore still fails
  CI.

This is not a global Gradle setting and does not suppress assertion failures,
compilation failures, or failures to discover tests in modules that actually
contain test source files. When a feature gains tests, add real JUnit tests and
the strict discovery check automatically applies.

Do not solve this by globally disabling test discovery failures or by removing
the JVM test step from CI.
