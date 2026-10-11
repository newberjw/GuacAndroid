# 1.0.3 focused VNC acceptance

1. Install the normal signed 1.0.3 APK over the current app; **do not uninstall**. Check existing profiles, saved Guacamole password and both speed settings.
2. Open the known-working laptop VNC entry. Leave its secure password prompt open briefly, enter its password there, and verify the desktop appears. The password stays separate from saved Guacamole account credentials.
3. In a harmless scratch area, check pointer, click, right-click, text and scroll. Disconnect must return to authenticated Connections; explicitly reconnect once.
4. Check RDP and Home/return on your phone. Device-specific sleep policy and touch feel still require physical-device verification.
5. If it fails, use Session → Copy Diagnostics after failure. Do not include passwords or private desktop screenshots. Do not change the server to compensate.

The sections below retain earlier background/scrolling acceptance coverage; the 1.0.3 installer supersedes the earlier installer references.

# 1.0.2 focused phone acceptance

1. Install the normal signed 1.0.2 APK over 1.0.1; **do not uninstall**. Confirm profiles, saved account password, cursor speed and display preferences remain.
2. Connect to the authorized test desktop. Allow session notifications when requested. Set a distinctive zoom/pan and note the current app state remotely. Home, another app, Recents and shade should return to the same desktop without new connection progress. Check brief secure lock/screen-off too.
3. Leave it in the background for a few minutes on your usual Wi-Fi/mobile conditions. Deep sleep, Android/OEM stopping and network transitions may end a tunnel; report the duration/state and sanitized diagnostics if they do. Do not change global battery settings to make a test pass.
4. Tap the ongoing notification to return. Use its Disconnect action (also while backgrounded): the remote tunnel/service should stop and the authenticated computer list should remain available. Check normal Disconnect, Cancel, Reconnect and Disconnect and exit separately.
5. In safe scrollable windows (browser, File Explorer, Settings, a text document and long list), compare slow/fast two-finger swipes at 0.25×, 1× and 3×. Verify direction, short momentum, and cancellation by a new touch or mode change. Check right-click, drag and trackpad pinch. Cursor speed must stay independent.
6. Force-close/reopen and verify saved Scroll speed/account sign-in. A force-stop cannot preserve the old live session: Connections should explain that and wait for explicit desktop selection.
7. Open the actual laptop VNC connection with its password unset in Guacamole. Enter the password **only in the secure remote prompt**. Confirm a displayed desktop, pointer/keyboard, disconnect and reconnect. Try cancellation; use a deliberately incorrect password only if its server policy permits. Do not save that remote password as the Guacamole account password. Record safe status/geometry diagnostics if it still hangs.

Physical touch feel, OEM power management, secure-lock behavior and the actual laptop VNC server are **not proved by emulator/synthetic tests**. No phone cable is needed to install or report these checks.
