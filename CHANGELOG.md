# Changelog

## 1.0.14 — owner-accepted candidate

The owner reported completed phone verification and accepted the exact code 27 APK on 8 December 2026. The existing tag/APK are unchanged. Apache-2.0 licensing and public promotion are approved; the known retained historical author-email exposure was explicitly accepted by the owner. No additional individual phone results are asserted.

- Bind notification Disconnect to the exact live session; cancel/reject obsolete actions after replacement or process loss.
- Preserve 1.0.13 sign-in/layout and 1.0.12 typing controls. Continuous following stays experimental and off by default.
- Update the test-only JSON parser for its numeric-input advisory; normal APK runtime dependencies are unchanged.
- Correct Windows APK verification, complete the JavaScript check set in the build helper, and consolidate authentication/privacy/security/build/release documentation.
- Add wrong-origin redirect, untrusted WebView and obsolete-notification regressions. See [verification, acceptance and limitations](docs/RELEASE-VERIFICATION-1.0.14.md).

## 1.0.13 — private sign-in and adaptive-layout candidate

- Separate server profiles, Cloudflare browser authorization, Guacamole accounts and remote-computer prompts, with concise data-handling explanations.
- Reopen the active browser request, choose another browser, check completion, cancel or start fresh. Bound retries, preserve saved grants on cancellation, and reject stale/invalid responses.
- Constrain wide forms and make compact-window/large-text forms, dialogs, connection lists and session panels scrollable.
- Move continuous caret following into Advanced / Experimental, retaining explicit saved preferences and the independent 1.0.12 opening/restore/full-off controls.
- See [candidate validation and phone checklist](docs/SIGN-IN-LAYOUT-1.0.13.md). This is not a published release or a claim of reliable generic caret tracking.

## 1.0.12 — private typing-controls candidate

- Separate opening zoom, continuous following and restore-on-close, with an explicit full-off action.
- Preserve the view on repeated Show Keyboard and cover Trackpad letterboxing during typing assistance.
- See [typing-control validation](docs/TYPING-CONTROLS-1.0.12.md). Real-world detection limitations remain.

## 1.0.11 — experimental caret-resumption candidate

- Improve acquisition of solid block and underline carets and revalidate retained, untrusted evidence after manual navigation without changing remote focus or chosen zoom.
- Preserve the 1.0.10 cropped-readback improvement. Already-scrolling-field resumption and underline wrapping still fail in some tests; rare freezes remain unexplained. Following stays off by default.
- See [measured results and limitations](docs/CARET-RESUME-1.0.11.md). This entry does not declare a public release.

## 1.0.10 — experimental caret-responsiveness candidate

- Reduce measured capture cost using a cropped private readback surface; recover some lost search regions after clearing long fields.
- Fast acquisition, automatic-sizing reliability and the exact physical-phone field-change failure remain unresolved. See [validation](docs/CARET-RESPONSIVENESS-1.0.10.md).

## 1.0.9 — experimental caret-recovery candidate

- Improve horizontally scrolling-field acquisition, keyboard-reopening search locations and rotation recovery while retaining manual navigation priority.
- Keep tracking experimental and off by default. See [validation](docs/CARET-RECOVERY-1.0.9.md).

## 1.0.8 — experimental caret-continuity candidate

- Add frame-driven caret continuity with independent real-application measurements. Acquisition, recovery and performance limitations remain.
- See [validation](docs/CARET-CONTINUITY-1.0.8.md).

## 1.0.7 — local keyboard-navigation candidate

- Preserve 1.0.6's keyboard-opening magnification and initial centering. Restore trackpad edge-follow while the Android keyboard is open, including paused or unavailable typing detection.
- Give pointer motion, scrolling, pan and zoom control of the view. Stop repeatedly recentering the old click; keep native keyboard focus during WebView gestures. A new click replaces the selected typing target. Typing may resume experimental following only with fresh pixel evidence.
- Investigate touching glyph/caret regions and short loss recovery in the local experimental detector. **Continuous real-application caret tracking remains unfinished; the detector stays off by default.**
- Add keyboard-open navigation regressions and continuous, independent rendered-caret measurements in the disposable lab. See [actual validation and the phone checklist](docs/TYPING-NAVIGATION-1.0.7.md).

The preceding [1.0.6 typing-view candidate](docs/TYPING-FOCUS-1.0.6.md) introduced magnification, temporary edge centering and the opt-in detector. All candidates retain their original history; this is not a publication.

## 1.0.5 — local phone-feedback candidate

- Keep the last clicked remote area visible when Show Keyboard resizes the viewport. Manual pan/zoom overrides the limited focus aid; generic caret following is not available from stock pixel/mouse information.
- Give two-thumb right-clicks a longer gesture window while retaining the coordinated scroll/pinch path and original single-finger timing.
- Send ordinary modifier taps; long-press to latch and tap held modifiers to release. Add a directional arrow cluster and quieter key recovery action.
- Replace clipboard text boxes with explicit Paste to remote and Copy from remote. Complete stock clipboard streams before a supported paste chord, preserve remote focus, handle available acknowledgements/rejections and held keys, and correctly encode supplementary Unicode.
- Report offered audio streams, unsupported formats, received bytes, suspended/muted playback and failures separately. Release the closed AudioContext singleton so later sessions can initialize playback.
- Add bounded stock file downloads and advertised-filesystem uploads through Android document pickers, with progress, cancellation, timeout, safe/unique names and partial-transfer cleanup. Actual availability and restrictions depend on the server.
- Remove the profile editor's username field without changing existing remembered usernames. Align profile actions and use a generic example URL.

See [validation and the targeted phone checklist](docs/PHONE-FEEDBACK-1.0.5.md). No publication or phone installation is implied.

## 1.0.4 — local security candidate

- Bind remembered Cloudflare authorization to the individual server profile and deployment. Profiles that shared an ambiguous old record require a fresh browser sign-in.
- Preserve encrypted passwords after a Keystore read failure and pause automatic use until credentials can be updated.
- Limit nesting in server and gateway JSON before parsing. Validate the actual request destination before adding an Access token.
- Update OkHttp to 4.12.1 for its compromised-certificate blocklist.
- Submit and close outgoing text clipboard streams even when a stock server waits for data before acknowledging them.

## 1.0.3 — prepared, unpublished

- Recover safely from zero-duration trackpad movement that could corrupt the retained pointer and pin subsequent input to the upper-left. Preserve scrolling, right-click and pinch gestures.

- Prevent input cleanup, keyboard/mouse actions and live resize requests before a usable remote frame. This corrects a VNC failure caused by sending mouse input while an interactive password prompt was still pending.
- End the password prompt and show a clear failure if the tunnel closes during initialization, including normal WebSocket close codes. Never submit credentials to an already closed tunnel.
- Keep a native timeout active after password submission in case the renderer stalls.
- Preserve 1.0.2 background sessions, scrolling/sensitivity, encrypted account sign-in and existing app data. Remote VNC passwords remain memory-only.

## 1.0.2 — prepared, unpublished

- Keep a user-started remote desktop alive through temporary backgrounding and Activity replacement, with an ongoing Return/Disconnect notification. Explicit disconnect/exit ends the service.
- Pace two-finger scrolling with fractional accumulation and bounded momentum; add independent persistent Scroll speed below Pointer speed.
- Preserve pending remote VNC/password challenges across the first protocol connection event.
- Retain 1.0.1 readiness and encrypted-account-password fixes, package/signing identity, profiles and preferences.


## 1.0.1 — maintenance patch (pending publication approval)

- Fixed connection progress remaining after a rendered session, including remote credential requests received after the protocol was already connected. Stale callbacks cannot revive old progress; unready sessions fail explicitly instead of showing timed false success.
- Added optional Keystore-encrypted password saving and automatic sign-in, with scoped credentials, invalid-login pause, explicit Forget, and logout suppression. Existing profiles and settings are retained.

## 1.0.0 — existing release

- Native server profiles and combined connection/folder browser for existing Guacamole accounts.
- Username/password authentication and supported Cloudflare Access browser handoff.
- Bundled official Guacamole rendering over WebSocket.
- Trackpad pinch zoom, direct touch, pan, mouse controls and adjustable pointer speed.
- Floating session controls, Android keyboard, sticky modifiers and plain-text clipboard.
- Fit, Fill Height, Actual Size, manual/automatic remote resolution and safe session diagnostics.
- Independent disconnect/reconnect/logout, HTTPS validation, protected Cloudflare storage and release safeguards.

The 1.0.0 artifact and source are retained as the maintenance rollback baseline. No existing Git history or release tag is rewritten.
