# GuacAndroid 1.0.3 VNC follow-up

Prepared 2026-10-10. Local phone-test candidate; not published.

## Baseline and scope

1.0.2/code 11 (`90956b0`) → 1.0.3/code 14 (code 12 initial fix and code 13 diagnostic APK retained), branch `maintenance/vnc-followup-1.0.3`. Existing package `dev.guacandroid`, production release variant, original certificate, profiles and storage retained. No server configuration, container, connection definition, renderer library or signing key changed. No new permission or dependency.

Certificate SHA-256: `c527d0eafe4272c0e9c90903a49a8b179a83be718cd0262f3357343a2187062f`.

## Investigation and correction

The owner reproduced the laptop failure after 1.0.2. A live emulator attempt with the owner entering the VNC password showed a WebSocket opening and a remote credential prompt, followed by a normal-code WebSocket close at 1 second. The password was submitted at 33 seconds to an already closed tunnel. No desktop dimensions arrived; readiness timed out at 78 seconds. This was not rendered desktop content behind an overlay.

GuacAndroid's `release()` unconditionally sent a zero-button mouse packet, including from `onrequired`, focus loss and input-helper setup before any usable display. Apache Client intentionally permits sending during WAITING so argv credentials can work; it does not guard application mouse cleanup against premature input. On the installed guacd 1.6.0, the VNC mouse handler accesses the render thread before its later initialization. Read-only logs showed the VNC child removed at the challenge; no process signal/crash dump was inspected. The premature client input is confirmed; the exact native termination mechanism is inferred from the tagged source and timing.

A stricter synthetic VNC peer now closes when it receives mouse/key/resize before authentication. The old APK failed this regression with the same post-password loading outcome. Both the existing early-sync ordering and required-before-any-sync ordering are covered.

The patch:

- Allows protocol handshake, pings, image acknowledgements and argv credential streams throughout initialization, using Apache's existing implementation unchanged.
- Defers remote mouse/key/clipboard-send/live-size operations until the protocol is connected AND a positive-sized frame has flushed with no pending challenge.
- Keeps local input cleanup active, but sends no synthetic release packet into a not-yet-initialized remote desktop.
- Handles an unexpected CLOSED tunnel even when its WebSocket close status is normal. It clears the credential prompt, rejects stale submissions and shows an explicit error without silently reconnecting.
- Restarts the native readiness watchdog after credential submission as a fallback if JavaScript stops responding. Timeout is failure, never a timed claim of success.
- Records only credential-challenge count/submission stage; no values or protocol payloads enter diagnostics.

Account authentication/encrypted password storage, background ownership/service, scroll behavior, view geometry and Apache 1.6.0 bundle are preserved. Remote VNC passwords remain in memory only and are never saved as Guacamole account passwords.

Official references: [VNC input](https://github.com/apache/guacamole-server/blob/1.6.0/src/protocols/vnc/input.c), [display thread](https://github.com/apache/guacamole-server/blob/1.6.0/src/libguac/display-render-thread.c), [VNC initialization](https://github.com/apache/guacamole-server/blob/1.6.0/src/protocols/vnc/vnc.c), [stock argument submission](https://github.com/apache/guacamole-client/blob/1.6.0/guacamole/src/main/frontend/src/app/client/types/ManagedClient.js).

## Initialization-fix validation (code 12)

- PASS: signed release build, 27 JVM tests, 46 JavaScript tests, lint 0 errors / 37 existing warnings.
- PASS: both new JavaScript regression cases failed before the fix and passed afterward.
- PASS: strict VNC emulator fixture failed on the old APK and passed with the fix; required-before-sync, early sync, wrong password and preconfigured-password paths.
- PASS: repeated credential/reconnect/disconnect readiness checks; trackpad pinch/scroll/right-click tests.
- PASS: APK package/version/non-debuggable flags, original certificate comparison, HTTPS and backup rules, four ABIs and unchanged Apache bundle hash.
- PASS: background lifecycle and recording input/layout suites. Five focused emulator suites pass in total, including native keyboard, live tunnel retention, notification actions and explicit reconnect.
- PASS: normal 1.0.2 → 1.0.3 installation with -r. Full profiles/control/display/encrypted-password preference maps preserved; dummy saved password decrypts with its existing Keystore key; both speed settings preserved. Synthetic records removed and original settings restored. Existing real account automatically signed in and opened Connections after upgrade.
- PASS: owner entered the remote VNC password on 1.0.3 and confirmed the live laptop desktop appeared. Diagnostics report Connected with a 1920 × 1200 desktop.
- FOLLOW-UP: owner reported no control despite browser control with the same password. Code 14 now guards a reproducible non-finite trackpad position that pinned later movements to the upper-left. The old build fails and corrected build passes the real-WebView regression. See VNC-INPUT-FOLLOWUP.md for code 14 validation and the pending real-laptop check.

Emulator is the existing API 37 phone; synthetic tests run in the isolated verification package and use dummy credentials. Physical-phone behavior, other VNC implementations and other Android versions still require verification. Transport remains WebSocket-only. No publication is authorized.

## Code 14 pointer correction

The final candidate rejects invalid helper coordinates before they can corrupt retained pointer state, preserving button release at the last valid position. The official Apache bundle is unchanged. Code 14 passes the signed build, 27 JVM tests, 49 JavaScript tests, lint (0 errors / 37 existing warnings), and three focused emulator suites: InvalidPointerTest, VncChallengeTest and TrackpadGestureTest. Normal code 13 upgraded in place; saved account sign-in and the existing connection list returned. Live laptop acceptance and physical-phone control remain pending; no new claim of complete background-suite success is made.


## Live acceptance correction — 2026-10-11

Code 14 still fails real-laptop pointer control. Its finite-coordinate guard passes regression tests but is not a resolution of the reported freeze. Input counts show valid, unblocked forwarding; diagnostic code 15 adds narrowly scoped movement/cursor/send-queue counters to locate the remaining failure. No publication is authorized. See VNC-INPUT-FOLLOWUP.md.
