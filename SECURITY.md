# Security reporting

Do not report exploitable vulnerabilities or credentials in public issues.

Before publication the maintainer must enable GitHub Private Vulnerability Reporting for this repository and test its **Security → Report a vulnerability** form. That is the intended private reporting channel; it is not yet available in this local preparation. No personal contact address has been approved. If private reporting is unavailable after publication, open a generic issue requesting a private channel without describing the vulnerability or sharing sensitive data.

Include the app version, Android/WebView versions, impact, reproducible steps against a sanitized server, and the smallest non-secret evidence needed. Do not include real URLs, tokens, passwords, private keys, private remote content or unredacted network captures. Coordinate disclosure with the maintainer; no guaranteed response SLA is offered.

Only the initial approved public version will be supported at launch. Keep Android System WebView and the Guacamole server updated. The application cannot patch server/guacd vulnerabilities. See [privacy](PRIVACY.md) for storage and trust boundaries, including opt-in AES-GCM password storage. The credential scope includes profile, full normalized URL and username; API redirects are not followed. Legacy backup, cloud backup and device-transfer exclusions cover the new private preferences. Report any credential isolation, plaintext persistence, automatic retry or logout-suppression defect privately. Security review and automated scanners do not prove absence of vulnerabilities.
