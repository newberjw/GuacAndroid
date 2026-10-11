# VNC input follow-up — 2026-10-10

Local 1.0.3/code 14 candidate, not published. Code 13 diagnostic checkpoint and code 12 initialization fix remain recoverable.

## Evidence and root cause

The owner confirmed that the laptop's live desktop renders after its VNC password prompt, but trackpad control fails while the same password permits control in the ordinary browser client.

On diagnostic code 13, a live snapshot showed 232 touch movements forwarded with zero blocked events, 241 native mouse packets, positive 1920 × 1200 geometry and all readiness flags true. The input surface covered the viewport. Long pointer-only gestures left the cursor at the upper-left corner. This rules out the tested input-readiness gate and a missing touch surface; it does not prove remote application control.

A deterministic reproduction identifies a coordinate defect. Apache 1.6.0 Touchpad calculates acceleration using whole-millisecond elapsed time. A stationary move in the touchstart millisecond produces `0/0`; an axis-only zero-duration move can produce `0*Infinity`. Our wrapper retained the resulting non-finite pointer, poisoning later relative movement. Apache's position constructor subsequently converts NaN coordinates to zero, matching the stuck upper-left cursor.

The wrapper now rejects non-finite movement before storing it, restores the official helper to the last valid position, and allows later valid movement to recover. Button press/release uses the last valid position so a release is not lost. The bundled Apache library, renderer and protocol implementation are unchanged. Existing scroll, pinch, right-click and cursor-speed paths remain in place.

This is a confirmed client defect, with before/after test evidence. The owner subsequently tested code 14: the desktop renders, but pointer movement is still frozen. The finite-coordinate correction is valid regression protection, but it did not resolve the live issue.

Official source: [Apache 1.6.0 Mouse.js](https://github.com/apache/guacamole-client/blob/1.6.0/guacamole-common-js/src/main/webapp/modules/Mouse.js).

## Diagnostic privacy

Explicit Copy Diagnostics reports event counts, readiness flags, input mode, input-plane dimensions, invalid-coordinate count and a finite-pointer boolean. It excludes pointer positions, key values, typed text, protocol payloads, passwords and tokens. The native observer never consumes input. PointerProbeTest is a development-only helper that sends long pointer movements without clicks or keys and records cursor rectangle metadata; it is excluded from the normal regression runner.

## Validation

- PASS: signed release build, 27 JVM tests, all 49 JavaScript tests; lint 0 errors and 37 existing warnings.
- PASS: same-millisecond regression fails on the old wrapper and passes with the guard.
- PASS: InvalidPointerTest reproduces failure in the actual emulator WebView on code 13 and passes on code 14. Dummy credentials and an isolated verification package are used.
- PASS: code 14 VncChallengeTest and TrackpadGestureTest, including password challenge ordering, post-challenge pointer/key input, portrait/landscape pinch, scroll, right-click and coordinate mapping.
- PASS: original certificate, package identity, increased versionCode and four phone/emulator ABIs.
- PASS: normal code 13 upgraded to code 14 with install -r, without uninstalling. The existing encrypted account password automatically signed in and existing profiles/connections returned. The separate VNC password was requested again as intended.
- PRIOR EVIDENCE: the original code 12 upgrade preserved full profile/preference/encrypted-password maps and decrypted a dummy saved password using the existing key. This full storage comparison was not repeated for code 14.
- PRIOR LIMITATION: diagnostic code 13 background tests retained the same client/tunnel across Home, app switching, notification shade, screen off, 65 seconds in background, Activity recreation and task removal, but the complete suite failed at its final Disconnect and exit UI lookup. It is not reported as a full pass. Earlier fixture expiry/timing failures are retained in local logs.
- FAIL: live laptop pointer movement on code 14. After 232 move events, diagnostics show zero invalid coordinates, zero blocked events and a finite pointer. Cursor rectangle metadata remains unchanged across three long pointer-only gestures. No arbitrary desktop clicking or typing was performed.
- NOT TESTED: physical-phone VNC control, other VNC implementations and other Android versions with this correction.

## Phone check

Install the signed code 14 APK over the normal app without uninstalling. Confirm saved account sign-in and preferences remain. Open the VNC connection, enter its remote password, and check repeated pointer movement, tap, right-click, scrolling and pinch in a harmless target. Confirm disconnect returns to Connections and reopening works. No server changes are required.

## Continued live investigation — 2026-10-11

The code 14 failure is independently reproduced in the emulator. A healthy-looking transport and nonzero forwarded-event count do not establish that useful movement is being sent. No remaining root cause is claimed yet.

Diagnostic revision `1.0.3-input-trace`/code 15 counts changes in calculated pointer coordinates, immediate client cursor updates, incoming server mouse instructions and matches with the last local pointer. Native diagnostics additionally count mouse messages accepted by the existing WebSocket send queue. Queue acceptance is not proof of receipt or remote OS input. The observer delegates every instruction to Apache's original handler; it changes no protocol payload or input policy. Only counts/booleans are exposed, never coordinates, raw traffic or secrets.

The release build, 27 JVM tests, 50 JavaScript tests and lint (0 errors / 37 existing warnings) pass. Live tracing requires the remote password again after installation. Do not distribute this diagnostic revision as a finished control fix. Code 14 remains a recoverable checkpoint.

Diagnostic code 15 also passes InvalidPointerTest, VncChallengeTest and TrackpadGestureTest in the existing emulator. It upgraded normal code 14 in place with the original certificate; saved account sign-in returned to Connections. It is installed at the live VNC password prompt. Live counter inspection is blocked until the owner submits the remote password again.
