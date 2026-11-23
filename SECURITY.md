# Security policy

## Supported versions

Security fixes land on `main`. Only the latest release and the current `main`
are supported. Older tags may receive a backport when the issue is critical and
the fix is small.

## Reporting a vulnerability

**Do not open a public issue for a security problem.**

Use GitHub's private vulnerability reporting:

1. Open the repository's **Security** tab.
2. Choose **Advisories → Report a vulnerability**.
3. Include the affected component (`app`, `tools/stripe-test-server`,
   `tools/x402_resource_server.py`), version/commit, reproduction steps, impact,
   and any suggested fix.

If private advisories are unavailable, contact the maintainers privately through
their GitHub profile. Do not send secrets, full API keys, or customer data; use
redacted examples.

You can expect an acknowledgement within 7 days and a status update within 14
days. Please allow up to 90 days before public disclosure so a fix and release
can ship. We will credit reporters in the advisory unless you ask otherwise.

## Scope

In scope:

- The Android app (`app/`): credential storage, OAuth/PKCE, biometric payment
  consent, network handling, intent/deep-link handling, data at rest, export and
  backup behaviour.
- The Stripe test backend (`tools/stripe-test-server/`): payment authorization,
  consent verification, catalogue re-pricing, CORS and information disclosure.
- The x402 demo resource server and app-side settlement path.
- Supply-chain and build configuration issues that affect released artifacts.

Out of scope:

- The Hermes Gadget SDK under `tools/hermes-gadget-sdk/` (report upstream:
  <https://github.com/Adolanium/hermes-gadget-sdk>).
- Vulnerabilities that require a rooted device, a malicious accessibility
  service, or physical access with an unlocked bootloader.
- Spam or resource exhaustion against a **publicly deployed test backend**
  unless it also exposes data or bypasses payment consent.
- Missing hardening headers with no demonstrated impact, and reports from
  automated scanners without a working proof of concept.

## Handling of test data

This project intentionally ships a Stripe **test-mode** backend and a local
x402 demo. Never use live Stripe keys or a funded wallet. The backend refuses
`sk_live_`/`pk_live_` at startup. Reports that rely on a live key are treated as
a configuration error, not a vulnerability.

## Safe harbor

We will not pursue legal action for good-faith research that follows this
policy, avoids privacy violations and service disruption, and gives us
reasonable time to fix the issue before disclosure.
