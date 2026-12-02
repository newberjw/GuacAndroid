# Security reporting

Do not report exploitable vulnerabilities or credentials in public issues.

This repository is currently private. No personal contact address or externally accessible vulnerability-reporting channel has been approved. Before public release, the maintainer must enable GitHub Private Vulnerability Reporting and test its **Security → Report a vulnerability** form. If that channel is unavailable, request an agreed private channel without posting exploit details or sensitive data. Ordinary development issues must remain sanitized even in this private repository.

Include the app version, Android/WebView versions, impact, reproducible steps against a sanitized server, and the smallest non-secret evidence needed. Do not include real URLs, tokens, passwords, private keys, private remote content or unredacted network captures. Coordinate disclosure with the maintainer; no guaranteed response SLA is offered.

Only the initial approved public version will be supported at launch. Keep Android System WebView and the Guacamole server updated. The application cannot patch server/guacd vulnerabilities. See [privacy](PRIVACY.md) for storage and trust boundaries, including opt-in AES-GCM password storage. The credential scope includes profile, full normalized URL and username; API redirects are not followed. Legacy backup, cloud backup and device-transfer exclusions cover the new private preferences. Report any credential isolation, plaintext persistence, automatic retry or logout-suppression defect privately. Security review and automated scanners do not prove absence of vulnerabilities.
