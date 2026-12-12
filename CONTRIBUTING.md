# Contributing

Contributions to voice interaction, Android Runtime reliability, accessibility, App Skills and safety are welcome.

- Open an issue with the observed behavior, Android version, device model and reproducible steps. Avoid personal screen contents, API keys, messages and unredacted logs.
- Keep changes focused. Prefer deterministic Runtime checks and existing abstractions over new model orchestration layers.
- Preserve explicit authorization for sensitive actions and independently verify outcomes. Do not weaken safety gates or tests to make a change pass.
- Run the commands in [README](README.md), including the replay tests and Android build. Include the results and device-test status in your PR.
- Add regression tests for behavioral changes; document dependency additions and their licenses.
- Never commit credentials, signing keys or personal recordings. Report vulnerabilities privately as described in [SECURITY](SECURITY.md).

Project-authored contributions are submitted under the repository's MIT license.
