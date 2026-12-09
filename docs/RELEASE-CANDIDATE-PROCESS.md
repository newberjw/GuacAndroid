# Candidate verification and release process

Private prerelease publication and public distribution are separate decisions. The owner has reported completed phone verification and accepted the exact 1.0.14/code 27 APK, and has authorized the existing repository's public transition after the remaining requirements pass. Apache-2.0 / Copyright 2026 newberjw is approved. On 9 December 2026 the owner explicitly accepted the known retained historical author-email exposure and directed publication while the provider cleanup request remains open. This is risk acceptance, not a claim of erasure. Keep the Project board private throughout. Retain the original signing identity, package, tag and APK bytes.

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

1. Record owner acceptance against the exact APK hash. For 1.0.14 this gate is satisfied by the owner's report on 8 December 2026; do not invent individual test results or request repeat acceptance. New application changes require a new identified candidate and affected checks.
2. Recheck exact source/history, issues, PRs, Actions metadata/logs/artifacts, release materials and APK. Resolve material privacy findings and confirmed critical/high security issues. Removing branch reachability does not remove GitHub cached commits or PR references; use the supported provider process and recheck with valid access. Never infer removal from an authentication failure.
3. Obtain explicit license and public copyright-attribution approval. General publication authorization does not choose a license. Preserve third-party licenses/notices. A license approved after the immutable release tag must explicitly identify the covered version, tag/source commit and APK hash, explain the older pending-license text in generated archives, and accompany the release as separate approved material. Do not move a published tag to change its license file or claim later documentation produced earlier APK bytes.
4. Review the documentation-only preparation PR and require its relevant hosted CI. Verify the original APK hash, size, manifest/package/version and signer without rebuilding. Keep production signing outside hosted CI. Review public-PR workflow permissions, fork approvals and absence of production secrets; no self-hosted private development runner.
5. Once privacy and licensing are resolved, change only the existing repository to public. Enable GitHub Private Vulnerability Reporting immediately through Settings → Security and quality → Advanced Security, or the supported repository API. Verify the enabled flag and Report a vulnerability route against SECURITY.md. This feature is public-only; do not demand impossible private-repository enablement or advertise an unavailable form as working.
6. Promote the existing v1.0.14 release from prerelease to normal/Latest, with the approved notes/license material. Preserve the tag, normal APK and its checksum. Keep previous asset bytes in private recovery before an explicitly reviewed notes update; never replace the accepted APK.
7. From an unauthenticated view verify repository/release/source access and the private reporting entry point. Download the public APK and recheck hash, size, package/version and signer. Verify the Project board remains private. If reporting enablement or another transition step fails, stop promotion and record the exact state; do not conceal it.

Real-provider, real-server-transfer and broader device results remain bounded by recorded evidence. Owner acceptance is not universal compatibility verification. Public authorization is already granted for this transition; licensing and privacy decisions must not be bypassed by that authorization.

Daily workflow: **main → Fetch/Pull → focused branch → review and commit → push → PR → review checks → merge → pull main**. Preserve newer unmerged application work when continuing a candidate.
