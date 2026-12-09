# Security model and review boundaries

This describes the 1.0.14 candidate. It is an implementation review, not a penetration-test certification or a guarantee against unknown vulnerabilities. See [reporting](../SECURITY.md), [privacy](../PRIVACY.md) and [authentication](AUTHENTICATION.md).

## Trust and sensitive-data flows

Android, its Keystore and current System WebView enforce the device sandbox and rendering boundary. Root access, a compromised OS or an untrusted keyboard can defeat ordinary protections. The user chooses the HTTPS Guacamole destination. That server and its remote computers receive credentials and input according to their roles. TLS to Guacamole does not establish end-to-end encryption to a remote computer; administrators control onward transport and server logging.

Native requests use the normalized profile host, port and deployment path. Account POSTs are not automatically replayed; redirects are refused for REST, gateway metadata/transfer and WebSocket requests. Access headers require the same HTTPS origin and deployment prefix. Profile selection and asynchronous operations have generation checks; late account results are revoked rather than adopted.

Optional account passwords use a separate Keystore AES-256-GCM store with fresh provider-generated IVs and authenticated profile/normalized-URL/username scope. Gateway grants use another AES-GCM store with profile/normalized-URL scope. There is no plaintext fallback. Keys are non-exportable through Keystore, but hardware backing is not promised. Automatic sign-in does not require a biometric prompt. Managed strings cannot be reliably wiped; temporary byte/character arrays are cleared where practical.

Failed password decryption retains ciphertext and pauses automatic use. Explicit Forget removes the record; its key can remain for reuse until uninstall. Gateway records must pass fresh metadata, signature, issuer, audience, application-token type and expiry checks before reuse. Storage revision guards reject late saves after Forget. Remote-computer credentials and account tokens are memory-only. See Privacy for deletion and process-loss behavior.

Cloudflare uses a bounded encrypted transfer keyed to one in-memory request, not an exported Android OAuth callback. No login callback activity exists. RS256 is fixed, key URLs are limited to validated Cloudflare team hosts, and organization-wide tokens are discarded. Transfer authentication, token validation and request generations reject malformed, mismatched, stale or cancelled results. Reopen reuses the request; restarting changes its key. Unsupported MFA/device policies are not bypassed.

## Renderer, streams and Android boundaries

The WebView serves only fixed bundled assets at the exact app-assets HTTPS origin. Other intercepted resources are blocked; navigation is denied. CSP disables network connections, frames, forms and objects. File/content access, mixed content, DOM storage, popups, third-party cookies and release debugging are disabled. SSL errors cancel. The bounded WebMessage listener checks the exact origin, main frame and current page, then accepts a specific command vocabulary. It exposes no generic HTTP, filesystem or command-execution capability. Account credentials are not passed into JavaScript.

Native REST JSON has a 4 MiB body limit and a pre-parser nesting limit. Tunnel messages are limited to 4 MiB, outgoing instructions to 1 MiB, and bridge messages to 2 MiB. These per-message limits do not guarantee a total-memory/CPU bound against a continuously malicious peer. Protocol parsing and images still depend on the official renderer and WebView. A server can display deceptive remote content.

Clipboard actions are explicit and bounded; paste preserves focus and sends a supported shortcut after stream submission. Acknowledgement does not prove application insertion. File operations use Android document pickers and advertised stock capabilities, bounded chunks/backpressure and a 2 GiB limit. Download names are sanitized and upload names receive unique suffixes. Provider refusal can prevent partial-download deletion; partial remote uploads can remain. Filenames are never treated as local filesystem paths.

The exported launcher does not consume login URLs or arbitrary remote-operation intent extras. The service/startup provider are not exported. AndroidX's exported profile-install receiver requires signature-level DUMP permission. Notification intents are explicit and immutable. In 1.0.14, Disconnect is bound to a fresh process-local session identifier and obsolete actions are cancelled/rejected. Background/focus loss releases input; survival through OS termination/network loss is not guaranteed.

Credential screens retain screenshot protection. Legacy backup and device/cloud transfer rules exclude app data. No microphone, broad storage, overlay, telemetry or credential-export capability is introduced.

## Dependencies and builds

The runtime inventory contains 64 pinned Maven coordinates. A December 2026 OSV query reported no known advisories for those exact versions. The wrapper JAR/distribution checksums match official Gradle 9.6.0 values; all 35 bundled Guacamole module bodies match the official 1.6.0 source archive. Required notices are retained. This does not cover unknown flaws, every transitive build tool, Android/WebView or server components.

Two build/test advisories were separately assessed. Test-only JSON-java is updated to 20260719 for CVE-2026-59171. That Maven library is absent from the normal APK, which uses Android's JSON implementation. CVE-2026-53914 concerns KAPT incremental-cache deserialization. This project does not apply KAPT or run annotation-processing tasks, and does not configure a shared/remote build cache. Do not import untrusted caches or treat this assessment as clearance to add KAPT without reviewing the advisory.

Hosted CI uses an ephemeral GitHub-hosted runner, read-only repository permissions, commit-pinned actions, disabled checkout credentials, no pull_request_target, no production signing secrets and no artifact upload/release automation. PR code still executes in the check job; review workflow changes. Signing stays local. The inherited certificate has a generic development subject; retaining it preserves update compatibility. Future distribution/signing policy remains an owner decision.

## Evidence and limits

Controlled tests cover wrong-origin redirects, oversized/nested responses, gateway signature/scope/tamper/expiry/cancellation, storage scope/tamper/missing-key recovery, stale authentication, WebView resource/navigation/origin restrictions and obsolete notification actions. Tests use synthetic credentials and an isolated package. Hardware-specific permanent key invalidation is inspected separately from the exercised missing-key and tampered-ciphertext cases.

Fixture gateway tests are not real Cloudflare/IdP acceptance. File fixtures are not real-server transfer proof. Emulator results do not prove physical-device behavior. Continuous caret following is experimental and off by default. The owner reported completing phone verification and accepted the exact 1.0.14/code 27 APK on 8 December 2026. This does not establish individual provider, transfer, tablet or compatibility results. The owner approved licensing and accepted the specifically documented retained historical author-email exposure for publication. This is not a claim of provider-side erasure or acceptance of other vulnerabilities. Public-only vulnerability reporting must be enabled and verified during the authorized transition.

References: [Android Keystore](https://developer.android.com/privacy-and-security/keystore), [WebView bridge risks](https://developer.android.com/privacy-and-security/risks/insecure-webview-native-bridges), [Android backups](https://developer.android.com/identity/data/autobackup), [Guacamole security](https://guacamole.apache.org/security/), [Cloudflare CLI](https://developers.cloudflare.com/cloudflare-one/tutorials/cli/), [KAPT fix](https://github.com/JetBrains/kotlin/commit/bf51df665b458fda7c3eaf436c4d88dc119d7ec6), [JSON-java advisory](https://github.com/stleary/JSON-java/security/advisories/GHSA-ghc9-756g-vrcv), [Actions hardening](https://docs.github.com/en/actions/security-for-github-actions/security-guides/security-hardening-for-github-actions).
