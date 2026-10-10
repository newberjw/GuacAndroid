# Release preparation review — 2026-10-10

This is a code/artifact review, not a penetration-test certification or guarantee of absolute security.

## Trust boundaries checked

- Native API requests preserve normalized deployment paths/custom ports, use normal TLS, refuse redirects, and return bounded error messages. Unknown API error types no longer echo server-controlled strings. Token revocation targets only this app's token.
- The supported Cloudflare flow uses an encrypted application-scoped browser transfer, strict signed metadata/JWT validation, and a Keystore-encrypted remembered grant. Origin, path, issuer, audience, type and expiry checks were reviewed and unit-tested. No browser credential/cookie extraction.
- Guacamole passwords and tokens stay in process memory. Profiles contain non-secret settings. Both legacy backup and cloud/device-transfer rules explicitly exclude app data; allowBackup is false. Remote disconnect preserves account state; expiry and logout are separate.
- The bridge accepts only the exact bundled-content origin and main frame, with a bounded, specific command vocabulary. Asset interception is allowlisted. No arbitrary HTTP/filesystem interface, mixed content, file/content access or untrusted-page bridge is enabled.
- Release WebView debugging and viewport development tools are disabled. Routine lifecycle logcat output is gated to debug builds. User-requested diagnostics remain bounded and exclude credentials, server/connection identifiers and clipboard contents. Received text copied locally is marked sensitive for Android clipboard previews.
- The production manifest exports the launcher and AndroidX's profile-install receiver protected by the signature-level DUMP permission. The startup provider is not exported. Permissions are Internet, Android 17 local network, and AndroidX's app-signature internal receiver permission. No overlay, microphone, storage, advertising, analytics or telemetry permission/SDK was added.
- The compiled production network resource trusts system CAs only and denies cleartext. The verification variant's emulator-only CA is absent from the production APK. Four Android native ABIs are packaged.

## Dependencies and provenance

The bundled official Guacamole 1.6.0 JavaScript hash matches the preserved upstream artifact. All 64 resolved Maven runtime coordinates have recorded checksums and license evidence. Apache-2.0/MIT runtime notices and upstream NOTICE files are retained. The 64-coordinate OSV review returned no known advisories; Apache's official security page was also checked. This does not cover unknown vulnerabilities, every build/test tool, Android/WebView updates or the user's server security. Pinned versions were retained rather than performing unrelated upgrades.

Original launcher vector artwork/system fonts were reviewed; no proprietary remote-desktop branding asset was identified. Project copyright/license approval remains an owner decision.

## Privacy inspection and release limits

The independent public tree and decompressed APK entries were scanned for known private identifiers, machine paths, private addresses, credential-like strings and private-key bodies, including UTF-16 encoded strings. No such matches remained. Bundled licenses legitimately name upstream authors. Test source intentionally contains synthetic credentials and published cryptographic test vectors; these are not in the production APK.

The private development history is not part of this repository. Fresh local history uses a neutral preparation identity, not an assertion of final ownership. No remote repository, release tag, public upload or permanent signing key has been created.

Final owner-approved signing/certificate inspection, physical-phone/live-server testing and publication consent remain required. The current unsigned production artifact cannot be installed. The separately packaged verification APK must never be distributed publicly.

References: [Apache security](https://guacamole.apache.org/security/), [Apache license FAQ](https://www.apache.org/foundation/license-faq), [Apache trademark FAQ](https://apache.org/foundation/marks/faq/), [Android app signing](https://developer.android.com/studio/publish/app-signing), [Android backups](https://developer.android.com/identity/data/autobackup), [OSV](https://osv.dev/).
