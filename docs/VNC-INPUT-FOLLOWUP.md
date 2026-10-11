# VNC pointer investigation — final findings, 2026-10-11

Final local candidate: **1.0.3/code 16**, not published. Package `dev.guacandroid`, original certificate and app data retained.

## Live result

The owner confirmed that holding the PC mouse button and dragging in the Android emulator moves the live laptop pointer. That simulates a finger swipe in Trackpad mode. Merely hovering the PC mouse had been mistaken for touch movement. Phone users should swipe with a finger. No extra gesture handler or change to scrolling/right-click is needed for this finding.

The live code 15 probe showed 234 changed pointer positions, 234 matching immediate Apache cursor updates and all 247 mouse packets accepted by the native socket. No input was blocked, no coordinates were invalid, and no server mouse instructions reset the cursor. The same tunnel stayed connected. Socket acceptance alone does not prove remote OS input; the owner's visible pointer confirmation supplies the live evidence.

Accessibility image bounds remained unchanged during automated probes. Those bounds were not reliable evidence that the visible cursor was frozen. Earlier code 14/15 failure interpretations based on those bounds or PC mouse hovering are superseded. The owner did not separately repeat the drag test on code 14.

## Independently corrected defect

Apache 1.6.0 Touchpad calculates acceleration using whole-millisecond elapsed time. A stationary first move in the touchstart millisecond can produce `0/0`; axis-only movement can produce `0*Infinity`. Our wrapper retained the non-finite position, poisoning later movement. Apache's position constructor then converts NaN to zero.

The app wrapper now rejects invalid movement before retaining it, restores the helper to the last valid position and lets subsequent valid movement recover. Button press/release uses that valid position so release is not lost. The official bundle is unchanged. This is a separately proven regression fix, not an established cause of the owner's apparent freeze.

Reference: [Apache 1.6.0 Mouse.js](https://github.com/apache/guacamole-client/blob/1.6.0/guacamole-common-js/src/main/webapp/modules/Mouse.js).

## Diagnostic privacy

Copy Diagnostics exposes event counts, readiness flags, geometry, invalid-coordinate count, pointer/cursor agreement and socket-acceptance counts. It never exports pointer coordinates, key values, typed text, raw protocol traffic, passwords or tokens. The observer delegates all instructions to Apache's original handler. PointerProbeTest is a development-only, button-free helper, excluded from the normal runner; its accessibility bounds must not be used as proof of visible movement.

## Validation

- PASS: old build fails the deterministic same-millisecond regression; corrected code passes both JavaScript and real emulator WebView tests.
- PASS: 50 JavaScript tests, 27 JVM tests, lint 0 errors / 37 existing warnings.
- PASS: code 15 InvalidPointerTest, VncChallengeTest and TrackpadGestureTest, covering challenge ordering, post-challenge input, recovery, portrait/landscape pinch, scrolling, right-click and coordinate mapping with dummy credentials.
- PASS: normal code 13 → 14 → 15 upgrades without uninstalling; saved account sign-in and existing profiles returned. The original code 12 storage-upgrade test also compared complete profile/preference/encrypted-password maps and decrypted a dummy password using its existing key. That full map comparison was not repeated for each diagnostic version.
- PASS: real laptop password challenge, visible desktop and trackpad movement on code 15, confirmed by the owner. The retained tunnel stayed connected during the pointer investigation.
- PASS: final normal-label code 16 release build, unit tests, lint, package/signature verification. Its implementation is unchanged from tested code 15 except version metadata. The connected code 15 emulator session is intentionally left running; reinstalling solely for its label would require another remote password.
- PRIOR LIMITATION: the code 13 background suite retained the same tunnel across Home, app switching, shade, screen off, 65 seconds background, Activity recreation and task removal, but its final Disconnect and exit UI lookup failed. Do not report that entire run as passed. Earlier bounded-fixture expiry/timing failures remain in local logs.
- NOT TESTED: clicking, typing or clipboard in arbitrary real laptop applications. Those operations were confined to the synthetic peer/earlier safe target.
- NOT TESTED: physical-phone VNC control, other VNC implementations and other Android versions with this correction. WebSocket is the implemented transport; no HTTP fallback is claimed.

## Phone acceptance

Install the signed code 16 APK over the normal app without uninstalling or clearing data. Confirm profiles, encrypted account sign-in and preferences remain. Connect to the VNC desktop, enter its separate remote password and test finger movement, tap, two-finger right-click, scrolling and pinch in a harmless target. Confirm disconnect returns to Connections and reopening works.

No server configuration, signing key or authentication-origin changes were made. Nothing was published.
