# Changelog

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
