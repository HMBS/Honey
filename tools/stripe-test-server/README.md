# Stripe test backend

Small Express service for the Honey Android shop. It holds the Stripe
**test** secret key, re-prices baskets from the live catalog, enforces the 18+
gate, and creates test-mode PaymentIntents. The Android app only ever receives
the publishable test key and a PaymentIntent client secret.

The catalog comes from `STORE_URL` + `/catalog.json`; there is no default. For
Supabase, set `SUPABASE_URL` and `SUPABASE_ANON_KEY` instead and the service
reads the `products` table.

The service refuses to start with a live key (`sk_live_` / `pk_live_`). No real
charge is possible.

## Local development

```bash
npm install
cp .env.example .env          # add pk_test_… and sk_test_…
npm run start:local           # http://127.0.0.1:4242
```

`npm start` is the production entry point and reads environment variables
injected by the host. `npm run start:local` also loads `.env`.

Check it:

```bash
curl http://127.0.0.1:4242/health
```

## Supabase catalog

To use Supabase instead of the storefront JSON:

```text
SUPABASE_URL=https://<project>.supabase.co
SUPABASE_ANON_KEY=<anon public key>
SUPABASE_PRODUCTS_TABLE=products
CATALOG_CACHE_SECONDS=5
```

The table schema and seed live in `Agentic-Commerce/supabase/`. The service
uses the same read-only RLS policy as the MCP server. The cache defaults to
five minutes; set `CATALOG_CACHE_SECONDS=5` during a demo so a newly added
product is immediately payable. If Supabase is unavailable, the checkout
request fails with `catalog_unavailable`; it does not fall back silently to
stale prices.

## Deploy to Render

The repository contains `render.yaml` for a free Render web service. In Render,
choose **New → Blueprint**, connect this repository, and enter the Stripe
test-mode keys plus the consent-key allowlist when prompted:

- `STRIPE_PUBLISHABLE_KEY`
- `STRIPE_SECRET_KEY`
- `CONSENT_TRUSTED_KEY_FINGERPRINTS` (comma-separated device-key fingerprints;
  required for payments)

The blueprint sets `HOST=0.0.0.0`, uses `npm ci` and `npm start`, and checks
`/health`. `STORE_URL` and the Stripe keys are deploy-time values with no
defaults (`sync: false`), so Render prompts for them on first deploy.

After deployment, set the service URL as the **Stripe test backend URL** in the
app under **Settings → Shop → Shop connections**. The app ships with no
built-in backend URL; `-PSTRIPE_BACKEND_URL=…` bakes one in at build time.

Render's free services sleep after about 15 minutes without traffic. The first
payment attempt after idle can take roughly a minute while the service wakes.

## API

- `GET /health`  -  reports test mode, key configuration, the catalog source and
  the consent trust mode. It does not disclose the storefront or Supabase URL.
- `POST /create-payment-intent`  -  accepts `{ items: [{ id, quantity }],
  ageVerified, consent }`, validates stock and prices from the storefront,
  enforces the 18+ gate, requires and verifies the device-signed consent, and
  returns a PaymentIntent client secret. The response also carries a
  server-issued `checkoutIntent` (priced lines, merchant, age/consent facts)
  and a `paymentIntent` snapshot. The checkout id is written to PaymentIntent
  metadata as `checkout_intent_id`.
- `GET /payment-intent/:id`  -  reads the test-mode PaymentIntent back from
  Stripe and returns its final status, amount received, card brand/last4,
  Stripe receipt URL, and metadata. The caller must send
  `X-Client-Secret: <client secret from creation>`; the server compares it to
  the intent's own client secret. The Android wallet calls this after
  PaymentSheet completes so Recent activity shows the authoritative intent
  rather than the creation snapshot.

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

Never commit `.env`. The Render deployment must use secret environment
variables, not a checked-in file.
