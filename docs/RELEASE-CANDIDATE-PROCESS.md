# Candidate verification and release process

The existing repository and board remain private. Private prerelease publication and public distribution are separate decisions. A build alone is not publication permission. Retain the original signing identity, package and prior APK bytes.

## Prepare and verify

1. Inspect the live candidate and working tree. Continue from the latest application work, which may be ahead of main. Checkpoint affected files and verify an all-ref recovery bundle privately.
2. Run [build/tests](BUILDING.md), affected emulator/stock checks and original-signer in-place upgrade. Record actual results. Never uninstall or clear normal data to force an upgrade.
3. Record the exact build commit, APK version/code, SHA-256, length, package, minimum/target SDK, release flags and signer. App changes require a higher versionCode, new artifact and affected validation. Never silently replace a previous APK.
4. Audit the final tree, reachable history, intended hosted refs, PR/issue/CI/release material, exact APK and attachments. Inspect images/metadata and generated source archives. Keep detailed findings private. A zero scanner count alone is insufficient.
5. Resolve material privacy findings explicitly. A new commit/mailmap cannot erase old personal information. Rewriting history, force-pushing or deleting refs needs separate approval and recovery planning. Do not publish with a confirmed unresolved critical/high vulnerability.
6. Review the complete candidate diff against main, including unmerged revisions. Push only necessary reviewed refs; open a PR, review current checks, and merge within the authorized scope. Never mirror-push recovery/audit refs.

## Authorized private release

After owner authorization and passing gates, prepare a draft targeting the exact reviewed release commit. Use the real version, such as v1.0.14; the first GitHub Release need not be v1.0.0. Inspect matching tags/releases and never move or overwrite one silently.

Without recorded phone acceptance, mark it **prerelease** and list remaining checks. Reverify that repository and board are private. Attach only:

- GuacAndroid-VERSION-CODE-release.apk: normal signed, non-debuggable dev.guacandroid installer.
- SHA256SUMS.txt: checksum for the exact APK.
- RELEASE-NOTES.md: changes, update instructions, compatibility, verification and limitations.

Inspect the completed draft and GitHub-generated source archives before publication. Download the uploaded APK through authenticated access and independently verify bytes/hash, size, package/version and original signer. Record release URL and tag target.

If only docs/tests/tools change after building, record the APK build commit separately from the release commit and verify production inputs are identical. Never claim a later tree produced earlier bytes. Production changes require a rebuild and new provenance.

Do not upload debug/ReleaseCheck/test APKs, signing configuration, reports, recordings, private screenshots, lab CA/credentials, runtime or emulator data. Signing stays local; hosted CI needs no production credentials.

## Before public visibility

1. Owner installs and tests the exact APK on the physical phone.
2. Resolve feedback; a rebuild creates a new identified candidate requiring affected checks.
3. Repeat privacy/security review for the exact final source/history/APK; private-release review is not blanket clearance.
4. Resolve historical identity/privacy, project licensing and future signing policy; preserve third-party notices.
5. Verify a vulnerability-reporting route and obtain explicit public-visibility/publication approval.

Daily workflow: **main → Fetch/Pull → focused branch → review and commit → push → PR → review checks → merge → pull main**. Preserve newer unmerged application work when continuing a candidate.
