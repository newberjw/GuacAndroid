# 1.0.2 focused phone acceptance

1. Install the normal signed 1.0.2 APK over 1.0.1; **do not uninstall**. Confirm profiles, saved account password, cursor speed and display preferences remain.
2. Connect to the authorized test desktop. Allow session notifications when requested. Set a distinctive zoom/pan and note the current app state remotely. Home, another app, Recents and shade should return to the same desktop without new connection progress. Check brief secure lock/screen-off too.
3. Leave it in the background for a few minutes on your usual Wi-Fi/mobile conditions. Deep sleep, Android/OEM stopping and network transitions may end a tunnel; report the duration/state and sanitized diagnostics if they do. Do not change global battery settings to make a test pass.
4. Tap the ongoing notification to return. Use its Disconnect action (also while backgrounded): the remote tunnel/service should stop and the authenticated computer list should remain available. Check normal Disconnect, Cancel, Reconnect and Disconnect and exit separately.
5. In safe scrollable windows (browser, File Explorer, Settings, a text document and long list), compare slow/fast two-finger swipes at 0.25×, 1× and 3×. Verify direction, short momentum, and cancellation by a new touch or mode change. Check right-click, drag and trackpad pinch. Cursor speed must stay independent.
6. Force-close/reopen and verify saved Scroll speed/account sign-in. A force-stop cannot preserve the old live session: Connections should explain that and wait for explicit desktop selection.
7. Open the actual laptop VNC connection with its password unset in Guacamole. Enter the password **only in the secure remote prompt**. Confirm a displayed desktop, pointer/keyboard, disconnect and reconnect. Try cancellation; use a deliberately incorrect password only if its server policy permits. Do not save that remote password as the Guacamole account password. Record safe status/geometry diagnostics if it still hangs.

Physical touch feel, OEM power management, secure-lock behavior and the actual laptop VNC server are **not proved by emulator/synthetic tests**. No phone cable is needed to install or report these checks.

---

# Final phone verification

1. Install only the clearly marked isolated test APK for this pass, alongside the working app. Its launcher name is **GuacAndroid Verification**. Do not uninstall the development app. Its profiles stay separate; enter test profiles manually.
2. Add your HTTPS server and sign in normally, including Cloudflare if required. Close/reopen to check profile persistence and remembered Cloudflare authorization.
3. Open an authorized harmless desktop; verify basic pointer/tap/double-tap, two-finger scroll/right-click and Trackpad pinch zoom.
4. In a scratch text editor verify keyboard punctuation/Enter/Backspace, Ctrl+C/Ctrl+V, modifier release and both clipboard directions where permitted.
5. Try Auto and fixed 1920×1080; Fit/Fill/Actual/zoom/pan. Inspect taskbar/icons/all edges and the previously reported bottom gap with system bars shown/hidden.
6. Rotate, open/close keyboard and controls, and drag the floating button; confirm alignment and no duplicate connections.
7. Background/foreground and explicitly reconnect; no uncontrolled retries or stuck inputs.
8. Disconnect, cancel once, then confirm. Connections must appear without signing in again. Open another authorized connection.
9. Log out; confirm normal sign-in is required and Cloudflare grant behavior matches Privacy. Do not expect the external browser to log out.
10. Review About, notices and readable controls at your preferred font size. Record any audio/device-specific limitation. Final production-key signing and one final signed-APK smoke test still follow approval.
