# Development workflow

The GitHub home is [newberjw/GuacAndroid](https://github.com/newberjw/GuacAndroid), maintained by one owner. The [development board](https://github.com/users/newberjw/projects/1) remains private, including after repository publication. The owner accepted 1.0.14/code 27, approved Apache-2.0 with Copyright 2026 newberjw, and authorized public distribution. The version-specific license notice accompanies the unchanged APK and tag archive. The existing source history is retained. In December 2026, an owner-authorized metadata-only rewrite replaced one historical personal author address and the necessary descendant commit IDs; file trees, messages and merge structure were preserved. Do not reintroduce pre-remediation ancestry from an old clone or recovery bundle.

## Daily work

1. Start from `main` and fetch current changes in GitHub Desktop.
2. Create a focused branch such as `fix/caret-resume` or `docs/build-guide`.
3. Make and test the change locally. Review the diff before committing; do not select unrelated or generated files.
4. Push the branch and open a pull request. Describe actual validation and unresolved limitations.
5. Review the diff and checks yourself, then merge into `main` when the change is ready. Mark an issue Done only when its acceptance criteria and required validation are satisfied. A solo maintainer does not need a second-person approval.
6. Switch Desktop back to `main` and Fetch origin / Pull origin. Keep the existing sanitized development branches. Recovery bundles and pre-remediation audit copies remain private, outside normal pushing; reconcile stale clones before pushing.

On 2 December 2026, GitHub rejected both branch-protection and ruleset queries with an upgrade-required response for this private repository. The branch/PR/checks policy is therefore an owner practice, **not an enforced merge gate**. No plan upgrade was purchased. Recheck availability before claiming protection is enabled; see [GitHub's protection availability](https://docs.github.com/en/repositories/configuring-branches-and-merges-in-your-repository/managing-protected-branches/about-protected-branches).

`main` means the current reviewed development baseline, not a promise that experimental features are finished. Use approved release tags and release notes to identify distributed versions. Do not tag old local candidates as public releases retroactively.

An unmerged candidate may contain newer application work than `main`. For an explicitly requested continuation, inspect the live branch/working tree and the latest candidate handoff before creating the next branch; preserve its ancestry and unrelated local changes. Candidate 1.0.14 preserves the 1.0.13 sign-in/layout work and 1.0.12 typing controls. See [release verification](RELEASE-VERIFICATION-1.0.14.md), [authentication](AUTHENTICATION.md), and [private/public release gates](RELEASE-CANDIDATE-PROCESS.md). A local candidate does not authorize push, merge or publication.

## Tasks

Use Issues for actionable bugs and improvements. The board has Backlog, In progress, Testing and Done. Put code awaiting emulator or phone verification in Testing; a successful build alone does not complete a usability issue. Keep unresolved experimental caret work visible instead of treating candidate version numbers as acceptance.

## Automated checks and signing

The GitHub Actions workflow builds debug and unsigned release artifacts, runs JVM/JavaScript tests, lint and artifact inspection. It runs for `main` pushes, pull requests targeting `main`, and manual dispatch. It uses read-only repository permissions and actions pinned to commit hashes. It does not upload APKs, sign production artifacts, create tags or publish releases. Inspect the actual hosted result in the Actions tab; local passes do not establish hosted-runner compatibility. Runner/SDK download failures must be distinguished from application defects.

Emulator, stock lab, upgrade and physical-phone checks remain separate and must be recorded honestly. Use GitHub-hosted runners initially; do not expose the private development PC or lab as a self-hosted runner.

Keep the production signing key and protected signing configuration on the owner's development machine. Do not add them to GitHub, repository secrets or CI artifacts. Signing and uploading an approved APK remain deliberate owner-controlled steps. Preserve `dev.guacandroid`, the existing release certificate and increasing versionCode for in-place updates.

## Repository boundary

This repository contains application source, tests, sanitized documentation, build configuration and third-party notices. The surrounding manager, runtime, emulator data, lab credentials/certificates, recovery archives, private reports, recordings and signed APK collection remain local. A private GitHub repository is not a backup location for secrets.

Do not commit local SDK paths, credentials, signing files, generated caches or desktop recordings. Git ignores the machine-local Gradle daemon configuration. For new commits, configure this checkout with the GitHub-provided noreply address shown in your account's email settings. GitHub email privacy must also remain enabled for web-created commits and merges. The verified local setting is repository-specific; do not replace it with a personal address. Check the actual attribution on new commits and merges.

Add the existing source checkout to GitHub Desktop. Keep its parent workspace outside the repository. Desktop includes Git, and GitHub CLI authenticates separately. The optional lab helpers require a local manager and runtime. See [BUILDING](BUILDING.md) for portable source checks and [SIGNING](SIGNING.md) for local production signing.

For releases, review final source/history/metadata/assets and passing CI, resolve material privacy findings, and preserve each accepted APK/tag. Maintain and verify GitHub Private Vulnerability Reporting. The owner approved licensing and accepted the specifically documented retained historical author-email exposure for the v1.0.14 public transition; this does not establish deletion of provider-retained history or approval of unrelated findings. Do not move its tag or replace its APK. See the [release process](RELEASE-CANDIDATE-PROCESS.md).
