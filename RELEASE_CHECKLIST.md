# Maintenance 1.0.1 — stop before publication

- [x] Preserve owner-identified 1.0.0 baseline in the original checkout/APK and a recoverable Git checkpoint.
- [x] Keep package and original certificate; raise versionCode 9 to 10.
- [x] Build release, run unit/JavaScript/lint/emulator checks and verify the actual in-place upgrade.
- [x] Document optional encrypted passwords, automatic-login behavior, and limitations.
- [x] Prepare draft release notes and the signed patch APK without publishing.
- [ ] Owner tests the phone update, existing data, loading overlay, password saving/forgetting and explicit logout.
- [ ] Owner authorizes publication and identifies the existing remote/release destination if not configured locally.

See [maintenance results](docs/MAINTENANCE-1.0.1.md). Existing license/attribution files remain unchanged. The local checkout has no Git remote; old preparation notes below are historical, not evidence that the owner has not released the app elsewhere.

---

# Initial release gate — not authorized for publication

- [ ] Owner approves version 1.0.0 / monotonically increasing versionCode 9 and future `v1.0.0` tag. No release tag exists yet.
- [ ] Owner approves repository name/owner and canonical HTTPS URL; set `-PprojectUrl=https://github.com/OWNER/REPOSITORY` for the final build.
- [ ] Owner approves Apache-2.0, original-code provenance and copyright/author identity; replace pending LICENSE with the approved proposed text and finalize NOTICE. Do not publish a pending license.
- [ ] Owner approves a permanent signing identity, secure offline key backup, password handling and recovery responsibilities. No permanent key was generated during preparation.
- [ ] Enable/test GitHub private vulnerability reporting; verify SECURITY.md and issue templates.
- [ ] Run local build, tests, lint and APK/source privacy checks; inspect final signed APK permissions, certificate, version, assets and HTTPS policy.
- [ ] Complete phone checklist and live Guacamole authentication/desktop tests. Record server versions and policies without private identifiers.
- [ ] Review known live-audio and device-rendering limitations. Do not promise unverified coverage.
- [ ] Confirm clean public history, neutral metadata, no private reports or keys, and approved third-party notices.
- [ ] Verify the clean checkout CI workflow on GitHub after separately authorizing repository creation; CI has not run remotely during local preparation.
- [ ] Rebuild with approved metadata, sign, calculate final hashes and repeat signed-APK smoke tests.
- [ ] Explicit owner approval to create the public repository, push source, tag and upload artifacts. Preparation is not permission to publish.

GitHub About proposal: **Unofficial Android client for Apache Guacamole with touch-friendly remote desktop controls.**
