# Architecture and trust boundaries

Kotlin/Compose manages profiles, authentication, navigation, controls and lifecycle. `GuacamoleApi.kt` isolates stock REST/tunnel URL conventions and parses bounded JSON responses. Requests use the configured host, port and deployment path; redirects are refused. Remote disconnect and global logout are separate operations. The account belongs to an application-scoped ViewModelStore; remote renderers belong to the window.

`CloudflareAccess.kt` implements a provider-specific external-browser encrypted transfer. Metadata and app grants require RS256 verification, exact issuer/audience/type and expiry checks. `AccessGrantStore.kt` stores only the application authorization encrypted with Android Keystore AES-GCM and server URL authenticated data. Guacamole passwords/tokens stay in memory.

`RemoteView.kt` loads only an allowlisted bundled HTTPS app-assets page. The native bridge validates exact origin and main frame. Native networking avoids server-side CORS requirements. The JavaScript cannot select arbitrary network endpoints or access account tokens. `RemoteTransport.kt` owns one WebSocket per controller, rejects redirects, uses normal TLS and has bounded explicit shutdown/reconnect.

Apache's unmodified `guacamole-1.6.0.js` owns protocol parsing, rendering and input helpers. `session.js` supplies restricted native transport and input coordination; `viewport.js` supplies local scale/pan and inverse mapping. CSS layout zoom applies scaling without replacing the renderer. Resolution requests are separate and debounced. Trackpad pinch intent is separated from official scrolling/taps. One coordinated native IME path avoids duplicate typing.

The five-tab overlay and floating control do not reserve viewport space. System bars/insets and Android keyboard measurements drive the usable viewport; local viewing scale never opens another tunnel. Backgrounding closes the tunnel and releases inputs; reconnect is explicit. There is no HTTP tunnel implementation, server administration, analytics, updater or companion dependency.

Debug instrumentation and the releaseCheck CA are separate variants. Production `release` is non-debuggable, excludes backups, denies cleartext and trusts system certificates. See PRIVACY and docs/BUILDING for limits and test differences.
