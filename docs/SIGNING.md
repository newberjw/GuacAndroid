# Signing and update compatibility

Android installs/updates APKs only when signature rules are satisfied. Public APK distribution needs a permanent owner-approved signing key. Losing that key can prevent updates to installed copies; a higher versionCode alone does not bypass signature checks. Store encrypted offline backups, record the certificate fingerprint, keep recovery instructions separately, and never commit or upload the private key/password.

The owner identified the signed normal 1.0.0 artifact from the existing project as the installed baseline. Its certificate SHA-256 is `c527d0eafe4272c0e9c90903a49a8b179a83be718cd0262f3357343a2187062f`. It is the legacy development certificate already used by that non-debuggable release build. Current candidates preserve this exact identity and package rather than generating or substituting a key. A future signing-policy change is outside this patch; do not replace the key or require an uninstall to apply this update. `assembleRelease` is unsigned by default. For the existing approved signing identity, supply `GUAC_RELEASE_STORE`, `GUAC_RELEASE_STORE_PASSWORD`, `GUAC_RELEASE_ALIAS`, and `GUAC_RELEASE_KEY_PASSWORD` in a private process environment, not command-line passwords, source or shared logs. The distribution signing config is selected only when the store variable is present. Clear those environment values after building; do not expose them in CI for untrusted pull requests.

The isolated `releaseCheck` variant has package `dev.guacandroid.releasecheck`, is non-debuggable, and permits only a local test CA for the emulator host through its separate resource overlay. Its temporary certificate, package and trust override make it **NOT FOR DISTRIBUTION**. It can be installed beside the existing development app without touching that app's data. It is not proof that a final production signature has been tested.

The production package remains `dev.guacandroid`. This patch must update the existing install directly. Do not substitute a different key, uninstall, or clear data to bypass an update error. Any future certificate rotation requires a separately planned, compatible signing lineage; it is not part of this patch. Never copy Guacamole tokens or encrypted Cloudflare/password records between packages. Android backup is deliberately disabled.

The current candidate is 1.0.14 / code 27. Increment versionCode for each distributed update. Its predecessor 1.0.13 / code 26 remains archived with unchanged bytes. The certificate subject is the inherited generic Android Debug identity; the normal APK is non-debuggable. The original identity is retained for compatibility, not replaced to change certificate metadata. Future signing policy remains an owner decision.

Verify a signed APK with `apksigner verify --verbose --print-certs APK`, compare its certificate SHA-256 above, and run `python tools/verify-apk.py APK`. The structural verifier checks the source version, package, flags, backup/trust rules, assets and ABIs; it is not a complete privacy audit. On Windows it invokes official SDK Java entry points to handle SDK paths containing spaces.

Publication/tagging requires the applicable authorization and completed [release gates](RELEASE-CANDIDATE-PROCESS.md). A private prerelease does not authorize public visibility.

Reference: https://developer.android.com/studio/publish/app-signing
