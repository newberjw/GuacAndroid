# Development workflow

The GitHub home is [newberjw/GuacAndroid](https://github.com/newberjw/GuacAndroid), private and maintained by one owner. Use the private [development board](https://github.com/users/newberjw/projects/1). Public availability and the project license are separate owner decisions. The existing source history is retained; historical development branches are not rewritten.

## Daily work

1. Start from `main` and fetch current changes in GitHub Desktop.
2. Create a focused branch such as `fix/caret-resume` or `docs/build-guide`.
3. Make and test the change locally. Review the diff before committing; do not select unrelated or generated files.
4. Push the branch and open a pull request. Describe actual validation and unresolved limitations.
5. Review the diff and checks yourself, then merge into `main` when the change is ready. Mark an issue Done only when its acceptance criteria and required validation are satisfied. A solo maintainer does not need a second-person approval.
6. Switch Desktop back to `main` and Fetch origin / Pull origin. Keep the historical branches as recovery references.

On 2 December 2026, GitHub rejected both branch-protection and ruleset queries with an upgrade-required response for this private repository. The branch/PR/checks policy is therefore an owner practice, **not an enforced merge gate**. No plan upgrade was purchased. Recheck availability before claiming protection is enabled; see [GitHub's protection availability](https://docs.github.com/en/repositories/configuring-branches-and-merges-in-your-repository/managing-protected-branches/about-protected-branches).

`main` means the current reviewed development baseline, not a promise that experimental features are finished. Use approved release tags and release notes to identify distributed versions. Do not tag old local candidates as public releases retroactively.

An unmerged candidate may contain newer application work than `main`. For an explicitly requested continuation, inspect the live branch/working tree and the latest candidate handoff before creating the next branch; preserve its ancestry and unrelated local changes. Candidate 1.0.13 continues the 1.0.12 typing controls. See the [candidate notes](SIGN-IN-LAYOUT-1.0.13.md), [authentication guide](AUTHENTICATION.md), and [phone approval/publication gates](RELEASE-CANDIDATE-PROCESS.md). A local candidate does not authorize push, merge or publication.

## Tasks

Use Issues for actionable bugs and improvements. The board has Backlog, In progress, Testing and Done. Put code awaiting emulator or phone verification in Testing; a successful build alone does not complete a usability issue. Keep unresolved experimental caret work visible instead of treating candidate version numbers as acceptance.

## Automated checks and signing

The GitHub Actions workflow builds debug and unsigned release artifacts, runs JVM/JavaScript tests, lint and artifact inspection. It runs for `main` pushes, pull requests targeting `main`, and manual dispatch. It uses read-only repository permissions and actions pinned to commit hashes. It does not upload APKs, sign production artifacts, create tags or publish releases. Inspect the actual hosted result in the Actions tab; local passes do not establish hosted-runner compatibility. Runner/SDK download failures must be distinguished from application defects.

Emulator, stock lab, upgrade and physical-phone checks remain separate and must be recorded honestly. Use GitHub-hosted runners initially; do not expose the private development PC or lab as a self-hosted runner.

Keep the production signing key and protected signing configuration on the owner's development machine. Do not add them to GitHub, repository secrets or CI artifacts. Signing and uploading an approved APK remain deliberate owner-controlled steps. Preserve `dev.guacandroid`, the existing release certificate and increasing versionCode for in-place updates.

## Repository boundary

This repository contains application source, tests, sanitized documentation, build configuration and third-party notices. The surrounding manager, runtime, emulator data, lab credentials/certificates, recovery archives, private reports, recordings and signed APK collection remain local. A private GitHub repository is not a backup location for secrets.

Do not commit local SDK paths, credentials, signing files, generated caches or desktop recordings. The pre-existing local Gradle daemon configuration is ignored and remains local. Historical authorship remains intact; future commits in this checkout use `newberjw` and `363275839+newberjw@users.noreply.github.com` via project-local Git configuration.

GitHub Desktop uses the existing `Source` checkout; do not clone over it or add its parent workspace. Desktop includes an adequate Git installation. GitHub CLI authentication is separate and uses the Windows credential store. The private migration report records installed paths and versions. The optional lab helpers depend on the surrounding local manager/runtime and are not fresh-clone CI prerequisites. See [BUILDING](BUILDING.md) for portable source checks and [SIGNING](SIGNING.md) for local production signing.

Before making the repository public, approve the license/copyright attribution, review source and history for private material, enable an appropriate private security-reporting channel, verify the build instructions and choose the first public GitHub release deliberately.
