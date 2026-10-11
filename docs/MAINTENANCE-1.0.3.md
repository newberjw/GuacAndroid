# GuacAndroid 1.0.3 maintenance candidate

Prepared locally; final validation updated 2026-10-11. **Not published.**

## Upgrade compatibility

1.0.2/code 11 (`90956b0`) → 1.0.3/code 16, branch `maintenance/vnc-followup-1.0.3`. Code 12 initialization fix and code 13–15 investigation artifacts remain recoverable. Package `dev.guacandroid`, non-debuggable release variant, profiles, Keystore-backed credentials and settings retained. No new permission or dependency.

Certificate SHA-256: `c527d0eafe4272c0e9c90903a49a8b179a83be718cd0262f3357343a2187062f`.

## VNC initialization correction

The original live attempt closed its WebSocket at 1 second while awaiting the remote password; the password was submitted at 33 seconds to an already closed tunnel. No desktop frame arrived. The app's input cleanup unconditionally sent a zero-button mouse packet during the password challenge. Tagged guacd 1.6.0 source accesses the VNC render thread before its later initialization. Premature input and the close timing were confirmed; the precise native termination mechanism was inferred, not established from a crash dump.

Mouse/key/clipboard-send/live-size operations now wait for a connected protocol and a positive-sized flushed frame without a pending challenge. Apache's handshake, sync and argument streams continue unchanged. Local cleanup still releases local state, but it does not inject premature input. A closed tunnel dismisses its password prompt even with a normal WebSocket close code; stale submissions are rejected. The native readiness watchdog restarts after credential submission and reports failure rather than timed false success.

The owner subsequently entered the password and confirmed the real laptop desktop appeared. A strict synthetic VNC peer reproduces the old failure by closing on premature mouse/key/resize input. It passes with the correction in both early-sync and required-before-sync orderings, with wrong-password and saved-password paths covered.

Official references: [VNC input handler](https://github.com/apache/guacamole-server/blob/1.6.0/src/protocols/vnc/input.c), [VNC initialization](https://github.com/apache/guacamole-server/blob/1.6.0/src/protocols/vnc/vnc.c).

## Pointer correction and live clarification

A separate zero-duration touch defect could leave a non-finite retained pointer. The app wrapper now preserves the last valid coordinate and allows later movement to recover, including safe button release. Apache's library remains unchanged. Old-build failure and corrected-build recovery were demonstrated in JavaScript and an actual emulator WebView.

The remaining reported freeze was clarified by the owner: holding and dragging the PC mouse in the emulator moves the live laptop pointer; PC mouse hover was not a simulated finger gesture. Unchanged accessibility cursor bounds were misleading. Code 15 recorded real coordinate/cursor updates and accepted socket writes on the same live tunnel. See VNC-INPUT-FOLLOWUP.md for evidence, diagnostic privacy and testing limits.

## Validation and preserved behavior

- PASS: final signed code 16 build, 27 JVM tests, lint with 0 errors / 37 existing warnings; 50 JavaScript tests on unchanged code 15 input code.
- PASS: three focused code 15 emulator suites covering invalid-pointer recovery, interactive VNC authentication/input and trackpad pinch/scroll/right-click.
- PASS: original package/certificate, higher versionCode and four phone/emulator ABIs. Code 16 differs from tested code 15 only in version metadata and documentation.
- PASS: code 12 upgrade compared complete profile/control/display/encrypted-password maps and decrypted dummy saved credentials with the existing key. Later code 13/14/15 upgrades retained saved account sign-in and profiles without uninstalling.
- PASS: owner-confirmed live VNC password entry, rendering and trackpad movement on the existing API 37 emulator. Its connected code 15 session remains open to avoid another password entry just for a normal version label.
- NOT TESTED: physical-phone VNC input or installation of code 16 on the owner's phone; arbitrary real-laptop clicks/typing/clipboard; other VNC implementations and Android versions. Test those in a harmless target before publication.
- PRIOR LIMITATION: code 13 background retention checks passed through task removal, but that complete suite failed at its last Disconnect and exit UI lookup. This was not rerun or relabeled as a full pass.

Account password saving, Cloudflare authorization, background ownership/service, scrolling and speed settings, geometry, keyboard, clipboard and the bundled Apache 1.6.0 implementation are preserved. Remote VNC passwords remain memory-only. Transport is WebSocket-only. No server changes or publication are authorized.
