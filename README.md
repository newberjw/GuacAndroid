# GuacAndroid

An unofficial Android client for Apache Guacamole with touch-friendly remote desktop controls.

Use the computers already configured on your Guacamole server. GuacAndroid adds native profile and connection management, a floating control menu, trackpad and direct-touch input, keyboard modifiers, clipboard text, and practical zoom and desktop-size controls. No Android companion, custom Guacamole extension, modified WAR or server-side CORS change is required.

GuacAndroid is independently developed and is not an Apache Software Foundation product or endorsed by the ASF. [Apache Guacamole](https://guacamole.apache.org/) and Apache are trademarks of the ASF.

**Development status.** Version 1.0.14 (versionCode 27) continues the 1.0.13 sign-in/layout candidate with session-notification safety and release verification. Phone acceptance is not recorded; an authorized private release is a **prerelease**. Public visibility and licensing are separate owner decisions. See [release verification](docs/RELEASE-VERIFICATION-1.0.14.md), [authentication](docs/AUTHENTICATION.md), [troubleshooting](docs/TROUBLESHOOTING.md), [experimental typing settings](docs/EXPERIMENTAL.md), and [development workflow](docs/DEVELOPMENT.md).

## Install

When an authorized release is available, download the normal signed APK from this repository's Releases section using an account with access. There is no public download while the repository remains private. Download only from the repository identified by the maintainer and compare its SHA-256 checksum with the release notes. Android may ask you to allow installation from the browser or file manager you used; no Android Studio, ADB or companion app is needed. Turn that installer permission off again when finished if desired.

Install the signed patch as an **update**; do not uninstall the existing app. Package and signing certificate must match the installed release. Unsigned and isolated verification artifacts are not update installers. See [signing compatibility](docs/SIGNING.md).

Requires Android 8.0 (API 26) or later, an up-to-date Android System WebView, and an HTTPS Guacamole server with a trusted certificate and working WebSocket proxying. All four Android ABIs are included (ARM64, ARMv7, x86_64 and x86); no emulator-only architecture restriction. LAN access on Android 17 may require its local-network permission.

## Connect

1. Add a server profile, such as `https://guacamole.example.com:8443/remote/`. Include the complete deployment path.
2. If Cloudflare Access protects the server, use Continue in browser, complete the provider's sign-in and approval, then return to the app.
3. Enter your Guacamole username and password. Optionally enable **Remember password on this device** to save it with Android Keystore encryption after successful authentication and sign in automatically next time. It is off by default. Forget is available on the login/profile screens. Account tokens remain memory-only. Extra server/Cloudflare authentication requirements still apply.
4. Select a computer. Folders and multiple data sources are combined without a database-selection screen.
5. Open the floating menu for Mouse, Keys, Display, Session and Clip controls. Drag the menu button when it is in the way.

Disconnect closes the remote tunnel and returns to authenticated Connections. Log out ends the app's Guacamole account session and clears its remembered Cloudflare grant. It retains any optionally saved Guacamole password, but does not immediately sign back in. It does not sign the external browser out of unrelated sessions.

## Controls

- **Trackpad:** one finger moves the pointer; tap/double-tap click. Move two fingers together to scroll, tap with two fingers to right-click, or pinch/spread to zoom. Lift both fingers before changing a gesture's action. Pointer speed is adjustable. Scroll speed sits immediately below it (0.25–3×, default 1×), and controls two-finger scrolling independently. Wheel output is accumulated and paced, with a brief bounded coast after a fast swipe; remote scrolling still uses discrete wheel events.
- **Direct Touch:** point at the visible desktop; long-press for right-click. **Pan:** move the view without remote clicks; pinch to zoom.
- **Keys:** show Android's keyboard, tap a modifier for an ordinary press/release, hold to latch, or tap a held modifier to unlatch. Arrows use a directional cluster. Key recovery remains available. Opening the keyboard magnifies and centers the selected area. Pointer navigation, pan, scroll and zoom take control of the view while the keyboard stays open. The default aid does not track a moving caret; optional experimental pixel following is unreliable and off by default.
- **Display:** Fit Screen shows the whole desktop; Fill Height permits horizontal pan; Actual Size maps one remote pixel to one physical phone pixel. Local zoom does not change remote resolution. Manual sizes and optional auto-resize require remote/server resize support.
- **Session:** resolution, zoom, transport, audio counters/status, safe diagnostics, explicit reconnect/disconnect, and stock file transfers through Android document pickers when offered by the connection.
- **Clip:** explicitly paste Android plain text into the focused remote application after stream submission, using Ctrl+V, Ctrl+Shift+V, or Shift+Insert. Copy only the latest text actually received from the remote. Held keys block pasting; the app never clicks a remote target or sends Enter for you. Server restrictions apply, and the Android clipboard is never monitored.

## Compatibility and limits

The official Apache Guacamole 1.6.0 JavaScript renderer is bundled locally. APIs follow tagged 1.6.0 source. Recent development validation exercised stock RDP/VNC, interactive VNC authentication and bidirectional clipboard in an isolated lab, alongside synthetic protocol regressions. Earlier development demonstrated username/password, Cloudflare gateway sign-in, WebSocket and RDP against an existing deployment. This is limited coverage, not a comprehensive server/version matrix; the latest Windows real-server caret checks remain untested. See the current validation notes above. Do not interpret screenshots as server-compatibility proof.

Only WebSocket tunneling is implemented; there is no HTTP tunnel fallback. Public builds require HTTPS/WSS with normal certificate validation. HTTP is limited to the emulator host in debug builds. Guacamole's own SAML/OIDC/MFA challenge submission, arbitrary identity gateways, custom/FedRAMP Cloudflare domains, microphone capture, printer redirection and administration are not implemented. File transfer requires stock server-offered streams or filesystems; the client does not enable drive redirection or change server settings. Cloudflare policies can reject the provider-specific browser transfer.

Remote audio uses Apache's PCM player when a server supplies it. Synthetic negotiation/player checks and owner feedback from an earlier candidate support limited audio operation; this candidate has no new physical-speaker acceptance result. Automatic desktop resize depends on server connection settings. Home, app switching and Activity replacement retain the same in-memory renderer and tunnel with a user-visible foreground session service. Allow notifications to expose Return and Disconnect. Disconnect, Disconnect and exit, or notification Disconnect stops it. No connection restarts automatically after process death. Android/OEM termination, force-stop, deep sleep/Doze, network changes or server timeout can still end a session; explicit reconnect may open a new remote session. Physical-phone rendering/insets and touch feel require final owner verification; emulator success does not prove every GPU/device combination works.

## Build and contribute

See [validation results](docs/VALIDATION.md), [BUILDING](docs/BUILDING.md), [CONTRIBUTING](CONTRIBUTING.md), [PRIVACY](PRIVACY.md), [SECURITY](SECURITY.md) and [third-party notices](THIRD_PARTY_NOTICES.md). The proposed project license is Apache-2.0; it is **not yet approved**. Consult [LICENSE](LICENSE) and [LICENSE.proposed.txt](LICENSE.proposed.txt).

Use this repository's Issues tab for ordinary bugs and the development board for their status. Never attach real server addresses, usernames, connection names, credentials, tokens or private desktop content, even while the repository is private. Security reports belong in the private reporting channel described in SECURITY.md.

## Screenshots

The [screenshots](docs/screenshots/README.md) show the actual app with deliberately synthetic profiles and a protocol-test desktop. They contain no personal server or remote-computer content.
