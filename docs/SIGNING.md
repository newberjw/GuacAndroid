# Signing and update compatibility

Android installs/updates APKs only when signature rules are satisfied. Public APK distribution needs a permanent owner-approved signing key. Losing that key can prevent updates to installed copies; a higher versionCode alone does not bypass signature checks. Store encrypted offline backups, record the certificate fingerprint, keep recovery instructions separately, and never commit or upload the private key/password.

No permanent release key exists in this preparation. `assembleRelease` is unsigned by default. To use a separately approved key, supply `GUAC_RELEASE_STORE`, `GUAC_RELEASE_STORE_PASSWORD`, `GUAC_RELEASE_ALIAS`, and `GUAC_RELEASE_KEY_PASSWORD` in a private process environment, not command-line passwords, source or shared logs. The distribution signing config is selected only when the store variable is present. Clear those environment values after building; do not expose them in CI for untrusted pull requests.

The isolated `releaseCheck` variant has package `dev.guacandroid.releasecheck`, is non-debuggable, and permits only a local test CA for the emulator host through its separate resource overlay. Its temporary certificate, package and trust override make it **NOT FOR DISTRIBUTION**. It can be installed beside the existing development app without touching that app's data. It is not proof that a final production signature has been tested.

The production package remains `dev.guacandroid`. A future public key different from the development/debug key cannot directly update an existing development install. Do not uninstall the working phone app until you have recorded its non-secret server display names, HTTPS base URLs and optional usernames privately. There is currently no profile export/import feature. Re-enter those profiles after an explicitly chosen reinstall, or use the isolated verification package alongside the existing app for final tests. Never copy Guacamole tokens or encrypted Cloudflare data between packages; sign in normally. Android backup is deliberately disabled, so do not assume uninstall preserves settings.

Proposed versionName is 1.0.0, versionCode 9 (previous internal code 8). Increment versionCode for every distributed update; use semantic version names for users. Final version/tag and signing are owner approval items.

Reference: https://developer.android.com/studio/publish/app-signing
