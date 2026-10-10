# GuacAndroid 1.0.0 — initial public release proposal

An unofficial Android client for Apache Guacamole with touch-friendly remote desktop controls. Connect to your existing HTTPS server and use its saved connections; no Android companion or custom server extension is required.

Includes a native connection browser, floating five-tab controls, trackpad pinch zoom, direct touch, keyboard modifiers, clipboard text and desktop-size options. Android 8.0+ and a current Android System WebView are required.

Compatibility is intentionally limited: username/password plus the supported Cloudflare gateway flow; WebSocket only; no Guacamole MFA/SSO implementation, file transfer or HTTP fallback. Live audio and some physical-device rendering combinations remain unverified. Review README and PRIVACY before use.

**This draft is not a publication approval.** Add the approved repository URL, signed APK filename, SHA-256 and release-signing certificate fingerprint only after owner approval and final tests. Never publish an unsigned or verification-signed artifact. Development builds signed with a different certificate cannot be updated in place by the future public key; see docs/SIGNING.md.
