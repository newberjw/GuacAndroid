# GuacAndroid 1.0.1 maintenance validation

Prepared locally on 2026-10-10. **Unpublished; awaiting owner phone acceptance.**

## Baseline and upgrade

The owner identified the normal signed 1.0.0 APK made in this project as the installed release. Source baseline: `89c1aea3475eb1e2a00369bbac5a849b31c46e60`. The original checkout and APK remain unchanged; a Git bundle preserves the baseline. Work is isolated on `maintenance/1.0.1`. This local public-source checkout has no Git remote or release tag, so no external GitHub history was independently verified or changed.

Package remains `dev.guacandroid`; version advances from 1.0.0/code 9 to **1.0.1/code 10**. Both are non-debuggable release builds, signed by the same existing certificate:

`c527d0eafe4272c0e9c90903a49a8b179a83be718cd0262f3357343a2187062f`

That is the legacy development certificate used by the owner's original normal APK. No new signing key was generated, and no debug variant was substituted. The existing key was neither replaced nor included in the handoff. Signing-policy changes remain outside this patch.

**PASS — actual upgrade:** installed the exact old signed APK with `install -r`, configured a synthetic profile and representative control/display settings, then installed the new signed APK with `install -r`. Android accepted the update. Compared the complete `servers`, `session-controls`, and `desktop-display` preference maps, including existing profiles, usernames, selected profile, and all settings; they matched. The new password store was empty, so existing users did not opt in automatically. No uninstall, data clearing, package change, or database replacement occurred. The synthetic profile and display record were removed afterward; existing profiles remained.

The emulator was intentionally left with representative test control values (pointer speed 1.75, system bars visible, corner 2). An initial test-harness snapshot path used the instrumentation package's directory, which is inaccessible from the target process; it was corrected to the target's no-backup directory, with rollback written before setup mutations. The completed upgrade comparison then passed. The private comparison snapshot stayed on the emulator and was deleted after verification. No phone data was accessed.

## Two functional changes

1. **Connection progress:** the old implementation announced readiness only on Guacamole's CONNECTED state transition. Submitting remote credentials subsequently changed the UI back to waiting. Guacamole can already be CONNECTED at that point and does not repeat that transition when rendering resumes. The overlay therefore had no reliable dismissal event. Readiness now requires protocol connection plus a synchronized, flushed display with positive dimensions. Required credentials suspend readiness; submission waits for the next completed frame. No remote OS login-completion event is assumed. A 45-second renderer readiness timeout (50-second native startup watchdog) reports failure and closes the attempt; neither timer fabricates success. Disposed controllers, old reconnect attempts, and stale frame callbacks cannot update the current session. Successful readiness removes the actual Compose overlay.
2. **Optional saved password:** the existing login screen adds an unchecked-by-default option. Successful authentication can save a password with Android Keystore AES-256-GCM, a fresh provider IV, and authenticated binding to profile ID, normalized full URL, and exact username. Ciphertext is in a separate app-private preference file. Encryption/decryption run off the UI thread. Existing profile/settings stores are retained. Invalid saved credentials or additional requirements pause automatic use; network failure retains them. Explicit logout retains the password but clears the automatic-start selection; selecting a profile explicitly can sign in again. Forget, unchecking, profile deletion, or address/username changes remove the stored password. Missing keys and tampered ciphertext require re-entry, with no plaintext fallback. Account tokens remain memory-only.

Legacy backup rules and Android 12+ cloud/device-transfer rules already exclude all app data, including the new private credential store. Password entry retains screenshot/recents protection. No credentials are added to logs, diagnostics, source, APK assets, or test evidence. Mutable cleartext buffers are wiped; managed HTTP password strings necessarily exist briefly in memory and cannot be guaranteed immediate erasure. Hardware key backing depends on the device.

## Validation

Existing AndroidStack SDK 37/build tools 37.0.0, JBR 25, pinned Gradle 9.6.0/AGP 9.4.1 and the existing API 37 x86_64 emulator were reused. No SDK/AVD recreation, virtualization change, or Guacamole service change.

| Check | Result / evidence scope |
| --- | --- |
| Signed release build and install | PASS; original package/certificate, versionCode increased |
| Release Kotlin unit tests | PASS: 27 tests, no failures/errors; same 27 also pass in releaseCheck |
| JavaScript regressions | PASS: 38 tests, including readiness after credential submission, delayed/zero-size frames, timeout, failure, stale callbacks and network recovery |
| Android lint (release) | PASS: 0 errors; 31 warnings retained, not suppressed |
| APK structure | PASS: non-debuggable, not test-only, HTTPS/WSS, no test CA, ARM64/ARMv7/x86/x86_64 |
| Password encryption | PASS on emulator: fresh IVs, non-exportable key, no plaintext record, destination/user/profile isolation, late-save guard, missing-key and tamper handling |
| Login and password UI | PASS: checkbox off initially and toggles, secure window flag, save only after success, automatic login, failed password, unavailable network, additional credential requirements, retry suppression, Forget, edit/delete binding |
| Real process restarts | PASS: two force-stop/relaunch cycles automatically reach synthetic Connections; explicit logout plus restart remains on profiles |
| Loading regression | PASS: actual WebView/Apache client, three connection/credential/disconnect cycles, explicit reconnect, old callback rejection, cancel disconnect and authenticated return to Connections |
| Existing regressions | PASS: Cloudflare protected storage, window/session lifecycle, viewport/IME/controls geometry, trackpad gestures, recording/session-navigation regressions, release UI and rendering/audio fixture tests (10 emulator suites total) |
| Real server / physical phone | NOT TESTED in this patch; no real account credentials were obtained or server services modified |
| Other Android versions / hardware Keystore | NOT TESTED; lost-key test deletes a test alias and separately tampers ciphertext, not a physical-device lock/biometric change |
| HTTP tunnel fallback | NOT IMPLEMENTED in the existing app; WebSocket only, unchanged |

Synthetic remote tests use the existing separate non-debuggable `releaseCheck` package and a bounded local TLS protocol fixture. They test the real bundled Apache 1.6.0 renderer and client paths, but are not a new stock-server compatibility certification. The actual upgrade test uses the normal production package and original signing certificate. No fixture credential or CA is included in the distribution APK.

## Repeatable verification

Use the existing AndroidStack environment bootstrap locally, then the checked-in wrapper. Release signing variables are supplied only in the private process environment using the existing key (see SIGNING.md). Run:

```powershell
.\gradlew.bat --no-daemon -PtestBuildType=release assembleRelease assembleReleaseAndroidTest testReleaseUnitTest lintRelease
node --test tests/input.test.cjs tests/viewport.test.cjs tests/audio.test.cjs tests/progress.test.cjs
```

For the separate TLS fixture and `Test-Emulator.ps1`, follow BUILDING.md. Maintenance classes are PasswordStorageTest, MaintenanceLoginTest and MaintenanceOverlayTest. RestartPasswordTest uses `-e maintenancePhase seed` / `cleanup`, with actual force-stop/launch operations in between. UpgradePathTest runs against the normal signed old/new APKs with `maintenancePhase` seed / verify / restore; it never clears app storage. Use only an authorized test emulator and the same signing certificate. Do not install the old APK over a newer installed app or use downgrade/uninstall to make the test pass.

## Owner phone acceptance before publication

1. Open the signed 1.0.1 APK and choose Update. Do not uninstall or clear storage. Confirm version, existing profiles, remembered usernames and display settings.
2. Connect, provide remote credentials if required, and confirm the loading card disappears when the desktop is ready. Repeat disconnect/reconnect; Disconnect must return to authenticated Connections.
3. Opt into Remember password, sign in successfully, force-close and reopen: reach Connections after any genuinely required Cloudflare approval. Log out: remain logged out, including after reopening. Explicitly choosing the profile can sign in again.
4. Use Forget (or uncheck), reopen and confirm a password is needed. Check network failure does not erase an otherwise valid saved password. Avoid deliberately provoking account lockout on a production identity provider.

No source push, GitHub release, tag publication, server modification, or automatic phone installation was performed.

## Primary implementation references

- [Apache Guacamole 1.6.0 Client events](https://guacamole.apache.org/doc/1.6.0/guacamole-common-js/Guacamole.Client.html), plus the unchanged bundled/tagged Client.js sync/display.flush implementation.
- [Android Keystore](https://developer.android.com/privacy-and-security/keystore).
- [Android backup and transfer rules](https://developer.android.com/identity/data/autobackup).
