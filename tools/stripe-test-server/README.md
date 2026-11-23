# Stripe test backend

Small Express service for the Honey Android shop. It holds the Stripe
**test** secret key, re-prices baskets from the live catalog, enforces the 18+
gate, and creates test-mode PaymentIntents. The Android app only ever receives
the publishable test key and a PaymentIntent client secret.

The catalog comes from `STORE_URL` + `/catalog.json`; there is no default.

The service refuses to start with a live key (`sk_live_` / `pk_live_`). No real
charge is possible.

## Local development

```bash
npm install
cp .env.example .env          # add pk_test_... and sk_test_...
npm run start:local           # http://127.0.0.1:4242
```

`npm start` is the production entry point and reads environment variables
injected by the host. `npm run start:local` also loads `.env`.

Check it:

```bash
curl http://127.0.0.1:4242/health
```

## Deployment

Deploy to any Node.js hosting platform (Render, Fly.io, Railway, etc.).
Set the required environment variables from `.env.example` as secrets.
The service exposes:

- `GET /health`  -  reports test mode, key configuration, the catalog source and the consent trust mode
- `POST /create-payment-intent`  -  accepts `{ items: [{ id, quantity }], ageVerified, consent }`, validates stock and prices from the storefront, enforces the 18+ gate, requires and verifies the device-signed consent, and returns a PaymentIntent client secret
- `GET /payment-intent/:id`  -  reads the test-mode PaymentIntent back from Stripe and returns its final status, amount received, card brand/last4, Stripe receipt URL, and metadata. The caller must send `X-Client-Secret: <client secret from creation>`

A payment is only created with a valid ES256 consent whose signature, issuer,
audience, TTL, one-time nonce, amount, currency, line ids/quantities and age
flag all match the re-priced basket. The device key must also be registered in
`CONSENT_TRUSTED_KEY_FINGERPRINTS`. If that allowlist is empty the service
refuses payments with `503 consent_trust_not_configured`, except when it is
bound to loopback or `CONSENT_ALLOW_UNPINNED_DEVICE_KEYS=true` is set for local
development. `/health` reports the active `consentTrustMode`.

Checkout intents are not persisted on the server; the app keeps the returned
snapshot with the payment receipt. This is a POC trust model, not a production
payment API.

CORS is disabled unless `CORS_ORIGINS` lists exact browser origins; native
clients need none. `POST /create-payment-intent` is limited to 20 requests per
minute per address and `GET /payment-intent/:id` to 60, in memory. These limits
are per process, not a substitute for an edge rate limiter.

Never commit `.env`. Use secret environment variables in your deployment platform.