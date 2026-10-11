# Maintenance 1.0.2 — stop before publication

- [x] Preserve the working 1.0.1 commit/APK and recoverable Git checkpoint.
- [x] Keep package and original certificate; raise versionCode 10 to 11.
- [x] Build signed release; run unit/JavaScript/lint, lifecycle, gesture and VNC challenge regressions.
- [x] Test a real in-place upgrade preserving existing profiles/settings and decrypting a synthetic saved password.
- [x] Prepare draft release notes and client-only changes; no server changes.
- [ ] Owner phone check: same-session Home/lock/return, notifications, scroll feel, and real laptop VNC password prompt.
- [ ] Explicit owner authorization before push/tag/upload/publication.

The earlier release preparation's license/metadata and broader stock-server matrix decisions are unchanged by this patch. No public repository or external release history was altered.
