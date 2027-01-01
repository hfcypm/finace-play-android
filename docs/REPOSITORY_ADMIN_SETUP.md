# Repository administrator setup

These controls require repository administration permissions and are intentionally not represented as completed by a code change.

## 1. Main branch protection / ruleset

Create a ruleset targeting the `main` branch with:

- Require a pull request before merging.
- Require at least one approval (owner may choose a stricter count).
- Dismiss stale approvals when new commits are pushed.
- Require conversation resolution.
- Require status checks before merging.
- Require branches to be up to date before merging.
- Block force pushes and branch deletion.
- Do not allow bypass for routine bot or maintainer pushes unless the owner has a documented emergency policy.

Select the current required checks from a successful PR run. At minimum require the Android CI job `Assemble Debug, Unit Tests & Lint` and the OSV vulnerability scan job. If Dependency Graph is enabled, also require `Review dependency vulnerabilities`. Do not require a check name until GitHub has observed it on the target branch.

## 2. GitHub Dependency Graph and alerts

In repository Settings → Security → Code security and analysis:

1. Enable Dependency graph.
2. Enable Dependabot alerts.
3. Optionally enable Dependabot security updates after reviewing its PR behavior.
4. Add repository Actions variable `ENABLE_GITHUB_DEPENDENCY_GRAPH=true`.

The native Dependency Review and Gradle Dependency Submission workflows are guarded by this variable. OSV scanning is separate and continues to run without it.

## 3. Remote Maven publication

Only after the owner has selected and committed the root LICENSE:

- Set Actions variables `FRAMEWORK_LICENSE_NAME` and `FRAMEWORK_LICENSE_URL` to match that license.
- Set Actions secrets `FRAMEWORK_MAVEN_URL`, `FRAMEWORK_MAVEN_USERNAME`, and `FRAMEWORK_MAVEN_PASSWORD`.
- Verify the repository supports immutable version coordinates and that credentials are scoped to the required publish permission only.

Never commit publishing credentials or add them to a local properties file that could be checked in.

## 4. Physical device evidence

Run the steps in [ANDROID_DEVICE_ACCEPTANCE.md](ANDROID_DEVICE_ACCEPTANCE.md) on the exact commit and Framework version being released. The release workflow validates that an HTTPS evidence URL is supplied; a human must review the evidence and confirm device, API level, commit and version match the candidate.
