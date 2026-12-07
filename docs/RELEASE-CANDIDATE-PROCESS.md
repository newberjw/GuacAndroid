# Candidate approval and publication

The existing repository remains private. A candidate build is not permission to publish, upload an APK, merge a branch, rewrite history, or change licensing.

1. Complete local implementation and emulator validation. Identify the source commit, version/code, original signing certificate and exact APK SHA-256.
2. The owner installs that candidate on the physical phone and checks the supplied acceptance list.
3. Address reported issues. Any rebuilt APK is a new, clearly identified candidate; repeat affected tests and owner approval.
4. Audit the exact final source, all intended published history/refs, and packaged APK for private information, credentials, test endpoints and unwanted artifacts. Earlier audit findings and isolated proposed patches remain separate; later changes are not automatically cleared.
5. Resolve the remaining privacy/history (including historical author identity) and licensing decisions.
6. Only after explicit approval, publish the appropriate source and GitHub Release using the approved APK bytes.

## Planned release assets

- The normal, non-debuggable, original-signer `dev.guacandroid` APK, named with version and versionCode.
- `SHA256SUMS.txt` for the exact approved download.
- Release notes with demonstrated changes, compatibility, limitations and validation scope.
- Installation/update instructions: Android 8.0/API 26 or later, current System WebView, sufficient storage, and normal Android approval for installing the downloaded APK. Existing installations must update in place with the same package/signer; do not uninstall to work around an incompatibility.
- Server requirements: trusted HTTPS certificate, stock Guacamole username/password integration and working WebSocket forwarding. Supported Cloudflare Access authorization remains a separate stage. No HTTP-tunnel fallback or universal SSO claim.

Do not publish debug, ReleaseCheck, instrumentation APKs, production signing material, private reports, recordings, lab CA/credentials, runtime files or emulator data as normal download assets. Keep signing local. No hosted production-signing secrets are required by the development workflow.

The daily development flow remains **main → Fetch/Pull → focused branch → review and commit → push → PR → review checks → merge → pull main**. When an unmerged candidate is the latest application baseline, continue from that candidate deliberately; do not lose its fixes by branching from older main. Push, merge and publication require the authorization appropriate to the current task.
