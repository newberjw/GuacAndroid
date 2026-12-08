# Security reporting

Use **GitHub Private Vulnerability Reporting** when its Report a vulnerability form is enabled: [report privately](https://github.com/newberjw/GuacAndroid/security/advisories/new). This sends a confidential report to repository maintainers rather than creating a public issue. GitHub sign-in may be required. Never put exploit details, credentials, private server addresses or remote content in public issues, PRs or discussions.

**Transition status:** the repository is still private while licensing and retained-history privacy requirements are resolved. GitHub documents this reporting feature for public repositories, and the form is not yet verified as available here. The maintainer will enable it immediately on the authorized public transition and verify it before promoting v1.0.14. If the form is unavailable, do not submit sensitive details through an alternative public surface; wait for a verified confidential route. No unmonitored email address or response-time guarantee is offered.

In the private form, include app/Android/WebView versions, practical impact and a minimal reproduction using disposable data. Do not include real passwords, cookies, tokens, private keys or personal remote-screen content. Do not test another person's server without permission. Coordinate disclosure with the maintainer. Normal non-sensitive bugs belong in Issues.

## Supported versions

Security fixes target the latest published release; during this transition that is the owner-accepted 1.0.14/code 27 candidate. Older development candidates have no backport commitment. A newer update may be required for a correction. No support SLA is promised. Install only an original-signer update identified by the maintainer. Keep Android/System WebView and the Guacamole server updated; the app cannot patch guacd or remote-server vulnerabilities.

See [security model](docs/SECURITY-REVIEW.md), [privacy](PRIVACY.md) and [release gates](docs/RELEASE-CANDIDATE-PROCESS.md). Scanners and tests do not establish an absolute absence of vulnerabilities.
