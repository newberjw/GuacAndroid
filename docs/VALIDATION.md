Current candidate: [1.0.14 release verification](RELEASE-VERIFICATION-1.0.14.md), with unchanged layout evidence from [1.0.13](SIGN-IN-LAYOUT-1.0.13.md). Everything below is historical initial-release evidence, not current release status. Earlier maintenance results remain linked for provenance.

# Local release validation — 2026-10-10

Proposed version **1.0.0**, versionCode **9**. Independent source tree; production package `dev.guacandroid`. Release preparation is complete enough for owner review, not public distribution approval.

## Results

| Check | Result | Scope |
|---|---|---|
| Clean public-source build | PASS | Debug and unsigned release; documented SDK/JDK/wrapper, no private local.properties or machine scripts |
| Kotlin unit tests | PASS | 27 tests in debug, release and non-debuggable releaseCheck configurations |
| JavaScript tests | PASS | 32 renderer-glue, gesture, coordinate, key and audio checks |
| Android lint | PASS with warnings | Zero errors; 28 warnings: 15 dependency/tool-version advisories, 12 UseKtx suggestions, 1 ModifierParameter suggestion; no checks suppressed |
| Isolated release installation | PASS | Non-debuggable `dev.guacandroid.releasecheck`, temporary test signing; existing development package untouched |
| Emulator instrumentation | PASS | Seven classes, each in a separate instrumentation process; synthetic HTTPS/WebSocket fixture |
| Smaller display/larger text | PASS | 720×1600, 320 dpi, font scale 1.3; profile/About/controls/navigation; restored original settings afterward |
| Default display | PASS | API 37 emulator, 1080×2400, 420 dpi; portrait and landscape, keyboard and system-bar transitions |
| APK structure/security checks | PASS | Production metadata, permissions/exported components, backups, HTTPS-only resources, notices, official JS hash, all four ABIs |
| Public source/APK privacy scan | PASS | No matches for the private identifiers, key/token patterns or machine paths checked; not an absolute guarantee |
| Dependency review | PASS within scope | License evidence/checksums for 64 runtime coordinates; OSV returned no known advisories at review time |
| Cold launch/log review | PASS | One emulator cold launch measured 726 ms; no GuacAndroid routine output or AndroidRuntime error in the filtered launch log; not a device benchmark |
| Real-server release login and desktop | BLOCKED | Owner participation needed; no credentials extracted. Prior development success is not a new release test |
| Final physical phone | BLOCKED | Owner checklist required, especially GPU/insets/touch feel |
| Final permanent signing/publication | BLOCKED | Owner approval, key/recovery decisions, license/identity/repository choices |
| Unmodified stock-server matrix | NOT TESTED | No authorized stock instance provisioned; bundled library is official Guacamole 1.6.0 |
| Fresh live clipboard round trip/audio | NOT TESTED | Clipboard UI/parser inspected; PCM player tested synthetically, not real RDP audio or speaker audibility |
| Android 8–16 hardware/OS matrix | NOT TESTED | Minimum API is declared 26; this pass used the existing API 37 emulator |
| GitHub-hosted CI | NOT TESTED | Workflow prepared and constituent commands run locally; no remote created/pushed |
| Long battery/memory soak | NOT TESTED | Lifecycle/tunnel cleanup exercised; no claim of formal leak/performance certification |

No unresolved blocking automated failure remains. Early failures were retained privately and investigated: fixture restart/port lifetime, shared test-process state, stale/scrolling accessibility bounds, a capped event buffer, and tests expecting debug-only controls. The documented helper isolates classes and fails on any failed result. Debug viewport controls remain absent from release.

## What the emulator tests actually cover

- **ChromeLifecycleTest:** system bars/insets, floating-control drag and no click-through, rotation, background/focus input release, cancel/confirm disconnect, reconnect, source switching, permission denial versus account expiry, explicit logout/token revocation.
- **ProtectedStorageTest:** encrypted remembered authorization, store recreation, scope/expiry rejection and Forget.
- **RecordingRegressionTest:** native/CSS dimensions; fixed 2560×1440 and 1920×1080 plus auto resize; Fit/Fill/Actual; inverse pointer mapping to all corners; system bars, IME, controls overlay, rotation; preserved account across desktop closure/activity replacement; no duplicate live tunnel.
- **ReleaseReadinessTest:** profile create/edit/delete/persistence; invalid HTTP URL and wrong credentials; HTTPS fixture login/unreachable host; About/licenses; release WebView restrictions; all five panels; cancel/confirm disconnect and explicit logout. Repeated at 130% font size on the smaller viewport.
- **RenderingAudioTest:** actual composited bottom pixels, CSS/device-density geometry, official PCM player negotiation/ACK/mute/unmute/close. Synthetic raster and stream only.
- **TrackpadGestureTest:** real Android multi-touch through the unchanged Apache helper; pinch in/out, scroll, two-finger/toolbar right-click, drag release, trailing-finger suppression, inverse coordinates, pointer resumption; portrait/landscape, one tunnel, no zoom-induced remote resize.
- **ViewportIntegrationTest:** floating placement, pointer speed, direct/pan/trackpad controls, 1280×720/1920×1080/auto modes, keys/IME/punctuation/special keys/modifier release, confirmation, diagnostics copy in landscape and reconnect/disconnect.

After the final tab-only accessibility adjustment, the profile/panel and full geometry/navigation regression were repeated, including the smaller-screen run. The normal layout remains a five-tab row; larger text uses measured rows without splitting words or reducing touch targets. Screenshots show only deliberately synthetic content.

## Compatibility boundaries

Preserved official Guacamole renderer and native API/WebSocket transport; no server change or companion. The current product has **WebSocket only**, and its present UI exposes **sticky modifiers** (internal one-shot logic remains unit-tested). This pass did not add an HTTP fallback or restore an older modifier-mode selector. Guacamole MFA/SAML/OIDC submission and arbitrary identity gateways are not supported. The specific Cloudflare flow still needs a fresh owner-driven live release check.

See [phone checklist](PHONE-CHECKLIST.md), [security review](SECURITY-REVIEW.md), [signing/migration](SIGNING.md) and [release gate](../RELEASE_CHECKLIST.md).
