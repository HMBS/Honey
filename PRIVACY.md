# Privacy policy (draft)

_Last updated: 2026-11-22_

Honey (AiChat V2) is a local-first AI chat and shopping client. This draft is
provided so the project can be published and reviewed; replace the contact
details and hosting statements before a store release.

## What the app stores on your device

- Chat threads, messages, attachments (as extracted text) and generated titles,
  in a SQLCipher-encrypted Room database.
- Provider API keys, OAuth tokens and the database passphrase, in
  Keystore-backed encrypted preferences.
- Wallet display metadata (card brand, last four digits, expiry, cardholder),
  payment receipts and x402 settlement records.
- App settings such as theme, provider selection, endpoints and limits.

Android cloud backup and device transfer are disabled. The encrypted vault and
database are excluded from extraction rules in any case.

## What leaves your device

- **Model requests** go directly to the provider you configure (OpenAI,
  Anthropic, Gemini, Azure OpenAI, DeepSeek, Moonshot, MiniMax, Groq,
  OpenRouter, Ollama, LM Studio, a custom OpenAI-compatible server, or your own
  Hermes Agent gateway). The provider's own privacy policy applies.
- **Shop requests** go to the storefront and MCP server you configure, and to a
  Stripe test backend when you start a checkout. The basket is re-priced by that
  backend; only a publishable test key and a PaymentIntent client secret are
  returned to the app.
- **x402 demo payments** are signed locally and broadcast to the configured
  facilitator/network. The private key never leaves the device and is kept in
  memory only by the debug signer.
- **Speech** goes to the speech provider you select (Android's built-in
  recognizer — on-device when the language pack is available, otherwise the
  device's speech service — or OpenAI/Deepgram if you add a key and choose them).

There is no analytics SDK, advertising SDK, crash reporter, or account system in
this repository.

## Permissions

- `INTERNET` / `ACCESS_NETWORK_STATE`: provider, shop and payment requests.
- `RECORD_AUDIO`: dictation and voice mode, only while the microphone is active.
- `VIBRATE` / `WAKE_LOCK`: voice-mode feedback and keeping a turn alive.
- `USE_BIOMETRIC`: optional app unlock and payment consent (Android Keystore).
- `NFC` is merged from the Stripe SDK and is not used by app code.

## Retention and deletion

Chats and attachments can be deleted in the app. The Data & privacy screen can
remove all API keys, tokens, chat history, wallet metadata and settings, which
clears the encrypted stores. Uninstalling the app removes the app sandbox.

## Contact

Open an issue in the repository, or use the private channel in
[SECURITY.md](SECURITY.md) for security or privacy reports. Replace this section
with the maintainer's privacy contact before publishing to a store.
