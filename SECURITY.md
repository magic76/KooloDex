# Security

Report suspected vulnerabilities privately through [GitHub private vulnerability reporting](https://github.com/magic76/crew-helper/security/advisories/new) if enabled. If that is unavailable, contact the maintainer through GitHub without posting the vulnerability or sensitive evidence in a public issue. Do not disclose credentials or other users' information.

Include affected version, reproduction steps, expected and actual behavior, and a redacted trace if useful. Test on accounts and devices you control.

Important boundaries:
- Gemini output is not authorization. Runtime checks and verifies device actions.
- Sending requires explicit current user authorization; automation must not bypass Android permissions.
- The internal loopback bridge is not a public remote-control endpoint.
- Accessibility access and screenshots can expose sensitive content. Redaction and safety rules are not a complete security guarantee.
- Use a trusted signed build, your own API key, and revoke access when not needed.

Security reporting is not a promise of a particular response time or support SLA.
