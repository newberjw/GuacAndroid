# Security reporting

Use **GitHub Private Vulnerability Reporting** when its Report a vulnerability form is enabled: [report privately](https://github.com/newberjw/GuacAndroid/security/advisories/new). This sends a confidential report to repository maintainers rather than creating a public issue. GitHub sign-in may be required. Never put exploit details, credentials, private server addresses or remote content in public issues, PRs or discussions.

If the reporting form is unavailable, do not post sensitive details through an alternative public surface. An ordinary issue may report only that the confidential reporting route is unavailable, without vulnerability details. No unmonitored email address or response-time guarantee is offered.

In the private form, include app/Android/WebView versions, practical impact and a minimal reproduction using disposable data. Do not include real passwords, cookies, tokens, private keys or personal remote-screen content. Do not test another person's server without permission. Coordinate disclosure with the maintainer. Normal non-sensitive bugs belong in Issues.

## Supported versions

Security fixes target the latest published release; the owner-accepted 1.0.14/code 27 is the initial supported release. Older development candidates have no backport commitment. A newer update may be required for a correction. No support SLA is promised. Install only an original-signer update identified by the maintainer. Keep Android/System WebView and the Guacamole server updated; the app cannot patch guacd or remote-server vulnerabilities.

See [security model](docs/SECURITY-REVIEW.md), [privacy](PRIVACY.md) and [release gates](docs/RELEASE-CANDIDATE-PROCESS.md). Scanners and tests do not establish an absolute absence of vulnerabilities.
