# Privacy and data handling

GuacAndroid contains no advertising, analytics, telemetry, app updater or external crash-reporting SDK. It has no app-operated account or backend service. This describes reviewed implementation behavior, not a guarantee about Android, your keyboard, your server or your identity provider.

Server display names, base URLs, optional remembered usernames, the selected profile and per-connection display/control preferences are stored in the app's private Android preferences. They are not encrypted as secrets. Guacamole passwords and account tokens are held in process memory only; they are not written to saved state, profile files or diagnostics. Process death requires Guacamole sign-in again. Memory-managed strings cannot be guaranteed to be physically erased immediately.

Cloudflare application authorization is the exception: it is remembered in encrypted private preferences using AES-256-GCM and a non-exportable Android Keystore key, scoped to the normalized server URL. Restored grants are checked against fresh Cloudflare metadata and signature/issuer/audience/type/expiry rules. Expiry, revocation, logout, profile deletion/URL change or Forget removes the stored grant. No plaintext fallback exists. Availability and hardware backing of Android Keystore depend on the device.

Network requests go to your configured HTTPS Guacamole server. Guacamole tokens appear in native API/tunnel query parameters as required by stock Guacamole, and revocation uses the token endpoint; the server/proxy can log those URLs. Configure server logs appropriately. The native client refuses redirects rather than forwarding credentials. Certificate validation uses Android's system trust anchors. The release does not permit cleartext traffic.

For a Cloudflare-protected server only, the app also contacts the verified team's `cloudflareaccess.com` certificate endpoint and `login.cloudflareaccess.org` for an encrypted, application-scoped browser handoff. Your normal browser and identity provider handle interactive authentication and browser cookies. The app does not extract those cookies or store the organization SSO token. Provider policies and privacy terms also apply.

The WebView loads only bundled app assets, not login pages or arbitrary web pages. Its restricted bridge validates the exact origin and main frame. File/content access, mixed content, third-party cookies and release debugging are disabled. Desktop protocol, image and input data pass through the configured Guacamole server. The app does not persist remote desktop images, recording files or session contents.

Clipboard exchange is explicit plain text and is not monitored. Received text and text being sent live in memory; Copy Received Text writes to the Android system clipboard and marks the clip sensitive to suppress modern Android's preview. Other clipboard behavior is controlled by Android. Remote policies may reject either direction. The selected Android input method sees typed input; requests to disable personalized learning do not guarantee a third-party keyboard's behavior.

Login/remote-credential windows block normal screenshots and recents capture. Remote desktops intentionally allow user screenshots; they can contain private information. System/root privileges can defeat ordinary app protections. App backup and device transfer are excluded in supported Android backup rules. Uninstalling removes private app data and its Keystore key.

Diagnostics are user-initiated, bounded event/status and geometry metadata: app/WebView/Android versions, dimensions, input/view state and status codes. They exclude server URLs, account/connection names, passwords, tokens, clipboard contents and keystrokes. Review any report or screenshot before sharing. Release builds suppress routine logcat lifecycle messages; advanced diagnostics remain in the app.

Disconnect closes only the desktop/tunnel. Log out clears local account state and the scoped Cloudflare grant, and attempts to revoke this app's Guacamole token. Offline revocation cannot be guaranteed; server expiry policy still applies. Browser SSO and unrelated sessions are unaffected.
