# GuacAndroid 1.0.2 maintenance validation

Prepared 2026-10-10. Unpublished; owner phone acceptance required.

## Scope and baseline

Working 1.0.1/code 10 → 1.0.2/code 11. Package `dev.guacandroid`, same non-debuggable release variant and existing certificate. Branch `maintenance/1.0.2` starts from the preserved `b344ad300b3d55a44e498e5ed6cdc0e8943c15aa` checkpoint. Original source/APK remain unchanged. This local checkout has no remote/release tag; the owner identified the prior delivered app as the working public release. No external Git history or Guacamole service was changed, and nothing was pushed or published.

Certificate SHA-256 for old and new APK:
`c527d0eafe4272c0e9c90903a49a8b179a83be718cd0262f3357343a2187062f`

This is the same legacy certificate used for the original normal APK, not a replacement key or a debug-variant installer. APK retains all four ARM/x86 ABIs, minimum API 26, target API 37, HTTPS-only networking and backup exclusions. No fixture CA, signing material or test credential is packaged.

## Causes and changes

**Background disconnect — confirmed source cause.** MainActivity.onStop explicitly interrupted the transport; onDestroy and Compose disposal destroyed the WebView. They now release input/detach UI only. A process-owned LiveSession retains the same controller, Apache client, WebView and WebSocket. Activity recreation reattaches rather than connecting again; view mode/zoom/pan and floating preferences remain. A non-sticky foreground service supports the user-started session with a generic ongoing Return/Disconnect notification. Explicit disconnect, disconnect-and-exit, logout, terminal failure and service stopping end it. Renderer priority is not waived when hidden. No timers are globally paused, no wake lock/boot restart is added, and auto-resolution does not follow hidden layout changes.

Android 14+ type is specialUse with a declared interactive-desktop rationale; media projection, messaging and file sync do not describe this activity. Notification permission plus the foreground-service/base/type permissions are the only additions. This does not exempt the app from Doze, OEM power policy, network loss, system termination or force-stop, and is not a claim of Play Store approval. Android 14–16 were inspected against official service requirements but not run; runtime testing used the existing API 37 emulator.

**Scrolling — confirmed implementation behavior.** Apache Touchpad previously used a density-multiplied wheel threshold with discrete steps. One app-owned accumulator now consumes CSS-pixel motion, preserves fractions and emits at a 40 ms cadence (32 CSS px/notch at 1×), with bounded backlog/velocity and a brief decaying coast. Apache still handles pointer/tap/drag/right-click; its touch-wheel output is suppressed to avoid duplicates. Touch/mode/zoom/input-release/background/disconnect cancel momentum. Scroll speed is directly under Pointer speed, 0.25–3×, default 1×, immediate and stored in the existing control preferences. Dedicated wheel buttons remain one predictable notch. This is paced discrete remote wheel input, not pixel-resolution remote scrolling.

**VNC prompt — reproduced client defect; laptop cause not yet proved.** GuacAndroid cleared required credential fields on Guacamole's first CONNECTED event. That event can occur while a password challenge is pending and does not mean remote authentication finished. A failing regression demonstrated loss of the pending challenge in that ordering; the fix preserves it through CONNECTED and clears it only on submission or termination. The stock argv/blob/end writer is retained, and readiness still requires a synchronized, flushed, positive display. Remote password prompts stay memory-only, separate from saved Guacamole account credentials. A synthetic password-before-sync case, delayed streamed image, wrong-password error, configured-password VNC case and repeated connections pass. The actual laptop, VNC server/version and real password have not been tested; this is not a declaration that its reported hang is conclusively resolved.

## Validation

- PASS: signed release build; 27 Kotlin/JVM tests; 44 JavaScript tests; Android lint 0 errors (37 dependency/style warnings; tooling unchanged).
- PASS: original signing certificate, package, versionCode, non-debuggable flags, HTTPS/backups, four ABIs, untouched Apache 1.6.0 JS hash and packaged-file checks.
- PASS: exact 1.0.1 APK installed with `-r`, representative profile/display/control state seeded, 1.0.2 installed with `-r`, full servers/session-controls/desktop-display/encrypted-password preference maps compared, synthetic password decrypted with existing Keystore key, automatic-use flag retained. Synthetic records removed and altered representative settings restored. No uninstall/data clearing.
- PASS: same controller and original tunnel through Home, another app, Recents overview, shade, 7-second screen-off, 65-second background, Activity recreation and task removal/return. Continued protocol sync acknowledgements verified; no replacement tunnel. Zoom 200% remained after reattachment. Held Ctrl/mouse released. Notification return/disconnect, explicit exit, network socket loss and explicit single-tunnel reconnect passed.
- PASS: actual force-stop followed by saved-account automatic sign-in; no remote tunnel restored/created, interruption message shown, Scroll speed 2.25× persisted. All credentials used for these tests were synthetic.
- PASS: portrait/landscape trackpad pinch, scrolling both directions, right-click, drag release, direct input coordinates and no zoom-induced resize/reconnect. Same swipe produced 2/10/34 wheel events at minimum/default/maximum. Direct-touch scrolling did not click. Slider persisted and Pointer speed stayed unchanged.
- PASS: interactive VNC protocol cases and repeated credential/reconnect/disconnect overlay tests with the real bundled renderer in the emulator.
- PASS: all 12 emulator suites: BackgroundSessionTest, VncChallengeTest, TrackpadGestureTest, MaintenanceOverlayTest, PasswordStorageTest, MaintenanceLoginTest, ChromeLifecycleTest, ProtectedStorageTest, RecordingRegressionTest, ReleaseReadinessTest, RenderingAudioTest and ViewportIntegrationTest. These preserve encrypted-password/invalidated-key, auto-login/logout, Cloudflare storage, controls/IME/insets, keyboard/clipboard and rendering/audio fixture checks.
- BLOCKED: normal upgraded app launch reaches the existing server's browser-authentication step. Real server/laptop validation requires the owner to complete gateway/account sign-in and enter the VNC password directly. No credentials were retrieved or server settings changed.
- NOT TESTED: physical phone, secure PIN/biometric lock, deep Doze/OEM termination, actual laptop VNC or real remote application scrolling, other Android/Guacamole versions. Existing HTTP fallback remains NOT IMPLEMENTED (WebSocket only).

Synthetic TLS tests use the isolated non-debuggable releaseCheck package and a bounded loopback protocol peer. They are not a second Guacamole stack or evidence of full stock-server certification. Actual upgrade uses the normal production package and certificate. Screenshots/diagnostics contain only the synthetic grid and safe metadata.

## Next check

Use PHONE-CHECKLIST.md on the owner's phone, especially actual laptop interactive VNC and background behavior under its battery/lock policy. If VNC still fails, collect sanitized client diagnostics while entering the password directly; no server changes or credential extraction are required. Approve publication only after acceptance.
