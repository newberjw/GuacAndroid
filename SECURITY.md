# Security reporting

This repository is private. Authorized collaborators can open a **sanitized issue in this private repository** titled “Security report coordination”, addressed to maintainer `newberjw`. State the affected version and broad impact only; request an agreed confidential channel before sharing exploit details. Collaborators and notification recipients can see private issues. An issue is not a secret vault: never post credentials, private server addresses or remote content.

GitHub Private Vulnerability Reporting is documented for public repositories. Its endpoint was unavailable for this private repository when checked in December 2026; the Report a vulnerability form is not advertised as an available channel. Before public visibility, the maintainer must enable and verify that route or approve another confidential contact method. No personal email or response-time guarantee is supplied.

After a channel is agreed, include app/Android/WebView versions, practical impact and minimal reproduction using disposable data. Do not test another person's server without permission. Coordinate disclosure with the maintainer.

## Supported versions

During private prerelease testing, fixes target the latest identified candidate. Older development candidates receive no backport commitment. No stable public release or support SLA is announced. Install only an original-signer update identified by the maintainer. Keep Android/System WebView and the Guacamole server updated; the app cannot patch guacd or remote-server vulnerabilities.

See [security model](docs/SECURITY-REVIEW.md), [privacy](PRIVACY.md) and [release gates](docs/RELEASE-CANDIDATE-PROCESS.md). Scanners and tests do not establish an absolute absence of vulnerabilities.
