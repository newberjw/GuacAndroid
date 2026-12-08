# Release checklist

The canonical procedure is [Candidate verification and release process](docs/RELEASE-CANDIDATE-PROCESS.md). Current results belong in [1.0.14 verification](docs/RELEASE-VERIFICATION-1.0.14.md); older candidate notes are historical evidence.

- Verify exact source/history, hosted content, artifact bytes and original signer.
- Resolve material privacy findings and confirmed critical/high security issues before release.
- Review/merge only necessary refs within the authorized private workflow; keep repository and board private.
- Prepare and inspect a draft, checksum, normal APK, notes and generated source archives.
- Without recorded phone acceptance, publish only an authorized private prerelease.
- Download the uploaded APK and independently verify hash, size, package, version and signer.
- Before public visibility, complete phone acceptance, a fresh exact-final audit, historical identity/privacy and licensing decisions, a verified vulnerability-reporting route and explicit owner approval.

No debug/ReleaseCheck artifacts, signing secrets, reports or private recordings are release assets. A private release is not approval to make the repository public.
