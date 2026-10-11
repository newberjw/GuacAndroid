# VNC input follow-up — 2026-10-10

Investigation checkpoint, not a public release or completed input fix.

## Evidence

- The previous 1.0.3 initialization fix lets the real VNC connection render the live 1920 × 1200 laptop desktop after its interactive password prompt.
- The owner reports no pointer movement; the normal Guacamole browser client permits control with the same VNC password. Do not assume a view-only password.
- The live native UI reports Connected, WebSocket, Trackpad and enabled controls. Local zoom works. Button-free pointer probes mostly leave the displayed cursor unchanged. After local Fit/zoom resets one movement appeared; repeated movements remained ineffective. This does not prove the remote accepted input.
- A stricter synthetic VNC test now uses fixed 1920 × 1200 geometry and checks real Android touch motion, tap and keyboard immediately after the password dialog. Both early-sync and required-before-sync orderings pass. This distinguishes working client test coverage from the unresolved live-server issue.

## Diagnostic revision

`1.0.3-input-check`, versionCode 13, same `dev.guacandroid` identity and existing signing certificate. Keep the original 1.0.3/code 12 artifacts intact. This revision is for investigation; publication remains prohibited.

Copy Diagnostics now obtains an explicit renderer snapshot, with a bounded timeout. It includes native touch-event count, mouse/key packet counts forwarded through the bridge, JavaScript touch/forward/block counts, input mode, readiness/foreground flags and input-plane size/hit-test state. It records no touch positions, key values, typed text, protocol payloads, passwords or tokens. The touch observer never consumes events. No renderer, gesture or transport behavior is replaced.

The new PointerProbeTest is a manual development helper, excluded from the normal regression runner. It requires a live desktop with controls closed and Trackpad already selected. It sends long pointer movements only and records cursor rectangle metadata; completion is not proof of successful remote control.

## Validation and resume

- PASS: release build, 27 JVM tests, 47 JavaScript tests, lint with 0 errors and 37 existing warnings.
- PASS: original certificate, package identity, higher versionCode and four phone/emulator ABIs.
- PASS: expanded VNC challenge/input emulator test and final complete TrackpadGestureTest, including portrait/landscape pinch, right-click, scroll, inverse coordinates and speed output 2/10/34 wheel steps at minimum/default/maximum.
- INVESTIGATE: earlier gesture runs encountered a test-fixture expiry, an asynchronous right-click assertion, and a tunnel timeout before landscape pinch. The assertion now waits for the actual packet; safe failure snapshots remain. One final pass does not establish that all intermittent timing failures are resolved.
- PARTIAL: background suite preserved the same client/tunnel through Home, app switching, shade, screen off, 65 seconds in background, Activity recreation and task removal. The complete suite failed when its final UI lookup did not find Disconnect and exit. This is not reported as a full pass.
- PASS: normal 1.0.3/code 12 upgraded in place to code 13 without uninstalling. Saved account credentials automatically signed in and the existing connection list returned.
- BLOCKED: diagnostic build is installed and the real laptop is at Remote sign-in. Owner must enter its separate VNC password before live input diagnostics can continue.
- OPEN: live laptop input root cause and correction. Do not describe the diagnostic revision as a fix.
- NOT TESTED: physical-phone VNC control in this revision.

After installing the diagnostic revision, resume at the live VNC password prompt with the owner. Use only pointer movement until a harmless test area is authorized for clicking/typing. Copy Diagnostics after a failed gesture to identify whether native touch reached the input plane, which readiness gate blocked it, and whether packets reached the native transport bridge. Do not log or capture raw tunnel traffic.

The existing saved account password, Cloudflare authorization, profiles and preferences must remain intact. No server, VNC configuration, browser credentials or signing key changes are needed for this investigation.
