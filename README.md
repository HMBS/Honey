

<p align="center">
  <img src="store/assets/bee-mark.png" alt="Honey Bee" width="240">
</p>

<h3 align="center">Your pocket AI that actually gets things done.</h3>

Verified on the test emulator (Android 15): SQLCipher database opening, the three-tab shell,
conversation streaming against a local OpenAI-compatible mock (SSE, Markdown, code blocks, stop/retry),
theme switching, the encrypted credential vault, and the chat-first shop with rich product cards. A
Stripe test-mode payment completes with a biometric-gated, device-signed payment consent that the
backend verifies before creating the PaymentIntent; the same flow was re-run against the deployed
Render backend.

Not verified in the development environment:

- Live provider requests, which require your own API keys and network access.
- Native/cloud speech recognition and TTS playback (no microphone or audio route on the emulator).

## Screenshots

| Home | Voice | Wallet | Settings |
|------|-------|--------|----------|
| ![Home](store/assets/shot-home.webp) | ![Voice](store/assets/shot-voice.webp) | ![Wallet](store/assets/shot-wallet.webp) | ![Settings](store/assets/shot-settings.webp) |

## Features

- **Multi-provider chat**  -  OpenAI, Anthropic, Gemini and Azure OpenAI, plus open-weight hosts (DeepSeek, Moonshot Kimi, MiniMax, Groq, OpenRouter) and local runtimes (Ollama, LM Studio, any OpenAI-compatible server).
- **Live streaming**  -  SSE token streaming with stop, retry, and partial-response persistence.
- **Provider switching in place**  -  change provider or model without clearing the current thread.
- **Markdown rendering**  -  headings, lists, quotes, links, inline code, fenced code blocks, and lightweight syntax highlighting. Code blocks can be copied with one tap.
- **Per-thread settings**  -  system prompt, temperature, and max output tokens.
- **Two-state composer**  -  a single pill with attach, dictation and a honey action button that switches from voice mode to Send as soon as the field has text. Voice mode shrinks the pill and moves to separate mute and close circles for the hands-free loop.
- **Document attachments**  -  attach a PDF or text-based file from the composer; the extracted text is sent with the prompt and shown as a chip in the conversation. Scanned PDFs without a text layer are rejected with a clear message.
- **Token-aware history**  -  approximate token accounting prunes old turns and truncates oversized messages before each request.
- **Voice input**  -  Android `SpeechRecognizer` with continuous listening, partial transcripts, and a live waveform, or cloud transcription from a WAV recording through OpenAI Whisper or Deepgram Nova-3. The hands-free button plays the bundled listening cue at 8.75% app volume with a short vibration once per voice session, before the microphone first opens.
- **Voice output**  -  Android TTS, streamed OpenAI `/v1/audio/speech` PCM, or streamed Deepgram Aura-2 `/v1/speak` PCM, with pause, resume and stop controls inside the reply bubble that is currently speaking.
- **Hands-free loop**  -  microphone → assistant → speech → microphone, with interruption support.
- **Encrypted at rest**  -  API keys and OAuth tokens in Keystore-backed EncryptedSharedPreferences; chat history in a SQLCipher-encrypted Room database.
- **Enterprise SSO-ready**  -  OAuth 2.0 / OIDC authorization-code or implicit callback through Android Custom Tabs (Auth0 configuration stub).
- **Material 3 UI**  -  a dark-first monochrome design system modelled on Linear: `#08090A` canvas, `#0F1011` cards, a white primary accent, a honey `#F4B62B` voice accent, pill controls, a floating three-tab menu bar (Honey · Wallet · Settings), and bundled Inter type. Light and system modes are supported. Tokens live in `ui/theme/`.

## Design system

| Token | Dark | Light |
| --- | --- | --- |
| Canvas | `#08090A` | `#FBFBFB` |
| Card / surface | `#0F1011` | `#F1F1F1` |
| Raised control | `#222324` | `#E9E9E9` |
| Accent | `#FFFFFF` | `#1D1D1D` |
| Honey voice accent | `#F4B62B` | `#F4B62B` |
| Accent container | `#1A1B1C` | `#E9E9E9` |
| Primary text | `#F7F8F8` | `#1D1D1D` |
| Secondary text | `#8A8F98` | `#707070` |

Radii: cards 16dp, bubbles 18dp (one 4dp corner), pills/tab bar 17–28dp, logo 34dp.
Type: bundled Inter (Regular, Medium, SemiBold, Bold) with 28sp semibold screen titles, 15–16sp semibold rows, 14sp body, and 10sp tab labels. Inter is licensed under the SIL Open Font License; the license is bundled at `app/src/main/assets/licenses/Inter-OFL.txt`.

Screens:

- **Honey tab**  -  one conversation surface for normal AI chat and shopping. The tab opens on a fresh conversation instead of the history list. The menu bar stays visible; past threads live in the **Recent chats** menu inside the conversation. Product mentions are routed to the merchant's MCP shelf and answered inline with product cards; ordinary messages continue to the active model provider. A basket bar appears above the composer and opens the age-gated Stripe test checkout. The shelf refreshes whenever the app returns to the foreground, and **⋯ → Refresh shop** reloads it manually.
- **Conversation / New chat**  -  the animated transparent 3D Honey bee (`app/src/main/res/raw/bee_avatar.webp`, with the original static mark as a fallback), left/right bubbles with copy · speak · regenerate, and a two-state composer. The idle bar holds attach, the "Ask Honey" placeholder, a mic that becomes send/stop when needed, and the honey voice-mode button. Voice mode shrinks the bar, shows a mute mic plus a white close circle, and plays a honey-ring Lottie aura behind the bee. The bee loops continuously and the voice-mode aura uses a frame-clock loop, so the aura keeps moving even when the device's animation scale is set to 0. The top bar reads **Honey** with **Powered by: provider** under it when a provider is connected, with the provider name in the app's honey accent yellow, or **LLM provider not connected** when the active provider is not configured. A picked document appears as a removable chip above the field until the message is sent. The disclaimer sits under the field.
- **Wallet**  -  device-local payment methods, a simulated Open Banking connection, monthly and per-purchase spending limits, a freeze control, and a persisted **Recent activity** receipt list. Each completed test payment records the server-priced checkout intent (merchant, line items, age assertion, authorization method, consent nonce and hashes) alongside the Stripe PaymentIntent (final status, amount received, card brand/last four, receipt URL). Tap a receipt to open the full breakdown; long IDs and hashes are selectable. Limits are checked before the Stripe sheet opens; a completed test payment is counted against the monthly budget. When biometric authentication is enabled, the AndroidX Biometric prompt gates payment with a Keystore `CryptoObject` and the app signs a device-bound payment consent that the Stripe test backend verifies before creating the PaymentIntent. Only card brand, last four digits, expiry and cardholder are stored in the Keystore-backed vault; no real card or bank credentials are collected.
- **Settings**  -  a **Models** section (the loaded model when a provider is configured, plus a collapsible provider list with every logo; tapping a provider opens the credential sheet with key, base URL, model pills, live model discovery, SSO and live validation), a **Shop** section for storefront / MCP / Stripe endpoints, a **Security** section for AndroidX Biometric authentication, and a **Preferences** section with Appearance / Voice / Data & privacy / Help sheets. The Voice sheet offers Native, Whisper and Deepgram speech-to-text plus Android, OpenAI and Deepgram text-to-speech, with an encrypted Deepgram key field and live key test.

## Shop

The Honey tab doubles as the chat-first counter for the Merchant
Merchant agent shop at [shop.example.com](https://shop.example.com). The live shelf
is discovered through the merchant's MCP server
(a companion `Agentic-Commerce` project, not included here) using the
`list_products` tool. Ordinary
messages go to the active model provider; lines that mention a product, the
shelf, a basket or a purchase are answered locally by a deterministic assistant
from the MCP shelf, so shopping does not need a model provider. Free-text that
the local assistant does not recognise is sent to the MCP `search_products` tool
before falling back to the generic hint.

- **Prompt chips**  -  the five openers from the ace-android commerce workspace
  ("What's on the shelf?", "Coffee and chocolate", "Anything under €20?",
  "I'd like the Barolo", "What's in my basket?") sit above the composer and send
  a chat turn. They hide while the basket is non-empty and return when it is
  cleared. Shelf, product and under-€20 questions answer with product cards.
  Softer requests wait for the Add button, while explicit commands such as
  "add the coffee to my basket" add the matched lines immediately.
- **Rich product cards**  -  answers can carry a horizontal row of cards with the
  shelf image (SVG decoded by Coil), category, description, price, stock state
  and an Add button. A card shows ×N once the line is in the basket. There is no
  product grid; cards only appear inside responses.
- **Free text**  -  name a product ("the gyuto"), ask for honey or wine, ask what's
  under €20, or ask what's in the basket. The assistant matches the live
  catalogue and offers cards. Only commands that explicitly mention the basket
  or cart change the basket in the same turn. "Add it to basket" or "add to
  basket" reuses the products from the last card row when no product is named.
  Other product requests wait for the Add button.
- **Basket**  -  kept in memory and estimated from shelf prices. The backend
  re-prices it from the live catalogue before creating a payment, so the client
  cannot set prices.
- **Age gate**  -  alcohol and bladed goods require the self-declared 18+ checkbox
  in the basket. The backend re-checks `ageVerified` and refuses the PaymentIntent
  without it.
- **Stripe test payment**  -  "Continue to payment" creates a test PaymentIntent on the
  configured test backend and opens Stripe's PaymentSheet with the returned
  publishable key and client secret. The backend also returns a server-issued
  checkout intent (its re-priced basket, age/consent facts) and writes
  `checkout_intent_id` into PaymentIntent metadata. A completed payment clears
  the basket, shows a receipt with both ids, and saves the full receipt to
  **Wallet → Recent activity**. The app then reads the PaymentIntent back from
  `GET /payment-intent/:id` for the final status, card brand/last four and
  Stripe receipt URL. No order is sent to the shop.

### Merchant MCP server

The shelf is read from the merchant's MCP server, not directly from
`/catalog.json`. There is no built-in server; point the app at yours in
**Settings → Shop → Shop connections**, or bake a default into a build:

```text
-PSHOP_MCP_URL=https://merchant-mcp.example.com/mcp
```

The server exposes
`get_shop_profile`, `list_products`, `search_products`, `get_product` and
`price_basket`, plus the catalog/policy resources.

For the Supabase POC, the MCP server can read a live `products` table instead of
its bundled `products.json`. The schema, seed and setup steps live in the
companion `Agentic-Commerce` project (not included in this repository).
Configure
`SUPABASE_URL` and `SUPABASE_ANON_KEY` on the deployed MCP and Stripe services;
the app itself needs no new catalog code.

For local development, start the server in the merchant repo:

```bash
cd Agentic-Commerce
python3 mcp_server.py --port 8090
```

The emulator reaches it at `http://10.0.2.2:8090/mcp`. Point
**Settings → Shop → Shop connections** at that URL and at
`http://10.0.2.2:8088` for the local storefront, or override the build defaults
with Gradle properties. The local MCP server derives the image host from the
request, so run `python3 server.py` too if you want local product images.

The deployed Render service is on the free tier. It sleeps after about 15
minutes without traffic and can take a minute to wake, so the first request
after idle may be slow.

#### Configuring connections in the app

Open **Settings → Shop → Shop connections** to edit the storefront, MCP and
Stripe test backend URLs without rebuilding. The sheet validates each URL,
adds `http://` when the scheme is missing, adds `/mcp` when the MCP URL has no
path, and can test all three services in place. **Use defaults** restores the
build-time values. Saved endpoints persist across launches and the Shop
reloads as soon as they change; a new MCP URL clears the old shelf and basket.
The storefront setting rewrites product image and link origins while keeping
the merchant's path, query and fragment, so images can point somewhere the
device can actually reach.

Gradle properties set the initial defaults, which is useful for CI or a
preconfigured APK. There are no built-in endpoints: build without properties and
configure the shop and backend in Settings, or pass them explicitly:

```bash
# No defaults baked in
./gradlew :app:assembleDebug

# Preconfigure a local merchant stack
./gradlew :app:assembleDebug \
  -PSHOP_MCP_URL=http://10.0.2.2:8090/mcp \
  -PSHOP_STOREFRONT_URL=http://10.0.2.2:8088 \
  -PSTRIPE_BACKEND_URL=http://10.0.2.2:4242
```

If the MCP server is down, the Shop shows a connection card with a Try again
action; the deterministic prompts keep working from the last loaded shelf.

### Stripe test backend

`tools/stripe-test-server/` is a small Express service that holds the **secret**
test key and creates PaymentIntents. The Android app only ever receives the
publishable key at runtime; no Stripe credential is compiled into the APK. It
can run locally or as a free Render web service.

#### Run locally

```bash
cd tools/stripe-test-server
npm install
cp .env.example .env          # then add pk_test_… and sk_test_…
npm run start:local           # http://127.0.0.1:4242
```

`npm start` is the production entry point and reads environment variables
injected by the host. `npm run start:local` additionally loads `.env`.

The server refuses to start with a live key (`sk_live_` / `pk_live_`) and binds
to loopback by default. The built-in `STRIPE_BACKEND_URL` is the Render test
backend. A local instance is reachable from the emulator at
`http://10.0.2.2:4242`; override the default with a Gradle property or
**Settings → Shop → Shop connections**. For a physical device, set
`HOST=0.0.0.0` in `.env`, point the app at your machine's LAN IP, and keep the
server on a trusted network. You can test any URL with the **Test** button.

##### Device-signed payment consent (AP2-style POC)

When the app pays with **Require biometrics** enabled, it attaches a
`consent` object to `/create-payment-intent`:

```json
{
  "alg": "ES256",
  "payload_base64": "<canonical payload bytes, base64url>",
  "payload": { "iss": "helping-bee-android", "aud": "aichat-stripe-test",
               "jti": "<one-time nonce>", "iat": 1760000000, "exp": 1760000300,
               "auth_method": "biometric_strong", "amount": 2799,
               "currency": "EUR", "line_items": [ … ], "age_verified": true },
  "signature": "<raw ECDSA DER over payload_base64's bytes, base64url>",
  "jwk": { "kty": "EC", "crv": "P-256", "x": "…", "y": "…" }
}
```

The backend verifies the signature with `node:crypto` against the exact signed
bytes (never a re-serialised copy), then enforces:

- issuer `helping-bee-android`, audience `aichat-stripe-test`,
- `exp` in the future and TTL ≤ 600 s,
- one-time `jti` (in-memory nonce store),
- `auth_method === "biometric_strong"`,
- amount, currency and line ids/quantities match its own re-priced basket,
- the 18+ assertion is consistent with age-restricted lines.

Verified consent rides along as `consent_jti`, `consent_hash`,
`consent_key` and `checkout_hash` PaymentIntent metadata, and the response
echoes `consent: { verified: true, hash: … }` plus a `checkoutIntent` object
carrying the consent nonce, hashes, device-key fingerprint and auth method.
The wallet shows that object next to the PaymentIntent it authorized. A
request without consent still works (biometrics off), which keeps the legacy
flow intact.

For a real deployment, pin registered device keys by setting
`CONSENT_TRUSTED_KEY_FINGERPRINTS` to a comma-separated list of key
fingerprints (the `consent_key` value in PaymentIntent metadata, or
`sha256(x || y)` of the JWK). When the variable is empty the server runs in
`demo-permissive` mode: signatures are still verified, but any freshly
generated device key is accepted. `/health` reports `consentTrustMode` and
the number of pinned keys. In both modes the nonce store is in-memory, so a
process restart clears the replay window  -  the short 5-minute TTL bounds that.

#### Deploy to Render

The Render-ready source is in `tools/stripe-test-server/` and includes
`render.yaml`. Push that folder to your own repository, then in Render choose
**New → Blueprint** and connect it.

Render then uses:

- Build command: `npm ci`
- Start command: `npm start`
- Health check: `/health`
- Environment: `HOST=0.0.0.0`, `STORE_URL=https://shop.example.com`
- Secret environment variables: `STRIPE_PUBLISHABLE_KEY`, `STRIPE_SECRET_KEY`
- Node: `22.16.0`

Enter the Stripe **test-mode** keys when Render prompts for the secret values.
Do not commit `.env` or put the secret key in `render.yaml`.

After the deploy finishes, the backend is:

```text
https://<service-name>.onrender.com
```

The app ships with **no built-in backend URL**. Set the deployed URL as the
**Stripe test backend URL** in
**Settings → Shop → Shop connections**, then tap **Test**. The app will show
`Stripe test backend · ok` when `/health` is reachable.

Gradle can bake an initial value for local development:

```bash
./gradlew :app:assembleDebug -PSTRIPE_BACKEND_URL=http://10.0.2.2:4242
```

Saved Settings values take precedence over the build-time default.

Health check and a manual intent:

```bash
curl https://your-service.onrender.com/health

curl -X POST https://your-service.onrender.com/create-payment-intent \
  -H 'content-type: application/json' \
  -d '{"items":[{"id":"cof-yir-250","quantity":1}],"ageVerified":false}'
```

Use Stripe's test cards in PaymentSheet (see
[Stripe testing](https://docs.stripe.com/testing)):

| Card | Behaviour |
| --- | --- |
| `4242 4242 4242 4242` | Succeeds (any future expiry, any CVC) |
| `4000 0000 0000 0002` | Declined |
| `4000 0025 0000 3155` | Requires 3D Secure authentication |

`.env` is gitignored. Never put `sk_test_…` in the app, a Gradle property, or a
commit. The backend's `/health` endpoint reports whether keys are configured but
never returns them.

Code lives in `data/shop/` (MCP shelf client, Stripe payment client, wire
models) and `ui/shop/` (chat screen, local assistant, product cards, basket,
receipt and view model). The Stripe backend lives in
`tools/stripe-test-server/`.


## x402 agent payments

x402 is a separate USDC rail on top of the existing EUR wallet. It is not a
card, a bank transfer, or a stored balance.

- **Wallet -> X402** is the third payment-method row, after cards and bank. The
  row opens a sheet with the live/off status, monthly allowance, per-task cap,
  asset and network, the recovered signer, the auto-approve switch, recent agent
  payments, and `Revoke allowance`. Toggles apply immediately; there is no save
  button.
- **EIP-3009 only.** The payer signs `TransferWithAuthorization`; the facilitator
  submits the transfer and pays gas. The payer needs no ETH. Before signing,
  the client reads `DOMAIN_SEPARATOR()` from the USDC contract and verifies the
  computed domain; a mismatch stops the payment before a signature is requested.
- **Signer truth.** `authorization.from` is the address recovered from the
  signature, never `eth_accounts[0]`. If the wallet signs with another account,
  the client rebuilds for the recovered address and retries, bounded to three
  attempts, then persists the recovered signer.
- **In chat.** A request such as `premium data` negotiates a live HTTP 402
  resource. Under the auto-approve threshold it settles without a tap and adds a
  receipt such as `0.001 USDC paid · x402.quicknode.com`. Above the per-task cap
  it inserts a consent card with `Approve once` and `Raise cap`.
- **Ledger.** Every settlement writes an `X402Payment` row into Wallet -> Recent
  activity and adds its euro-equivalent to the monthly wallet summary and its
  USDC amount to the x402 allowance counter.
- **No key in the app.** `X402Signer` is the wallet boundary. The release build
  contains no key path. The debug build accepts a test key through an adb launch
  extra (`--es x402_key 0x...`) and keeps it in memory only for settlement
  testing. Never use a key that controls mainnet funds.
- **Demo resource.** The in-app demo targets the public Quicknode Base Sepolia
  x402 endpoint and selects the 0.001 USDC exact/EIP-3009 option. The controlled
  merchant proof uses `tools/x402_resource_server.py` and the public
  `https://x402.org/facilitator`.
- **Evidence.** Real transaction hashes, balance deltas, replay and tamper
  results are recorded in `docs/x402-settlement.md`.

### x402 files

- `data/x402/X402Crypto.kt`: EIP-712 domain, digest, signing and recovery
- `data/x402/X402Client.kt`: 402 challenge parsing, requirement selection,
  payment-signature retry, `PAYMENT-RESPONSE` parsing and error mapping
- `data/x402/X402Service.kt`: quote, settle, ledger write and revoke
- `domain/model/X402.kt`: allowance, charge and payment models
- `ui/wallet/X402Sheet.kt`: Wallet detail sheet
- `ui/chat/X402Card.kt`: receipt, consent and failure cards
- `tools/x402_resource_server.py`: local 402 source used for the controlled proof

## Requirements

- Android 8.0 (API 26) or newer
- Android SDK Platform 36 and Build Tools 35+
- JDK 17+ (JDK 21/25 work)
- Internet access at runtime for cloud providers

## Build

```bash
# Debug APK
./gradlew :app:assembleDebug

# Unit tests
./gradlew :app:testDebugUnitTest

# Lint
./gradlew :app:lintDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

Release builds enable R8 and resource shrinking:

```bash
./gradlew :app:assembleRelease
```

Signing is not configured by default. Add a signing config before distributing the release build.

## Provider setup

Open the **Settings** tab, find the **Models** section, choose a provider, and paste an API key. The key is validated with a read-only request against the provider before it is saved.

| Provider | Default endpoint | Notes |
| --- | --- | --- |
| OpenAI | `https://api.openai.com/v1` | Supports custom OpenAI-compatible hosts and optional organization ID |
| Anthropic | `https://api.anthropic.com` | Messages API with SSE streaming |
| Gemini | `https://generativelanguage.googleapis.com` | `streamGenerateContent` with `alt=sse` |
| Azure OpenAI | Resource endpoint | Requires deployment name and API version |
| DeepSeek | `https://api.deepseek.com/v1` | `deepseek-flash` and `deepseek-v4-pro`, 1M context, thinking mode |
| Moonshot Kimi | `https://api.moonshot.ai/v1` | Kimi K2.6 / K3 / K2.7 Code, `reasoning_content` streamed as reasoning |
| MiniMax | `https://api.minimax.io/v1` | `MiniMax-M3.1-Flash` and `M3`, 1M context, vision |
| Groq | `https://api.groq.com/openai/v1` | Open-weight models, e.g. `openai/gpt-oss-120b` |
| OpenRouter | `https://openrouter.ai/api/v1` | `openrouter/auto` or any listed model ID |
| Ollama | `http://10.0.2.2:11434/v1` | Local or Ollama Cloud; no API key required |
| LM Studio | `http://10.0.2.2:1234/v1` | Local through the LM Studio server, port 1234 |
| OpenAI-compatible | Any base URL | vLLM, llama.cpp, LiteLLM and other gateways |

Providers are grouped in the **Settings → Models** section as frontier labs, hosted open models, and local runtimes.

### Model discovery

Tap **Load models from server** in the provider sheet to call the provider's `/models` endpoint and turn the result into selectable pills. This is the reliable way to pick a local model, since Ollama and LM Studio IDs depend on what you have pulled or loaded. Static suggestions are shipped as a starting point for hosted providers.

### Open models and local runtimes

The open-weight providers speak the OpenAI chat-completions protocol, so they share one client (`OpenAiCompatibleClient`). Differences are limited to the base URL, the token header, and a few gateway headers for OpenRouter.

Local runtimes accept an empty API key: the credential is only sent when one is present. From the Android emulator, `10.0.2.2` reaches the host machine's loopback interface. On a physical device, replace it with the computer's LAN address and make sure the server listens on that interface.

Ollama Cloud works through the same provider entry: set the base URL to `https://ollama.com/v1` and add an API key.

### Custom OpenAI-compatible gateways

If the base URL has no path, `/v1` is appended automatically. If it already contains a path, it is used as-is. This supports gateways such as LiteLLM, vLLM, and self-hosted proxies.

### Azure OpenAI

Enter:

- **Resource endpoint**: `https://<resource>.openai.azure.com`
- **Deployment name**: the deployment, not necessarily the model name
- **API version**: for example `2024-10-21`
- **Model label**: used for display and token budgeting

## Voice

Voice settings are on the **Voice** section of the settings screen.

- **Native STT** uses the device speech service. It is the only mode available for hands-free conversation and requires a speech recognition service with microphone permission. On Android 13+ hands-free mode requests a segmented session so pauses can stay inside one recognition session, and it no longer restarts the recognizer after a silence timeout. The system start cue therefore does not repeat while the user is idle; after a long pause the mic button resumes listening. If a recognizer leaves the session open after end-of-speech without sending a result, the app forces a final result so the spoken turn is submitted automatically.
- **Whisper STT** records a WAV clip and uploads it to OpenAI `/v1/audio/transcriptions`. It requires an OpenAI API key and is intended for manual recording.
- **Deepgram STT** records a WAV clip and sends it to Deepgram `/v1/listen` using Nova-3 by default. It requires a Deepgram API key, stored in the encrypted vault, and is intended for manual recording.
- **Android TTS** uses the installed system engine.
- **OpenAI TTS** streams raw 24 kHz PCM from `/v1/audio/speech` and plays it through `AudioTrack`. Playback waits for the hardware buffer to drain and adds a final tail so the last word is not clipped.
- **Deepgram TTS** streams raw 24 kHz PCM from `/v1/speak` using Aura-2 voices and plays it through `AudioTrack`. Playback waits for the hardware buffer to drain and adds a final tail so the last word is not clipped. The key is saved under **Voice & speech → Deepgram account** and can be tested with a read-only `/v1/auth/token` request.

The speech language tag is BCP-47, for example `en-US`, `de-DE`, or `pt-BR`.

## SSO / OIDC (optional)

The OAuth flow is implemented with Android Custom Tabs. To enable it, add the following to `gradle.properties` (or your user-level Gradle properties):

```properties
AUTH0_DOMAIN=your-tenant.eu.auth0.com
AUTH0_CLIENT_ID=your-client-id
AUTH0_REDIRECT_URI=com.aichat.app.v2://oauth
```

Register `com.aichat.app.v2://oauth` as an allowed callback URL in the identity provider. Returned access tokens are written to the encrypted credential store for the active provider. The callback is registered in `AndroidManifest.xml` and handled in `MainActivity`.

> The included flow is an integration stub. Before production use, add PKCE, state validation, token refresh, and provider-specific OIDC discovery. Never ship a client secret in the APK.

## Architecture

```
app/src/main/java/com/aichat/app/
├── core/
│   ├── audio/         # SpeechRecognizer, WAV recorder, Android TTS, OpenAI and Deepgram PCM players
│   ├── database/      # Room entities, DAOs, SQLCipher factory
│   ├── documents/     # Document picker reader: text files and PDF text extraction
│   ├── network/       # OkHttp client, SSE reader, error mapping
│   └── security/      # Keystore, OAuth Custom Tabs, AndroidX Biometric wrapper
├── data/
│   ├── provider/      # Provider clients, SSE parsers, health checks
│   ├── repository/    # Auth, chat, settings, and device-local wallet repositories
│   └── shop/          # MCP shelf client, Stripe payment client, wire models
├── domain/
│   ├── model/         # Provider catalog, settings, messages, threads
│   └── usecase/       # Streaming, context pruning, transcription
└── ui/
    ├── chat/          # MVI contract, ViewModel, chat screen
    ├── components/    # Markdown, code blocks, waveform, selectors
    ├── navigation/    # App shell, tabs, and shared sheets
    ├── security/      # Compose helper for the AndroidX BiometricPrompt
    ├── settings/      # Settings ViewModel and screen
    ├── shop/          # MCP shelf session, rich cards, basket, Stripe receipt
    ├── wallet/        # Cards, Open Banking sandbox, limits, security controls
    └── theme/         # Monochrome color scheme, type scale, and shapes
```

- **Pattern**: Clean Architecture with MVI-style unidirectional state in the chat feature and MVVM elsewhere.
- **DI**: Manual dependency injection through `AppContainer`; no annotation processor or service locator magic.
- **Concurrency**: Kotlin coroutines and `StateFlow`; Room queries are observed as flows.
- **Streaming**: OkHttp response bodies are consumed incrementally and exposed as a `Flow` of SSE lines.

### Request flow

1. `ChatViewModel` inserts the user message and builds the retained history.
2. `StreamMessageUseCase` appends any attachment text to its user turn, so token budgeting includes the document.
3. `ContextPruner` reserves room for the system prompt and output tokens.
4. `ProviderClientFactory` selects the provider implementation.
5. The client streams deltas into the ViewModel, which updates the UI and persists the final message.
6. In voice mode, the completed response is spoken and listening resumes. The
   system prompt also tells the model the user is speaking, so it never says it
   is reading a text message; if asked, it replies "I can hear you perfectly."

## Security model

- API keys and OAuth access tokens are stored in AES-256-GCM EncryptedSharedPreferences whose master key lives in the Android Keystore.
- The SQLCipher passphrase is generated on first launch and stored in the same encrypted preference store.
- The Room database uses SQLCipher 4 with that passphrase. Chat content is never stored in plaintext.
- Android backup is disabled so the encrypted database is not copied to cloud backups.
- Wallet display metadata and receipts live in the same Keystore-backed encrypted vault as provider credentials. A legacy plaintext `wallet_prefs` file is migrated into the vault and erased on first launch, and both files are excluded from backup/transfer rules.
- Release builds deny cleartext HTTP except for the loopback/emulator hosts `localhost`, `127.0.0.1` and `10.0.2.2`; debug builds use a permissive config so LAN gateways work during development. Point production builds at HTTPS, because traffic to an `http://` endpoint is not private even though credentials are encrypted at rest.
- Stripe runs in test mode only. The secret key lives in `tools/stripe-test-server/.env` locally (gitignored; create it from `.env.example`) or in Render secret environment variables; it never enters the APK or Gradle. The backend refuses live keys, and the app receives only a publishable test key and a PaymentIntent client secret at runtime.
- When **Require biometrics** is on, paying creates a device-signed payment consent: an EC P-256 key in the Android Keystore (StrongBox when available, invalidated on biometric re-enrollment) signs the exact canonical basket payload, and the signature can only be completed inside a BiometricPrompt whose `CryptoObject` wraps that `Signature`. The backend verifies the signature over the signed bytes, enforces a one-time nonce, a short TTL, and that the consented amount, currency and lines match the basket it re-priced itself. If biometrics fail or are cancelled, nothing is signed and no PaymentIntent is created.
- The consent artifact is an AP2-style consent receipt, not an AP2-compliant mandate chain: this backend is its only verifier and trust anchor, and Stripe never validates it.
- Debug builds attach an HTTP logging interceptor at `BASIC` level (method, URL, status; never headers or bodies). Release builds attach none, and keys are never written to logs.

## Testing

Unit tests cover Markdown block parsing, context pruning, and the shop's chat
replies, basket, pricing and 18+ rules:

```bash
./gradlew :app:testDebugUnitTest
```

A preconfigured Shop shelf needs no local services. For a fully local
merchant stack, start the MCP server, storefront and Stripe backend:

```bash
cd Agentic-Commerce && python3 mcp_server.py --port 8090 &
cd Agentic-Commerce && python3 server.py --port 8088 &
cd tools/stripe-test-server && npm run start:local &
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Then ask "What's on the shelf?" in the Shop. The MCP log shows `initialize`,
`tools/call list_products`, and `search_products` when a free-text question is
not answered locally. For payment, either point **Settings → Shop → Shop
connections** at the deployed Render Stripe backend, or use the local backend
above. Use a Stripe test card (`4242 4242 4242 4242`) in the basket. The
backend logs the created test PaymentIntent; `/health` confirms it has keys.

Live provider calls require your own API keys, which are entered in the app and never committed to the repository.

## Known limitations

- Token counts are estimates based on character length, not provider-specific tokenizers.
- Markdown link rendering is visual; external link opening is intentionally limited to provider documentation and OAuth flows.
- Reasoning-model support uses the modern OpenAI `max_completion_tokens` and `developer` role conventions, but provider-specific extra parameters may require client changes.
- SSO requires provider-side configuration and production hardening as described above.
- Background voice capture is not implemented; recording stops when the app leaves the foreground.
- Document attachments are converted to text on device. Only PDFs and text-based files are accepted (no Word, Excel or PowerPoint), scanned PDFs need OCR first, and long documents are trimmed to 30,000 characters before sending.
- The Shop's Stripe checkout needs `tools/stripe-test-server` running on the host. Without it, the basket shows a connection error. Only test keys are accepted; there is no live payment path.

## License

Apache License 2.0  -  see [LICENSE](LICENSE). Third-party components and asset
licenses are listed in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

## Security and privacy

- Report vulnerabilities privately according to [SECURITY.md](SECURITY.md). Do
  not open a public issue for a security problem.
- Data handling is described in [PRIVACY.md](PRIVACY.md).
- Only Stripe **test** keys are supported. Never commit `.env`, keystores, device
  flash dumps, or personal deployment hostnames.

