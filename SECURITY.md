# Security Policy

Thank you for taking the time to review KeePassDX. Secure software is a collaborative effort, and we truly value the security community's help in safeguarding our users' data. We aim to respond quickly to reports and recognize the efforts of those who help us improve.

## Reporting a Vulnerability

KeePassDX believes in transparency. We maintain a record of discovered and patched vulnerabilities to communicate potential impacts to our users, build a relationship of trust, and thank the contributors who help keep our tools secure.

If you discover a security vulnerability, **please do not disclose it through public channels or GitHub issues.** Private reporting allows us to investigate the issue, develop a fix, and protect users before technical details become public.

Instead, please report vulnerabilities using the ["Security and quality / Report a Vulnerability"](https://github.com/Kunzisoft/KeePassDX/security/advisories/new) button on the KeePassDX GitHub repository.

### What to Include in a Report

To help us investigate your report efficiently, please include as much of the following information as possible:
 * A description of the vulnerability and its potential impact.
 * The affected KeePassDX version.
 * The Android version and relevant device information.
 * Steps to reproduce the issue.
 * A proof of concept or supporting evidence, if available.

Please avoid including real passwords, private databases, or other sensitive personal information in your report.

## Our Process

 * **Triage:** We conduct an impact assessment to evaluate the severity of the vulnerability.
 * **Fix:** A patch is developed and tested.
 * **Release:** A version containing the fix is released.
 * **Disclosure:** As soon as a fixed version is publicly available, we coordinate the disclosure with the reporter, taking into account the availability of the update through the various distribution channels.

After submitting a report, you will receive updates on the progress of the investigation and may be contacted for further details.

Reports that do not qualify as security vulnerabilities will be closed or converted into regular issues.

For vulnerabilities found in third-party libraries, please contact their maintainers directly, unless the issue directly affects KeePassDX, in which case please report it to us.

### CVE Reporting Policy

We believe that security vulnerabilities should be documented and made publicly accessible. Transparency helps users understand potential risks, allows developers to learn from security issues, and strengthens the open-source ecosystem.

Researchers are encouraged to coordinate CVE requests and public disclosure with the KeePassDX team whenever possible. This helps prevent duplicate assignments, incorrect vulnerability reports, and premature disclosure of security-sensitive information.

Please refrain from requesting a CVE to a Common Vulnerabilities and Exposures (CVE) Numbering Authority (CNA) before confirming the security vulnerability with the KeePassDX team.

Our goal is to make security information publicly available while giving users a reasonable opportunity to obtain a patched version.

If we do not respond to your report within 30 days, this restriction no longer applies.

## Security History

Security updates are provided for the latest stable release. We strongly recommend that users keep KeePassDX updated to the latest available version.

Thank you to all the contributors who help keep open-source applications secure. =(^.‿.^)= ❤

| Patched Version | Affected Version | Issue | Severity | Thanks |
| :--- | :--- | :--- | :--- | :--- |
| 4.6.1 | < 4.6.1 | Broadcast receiver unwanted call | Medium | @xcyraxx |
| 4.6.1 | < 4.6.1 | [Bouncy Castle 1.84 (CVE-2026-8763, CVE-2026-13506)](https://github.com/Kunzisoft/KeePassDX/issues/2844) | Low | @JonMusker |
| 4.6.0 | < 4.6.0 | Insensitive substring app signature | Medium | @xcyraxx |
| 4.6.0 | < 4.6.0 | Extraction from Autofill workflow | High | @xcyraxx |
| 4.5.3 | > 4.4.0beta01 < 4.5.3 | [32 zero-bytes Keyfile](https://github.com/Kunzisoft/keepassdx/wiki/Opening-Error#bug) | Medium | @Selaron |
| 4.4.0 | < 4.4.0 | [AI Security Audit](https://github.com/Kunzisoft/keepassdx/issues/2480) | Low - High | @xhqing |