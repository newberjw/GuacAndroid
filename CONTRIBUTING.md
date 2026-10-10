# Contributing

Before public contributions open, the maintainer must approve the project license and publish the canonical repository. See LICENSE and RELEASE_CHECKLIST.md.

For bugs, state Android/WebView/app versions, protocol and authentication type, expected behavior, exact reproduction and whether it occurs in the stock web client. Use non-secret examples. Do not upload actual server URLs, credentials, tokens, computer names or screenshots of private desktop content. Use private reporting for security issues.

Keep changes focused. Preserve stock Guacamole compatibility, the official bundled renderer, origin-restricted bridge, single input path and explicit session teardown. Never introduce certificate bypasses, wildcard bridges or server modification requirements. Kotlin/Compose is the native shell; JavaScript glue stays separate from unmodified upstream code. Use existing formatting and clear names.

Run the wrapper's unit tests/lint/build plus `node --test tests/*.test.cjs`. Add regression tests for changed behavior, and record actual emulator/server/device coverage honestly. Test fixtures are deliberately synthetic. Do not use arbitrary live remote applications for input tests. Include upstream license/provenance for added code or dependencies and update notices. Do not commit local SDK settings, caches, keys, passwords, diagnostics or personal screenshots.

Pull requests should explain the problem, changed behavior, risks and validation. Large feature changes should first be discussed in an issue. Do not copy branding or assets from proprietary remote desktop clients.
