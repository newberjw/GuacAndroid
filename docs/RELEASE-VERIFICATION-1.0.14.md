# 1.0.14 private candidate verification

Version 1.0.14 / code 27 continues the 1.0.13 sign-in/layout candidate and its typing controls. It preserves `dev.guacandroid` and the original signing identity. Publication is conditional on the remaining history-privacy decision; this document does not announce an available release.

## Changes

- Bind the notification's Disconnect action to its exact live session. A delayed action from an earlier session can no longer disconnect a replacement session.
- Update the JVM-only JSON test dependency to its patched version. The Android runtime JSON implementation is unchanged.
- Correct release tooling for SDK paths containing spaces, include all JavaScript tests, and prevent unsigned candidate output from overwriting an existing file.
- Consolidate authentication, troubleshooting, privacy, security, installation, experimental-feature and release instructions. Keep local recovery information outside the repository.

## Completed checks

The current correction passed 36 JVM tests, 112 JavaScript tests, and release lint with zero errors (46 warnings and three hints). Native regression coverage includes notification identity, WebView resource/origin restrictions, gateway lifecycle, saved-password/storage handling, background sessions, typing controls, clipboard/file fixtures, audio rendering, VNC prompts, adaptive resizing and release readiness.

The notification defect was reproduced against the old implementation before the fix. A mixed input/file test initially failed because the Keys panel had not attached immediately after rotation; a bounded UI-attachment wait corrected the test synchronization, and the full test then passed. This failure was before file transfer and is not evidence of a transfer-code defect.

The unchanged 1.0.13 screen implementation retains its recorded emulator phone/tablet, font-scale and keyboard matrix. That evidence is reused only for unchanged layout code; it does not establish physical-phone or tablet acceptance. Exact final artifact hashes, build commit, signed-upgrade and stock-lab results belong in the candidate's verification record and release attachments after those operations finish.

## Limits and release gates

No owner acceptance of this candidate on a phone is recorded. An eventual first private release must therefore be a prerelease. Real Cloudflare/identity-provider acceptance and real-server file transfers remain unverified; fixture tests are labelled as such. Continuous pixel caret following remains experimental and off by default. The client uses WebSocket; no HTTP tunnel fallback is claimed.

The focused security review found no unresolved confirmed critical/high vulnerability within its documented scope. It is not an exhaustive security guarantee. Historical author metadata still requires an explicit private-retention decision or separately authorized remediation before publication. Repository visibility, licensing and public vulnerability reporting remain separate gates before any public distribution.

See [security model](SECURITY-REVIEW.md), [privacy](../PRIVACY.md), [release process](RELEASE-CANDIDATE-PROCESS.md), [authentication](AUTHENTICATION.md), [troubleshooting](TROUBLESHOOTING.md), [experimental behavior](EXPERIMENTAL.md) and the [phone checklist](PHONE-CHECKLIST.md).
