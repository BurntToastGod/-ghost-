# Contributing to Ghost

Thank you for helping improve Ghost. Contributions are welcome in source,
documentation, issue triage, and test coverage.

## Before you start

1. Read [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).
2. Build the project with JDK 17 and Android SDK 35.
3. Search existing issues before opening a duplicate.
4. Keep changes focused. Do not alter application behavior only to make
   documentation claims appear true.

## Development setup

```bash
git clone https://github.com/BurntToastGod/-ghost-.git
cd -ghost-
./gradlew assembleDebug --no-daemon
```

Android Studio can also open the repository root and build the `app` module.

## Change workflow

1. Create a focused branch.
2. Make the smallest change that addresses the issue.
3. Update directly related documentation.
4. Run:
   ```bash
   ./gradlew assembleDebug testDebugUnitTest lintDebug --no-daemon
   ```
5. Open a pull request using `.github/PULL_REQUEST_TEMPLATE.md`.

The repository has no current test suite. Add focused JVM or Android tests
instead of treating task success as test coverage.

## Pull request expectations

- Explain the problem and implementation.
- Include screenshots or recordings for UI changes; never present mockups as
  real application output.
- List manual and automated verification performed.
- Document experimental selectors or third-party compatibility limits.
- Do not commit SDK directories, secrets, credentials, signing keys, or local
  Gradle properties.

## Reporting bugs

Use the bug report template and include Android version, device or emulator,
API level, start URL, reproduction steps, expected behavior, and relevant
sanitized Logcat output.

## Community standards

By participating, you agree to follow [CODE_OF_CONDUCT.md](CODE_OF_CONDUCT.md).
