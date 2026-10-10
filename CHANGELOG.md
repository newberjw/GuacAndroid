# Changelog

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
