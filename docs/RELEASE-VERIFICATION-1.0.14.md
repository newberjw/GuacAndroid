# 1.0.14 verification and owner acceptance

Version 1.0.14 / code 27 continues the 1.0.13 sign-in/layout candidate and its typing controls. It preserves `dev.guacandroid` and the original signing identity. The owner-authorized history remediation preserves every application file and the previously validated APK bytes. The owner reported completed phone verification and accepted this exact APK on 8 December 2026. The owner approved Apache-2.0 licensing and accepted the known retained historical author-email exposure before directing public distribution. The published tag and APK remain unchanged.

## Changes

- Bind the notification's Disconnect action to its exact live session. A delayed action from an earlier session can no longer disconnect a replacement session.
- Update the JVM-only JSON test dependency to its patched version. The Android runtime JSON implementation is unchanged.
- Correct release tooling for SDK paths containing spaces, include all JavaScript tests, and prevent unsigned candidate output from overwriting an existing file.
- Consolidate authentication, troubleshooting, privacy, security, installation, experimental-feature and release instructions. Keep local recovery information outside the repository.

## Completed checks

The current correction passed 36 JVM tests, 112 JavaScript tests, and release lint with zero errors (46 warnings and three hints). 18 native regression tests across 13 classes passed. Coverage includes notification identity, WebView resource/origin restrictions, gateway lifecycle, saved-password/storage handling, background sessions, typing controls, clipboard/file fixtures, audio rendering, VNC prompts, adaptive resizing and release readiness.

The notification defect was reproduced against the old implementation before the fix. A mixed input/file test initially failed because the Keys panel had not attached immediately after rotation; a bounded UI-attachment wait corrected the test synchronization, and the full test then passed. This failure was before file transfer and is not evidence of a transfer-code defect.

The unchanged 1.0.13 screen implementation retains its recorded emulator phone/tablet, font-scale and keyboard matrix. That evidence is reused only for unchanged layout code; it does not establish physical-phone or tablet acceptance. Stock-lab RDP/VNC login, saved-password reuse, passive input, application paste and bidirectional clipboard passed in a separate native test. The normal signed APK upgraded the existing 1.0.13 installation in place: original signer verified, preference bytes unchanged, and the existing encrypted credential remained readable. No uninstall, app-data clearing or phone installation was used.

## Exact artifact

- Original APK build commit: `3528a4ccb5266eaa71a7b3967f8c2221a41fdd0d`.
- Its metadata-rewritten counterpart: `7c4bbaeeac2c58dd2379ab81f39792d8c04b7f78`; the Git tree is identical. The APK was **not rebuilt** from this new commit ID.
- APK: `GuacAndroid-1.0.14-27-release.apk` (7,722,247 bytes).
- SHA-256: `6928EDF769DF0A731BEECE104E7D65D764C34859B7C17D207316770DC6CBE180`.
- Package: `dev.guacandroid`; version 1.0.14/code 27; minimum Android API 26.
- Certificate SHA-256: `C527D0EAFE4272C0E9C90903A49A8B179A83BE718CD0262F3357343A2187062F`.
- Non-debuggable production package; system certificate validation; no test CA or verification fixture packaged; ARM64, ARMv7, x86_64 and x86 included.

Subsequent verification-document updates do not change the application build inputs. Any eventual release must state this APK build commit separately from a later documentation/merge commit; it must use these exact bytes or identify and revalidate a new candidate.

## Limits and release gates

Owner-reported phone acceptance is recorded for the exact hash above. No individual phone tests beyond that statement were supplied or inferred. The owner authorized promotion of the existing v1.0.14 release without rebuilding; acceptance need not be repeated. Real Cloudflare/identity-provider acceptance and real-server file transfers remain unverified; fixture tests are labelled as such. Continuous pixel caret following remains experimental and off by default. The client uses WebSocket; no HTTP tunnel fallback is claimed.

The focused security review found no unresolved confirmed critical/high vulnerability within its documented scope. It is not an exhaustive security guarantee. The authorized rewrite removes the historical personal author address from active branch ancestry. Private recovery archives and retained GitHub commit/PR references may still contain the original object; those copies are not erased by a force push. On 9 December 2026 the owner explicitly accepted the known retained historical author-email exposure and directed public release while the provider cleanup request stays open. Removal is not claimed. Apache-2.0 / Copyright 2026 newberjw is approved; the separate version-specific grant accompanies the immutable archive and APK. GitHub Private Vulnerability Reporting must be enabled and verified immediately after the permitted public transition; its public-only availability must not be treated as a prerequisite that can be fulfilled while private.

See [security model](SECURITY-REVIEW.md), [privacy](../PRIVACY.md), [release process](RELEASE-CANDIDATE-PROCESS.md), [authentication](AUTHENTICATION.md), [troubleshooting](TROUBLESHOOTING.md), [experimental behavior](EXPERIMENTAL.md) and the [phone checklist](PHONE-CHECKLIST.md).
