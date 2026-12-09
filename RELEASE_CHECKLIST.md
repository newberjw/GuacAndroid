# Release checklist

The canonical procedure is [Candidate verification and release process](docs/RELEASE-CANDIDATE-PROCESS.md). Current results belong in [1.0.14 verification](docs/RELEASE-VERIFICATION-1.0.14.md); older candidate notes are historical evidence.

- Verify exact source/history, hosted content, artifact bytes and original signer.
- Resolve material privacy findings and confirmed critical/high security issues before release.
- Review/merge only necessary refs through the branch/PR/CI workflow. Keep the repository private while unresolved gates remain; keep the board private permanently unless separately authorized.
- Prepare and inspect a draft, checksum, normal APK, notes and generated source archives.
- Without recorded phone acceptance, publish only an authorized private prerelease.
- Download the uploaded APK and independently verify hash, size, package, version and signer.
- Owner-reported acceptance of the unchanged 1.0.14/code 27 APK and public-publication authorization are recorded. Do not infer individual tests or re-request acceptance.
- Before public visibility, resolve retained hosted identity copies by verified cleanup or explicit informed owner acceptance, approve licensing/attribution, and complete the exact-final review and CI. The 1.0.14 owner decisions are recorded; provider cleanup is not claimed.
- During the public transition, immediately enable and verify GitHub Private Vulnerability Reporting, then promote the existing release. Do not require its public-only form to work while private.
- Accompany the immutable v1.0.14 tag with approved license/provenance material identifying the covered code/APK; never move the tag or rebuild to change documentation.
- Verify unauthenticated repository/release/source/APK access and the unchanged signer; keep private reports/recovery material and the board private.

No debug/ReleaseCheck artifacts, signing secrets, reports or private recordings are release assets. For 1.0.14 the owner approved Apache-2.0 / Copyright 2026 newberjw and accepted the known retained historical author-email exposure. Support cleanup remains separate from publication; do not claim that risk acceptance erased the data.
