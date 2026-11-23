# Contributing

Thanks for helping improve Honey. This document covers the local workflow and
the rules that keep the project safe to publish.

## Before you start

- Read [SECURITY.md](SECURITY.md). Do not open public issues for vulnerabilities.
- By contributing you agree that your contribution is licensed under the
  [Apache License 2.0](LICENSE) and that you have the right to submit it.
- Be respectful; see [CODE_OF_CONDUCT.md](CODE_OF_CONDUCT.md).

## Requirements

- JDK 17
- Android SDK with API 36 platform/build tools
- Node.js 22+ for `tools/stripe-test-server`
- Python 3.10+ only for the optional x402 demo server

Create `local.properties` with your SDK path (it is gitignored):

```properties
sdk.dir=/path/to/Android/Sdk
```

## Build and test

```bash
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
./gradlew :app:lintRelease
```

The CI workflow runs the unit tests, lint, and a secret scan on every push and
pull request. Fix lint regressions rather than suppressing them.

## Secrets and private data

The repository must not contain:

- API keys, OAuth tokens, Stripe keys, wallet private keys or mnemonics
- signing keystores (`*.jks`, `*.keystore`) or `keystore.properties`
- `.env` files, device flash dumps, or captured network traffic
- personal IP addresses, deployment hostnames, or e-mail addresses

Use the placeholders in `.env.example`, Gradle properties (`-P...`), or the
in-app Settings screen. If you accidentally commit a secret, rotate it first,
then rewrite the history before opening a pull request.

The debug APK is for local testing only. Do not attach APKs or screenshots that
contain real credentials, chat content, card data, or personal information.

## Code style

- Kotlin: official style (`kotlin.code.style=official`), Compose-first UI.
- Keep changes small and focused; add tests for behaviour changes.
- Do not add analytics, ad, or tracking SDKs.
- New network calls must use `NetworkClient` (HTTPS by default, debug-only BASIC
  logging). Release builds must not permit cleartext outside the documented
  loopback exceptions.
- Anything that stores credentials must go through `EncryptedPrefs` or the
  Android Keystore; never plain `SharedPreferences`.

## Pull request checklist

- [ ] `./gradlew :app:testDebugUnitTest :app:lintRelease` passes
- [ ] No secrets, `.env`, keystores, firmware dumps, or personal data added
- [ ] Release/debug manifest behaviour is unchanged unless intentional
- [ ] User-visible changes are described in the PR and, when relevant, the README
- [ ] Security-sensitive changes reference the threat model they preserve

## Release signing

Release builds are unsigned in the public tree. Maintainers add a local
`keystore.properties` (gitignored) and Play App Signing out of band. Never
commit a signing key or its passwords.
