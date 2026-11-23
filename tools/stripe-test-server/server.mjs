import express from 'express'
import Stripe from 'stripe'
import crypto from 'node:crypto'

/**
 * Local Stripe test-mode backend for the AI Chat shop.
 *
 * The Android app never sees a secret key. It posts a basket here; this server
 * validates the items against the configured storefront catalog, prices them
 * from the catalog (not from the client), and creates a test-mode PaymentIntent.
 *
 * Run with: npm start (requires .env, see .env.example)
 */

const PORT = Number(process.env.PORT || 4242)
const HOST = process.env.HOST || '127.0.0.1'
const STORE_URL = (process.env.STORE_URL || '').replace(/\/$/, '')
const SUPABASE_URL = (process.env.SUPABASE_URL || '').replace(/\/$/, '')
const SUPABASE_KEY =
  process.env.SUPABASE_ANON_KEY || process.env.SUPABASE_SERVICE_ROLE_KEY || ''
const SUPABASE_TABLE = process.env.SUPABASE_PRODUCTS_TABLE || 'products'
const MERCHANT_NAME = process.env.MERCHANT_NAME || 'Merchant'
const SUPABASE_CONFIGURED = Boolean(SUPABASE_URL && SUPABASE_KEY)
const SECRET_KEY = process.env.STRIPE_SECRET_KEY || ''
const PUBLISHABLE_KEY = process.env.STRIPE_PUBLISHABLE_KEY || ''
// Browser callers must be listed explicitly. Native Android needs no CORS.
const CORS_ORIGINS = new Set(
  String(process.env.CORS_ORIGINS || '')
    .split(',')
    .map((value) => value.trim())
    .filter(Boolean),
)

// Safety rail: this process must never be able to charge a real card.
if (SECRET_KEY.startsWith('sk_live_')) {
  console.error('Refusing to start: STRIPE_SECRET_KEY is a live key. Use a test key (sk_test_…).')
  process.exit(1)
}
if (SECRET_KEY && !SECRET_KEY.startsWith('sk_test_')) {
  console.error('Refusing to start: STRIPE_SECRET_KEY must be a test key (sk_test_…).')
  process.exit(1)
}
if (PUBLISHABLE_KEY.startsWith('pk_live_')) {
  console.error('Refusing to start: STRIPE_PUBLISHABLE_KEY is a live key. Use a test key (pk_test_…).')
  process.exit(1)
}
if (PUBLISHABLE_KEY && !PUBLISHABLE_KEY.startsWith('pk_test_')) {
  console.error('Refusing to start: STRIPE_PUBLISHABLE_KEY must be a test key (pk_test_…).')
  process.exit(1)
}

const configured = Boolean(SECRET_KEY && PUBLISHABLE_KEY)
const stripe = configured ? new Stripe(SECRET_KEY) : null

const app = express()
app.use(express.json({ limit: '64kb' }))

// CORS is off unless CORS_ORIGINS lists the exact browser origins. Native
// Android sends no Origin header and is unaffected.
app.use((req, res, next) => {
  const origin = req.headers.origin
  const allowed = Boolean(origin && CORS_ORIGINS.has(origin))
  if (allowed) {
    res.header('Access-Control-Allow-Origin', origin)
    res.header('Vary', 'Origin')
    res.header('Access-Control-Allow-Headers', 'Content-Type, X-Client-Secret')
    res.header('Access-Control-Allow-Methods', 'GET, POST, OPTIONS')
  }
  if (req.method === 'OPTIONS') {
    return allowed ? res.sendStatus(204) : res.status(403).end()
  }
  next()
})

// In-memory, per-process rate limit. Plenty for a test backend; replace with a
// shared store if this ever runs on more than one instance.
const rateBuckets = new Map()
function rateLimit({ windowMs, max }) {
  return (req, res, next) => {
    const now = Date.now()
    const key = `${req.ip}|${req.path}`
    let entry = rateBuckets.get(key)
    if (!entry || now >= entry.resetAt) {
      entry = { count: 0, resetAt: now + windowMs }
      rateBuckets.set(key, entry)
    }
    entry.count += 1
    if (entry.count > max) {
      res.set('Retry-After', String(Math.ceil((entry.resetAt - now) / 1000)))
      return res.status(429).json({
        error: { code: 'rate_limited', message: 'Too many requests. Try again shortly.' },
      })
    }
    if (rateBuckets.size > 5000) {
      for (const [bucketKey, bucket] of rateBuckets) {
        if (now >= bucket.resetAt) rateBuckets.delete(bucketKey)
      }
    }
    next()
  }
}
const createLimiter = rateLimit({ windowMs: 60_000, max: 20 })
const readLimiter = rateLimit({ windowMs: 60_000, max: 60 })

function secretsMatch(a, b) {
  const left = Buffer.from(String(a || ''))
  const right = Buffer.from(String(b || ''))
  return left.length > 0 && left.length === right.length && crypto.timingSafeEqual(left, right)
}

// --------------------------------------------------------------------- consent

/**
 * AP2-style consent verification (POC trust model).
 *
 * The app signs a canonical consent payload with an EC P-256 key that lives in
 * the hardware keystore and can only be used through a biometric-gated
 * BiometricPrompt/CryptoObject flow. This server is the trust anchor: it
 * verifies the signature over the exact signed bytes, checks the nonce is
 * one-time, the TTL is short, and that the consented amount/currency/lines
 * match the basket it just re-priced from its own catalog. Verified consent
 * details ride along as PaymentIntent metadata for audit.
 *
 * This is a device-signed consent receipt, not an AP2-compliant mandate chain:
 * Stripe never verifies it, and the key trust comes from this server accepting
 * the registered device key  -  not from an AP2 Credential Provider.
 */

const CONSENT_ISSUER = 'helping-bee-android'
const CONSENT_AUDIENCE = 'aichat-stripe-test'
const CONSENT_AUTH_METHOD = 'biometric_strong'
const CONSENT_MAX_TTL_SECONDS = 600

// Device trust: pin the SHA-256 fingerprint of registered signing keys.
// Payments are refused unless the allowlist is populated, except on loopback or
// when CONSENT_ALLOW_UNPINNED_DEVICE_KEYS=true is set explicitly for local
// development. Never enable that flag on a public host.
const TRUSTED_CONSENT_KEYS = new Set(
  String(process.env.CONSENT_TRUSTED_KEY_FINGERPRINTS || '')
    .split(',')
    .map((value) => value.trim())
    .filter(Boolean),
)
const CONSENT_ALLOW_UNPINNED =
  process.env.CONSENT_ALLOW_UNPINNED_DEVICE_KEYS === 'true'
const LOOPBACK_HOSTS = new Set(['127.0.0.1', 'localhost', '::1'])
const CONSENT_TRUST_MODE =
  TRUSTED_CONSENT_KEYS.size > 0
    ? 'allowlist'
    : CONSENT_ALLOW_UNPINNED
      ? 'explicit-unpinned'
      : LOOPBACK_HOSTS.has(HOST)
        ? 'loopback-unpinned'
        : 'unconfigured'

// jti -> expiry (ms). A consent nonce can only ever be used once.
const usedConsentNonces = new Map()

function pruneConsentNonces(nowMs) {
  for (const [jti, expiry] of usedConsentNonces) {
    if (expiry <= nowMs) usedConsentNonces.delete(jti)
  }
}

function base64UrlToBuffer(value) {
  if (typeof value !== 'string' || value.length === 0) return null
  const normalised = value.replace(/-/g, '+').replace(/_/g, '/')
  const padded = normalised + '='.repeat((4 - (normalised.length % 4)) % 4)
  return Buffer.from(padded, 'base64')
}

function base64Url(buffer) {
  return buffer.toString('base64').replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '')
}

function sha256Base64Url(...parts) {
  const hash = crypto.createHash('sha256')
  for (const part of parts) hash.update(part)
  return base64Url(hash.digest())
}

/**
 * Verify a required consent artifact against the re-priced basket.
 * Returns `{ error: { code, message, status } }` when consent is missing or
 * invalid, or `{ present: true, jti, hash, keyFingerprint }` when verified.
 */
function verifyConsent(consent, { amount, currency, lines, ageVerified, restrictedCount }) {
  if (!consent) {
    return {
      error: {
        code: 'consent_required',
        message:
          'A device-signed payment consent is required. Confirm the basket in the app and try again.',
        status: 401,
      },
    }
  }

  const fail = (code, message, status = 400) => ({ error: { code, message, status } })

  if (consent.alg !== 'ES256') {
    return fail('bad_consent_alg', 'The consent must be signed with ES256.')
  }

  const payloadBytes = base64UrlToBuffer(consent.payload_base64)
  const signatureBytes = base64UrlToBuffer(consent.signature)
  if (!payloadBytes || !signatureBytes) {
    return fail('bad_consent_encoding', 'The consent payload or signature is malformed.')
  }

  const jwk = consent.jwk
  if (
    !jwk || jwk.kty !== 'EC' || jwk.crv !== 'P-256' ||
    typeof jwk.x !== 'string' || typeof jwk.y !== 'string'
  ) {
    return fail('bad_consent_key', 'The consent key must be a P-256 EC JWK.')
  }

  // The signature is verified over the exact bytes the device signed, never a
  // re-serialised copy, so canonicalisation differences cannot be smuggled in.
  let payload
  try {
    payload = JSON.parse(payloadBytes.toString('utf8'))
  } catch {
    return fail('bad_consent_payload', 'The consent payload is not valid JSON.')
  }

  let publicKey
  try {
    publicKey = crypto.createPublicKey({ key: jwk, format: 'jwk' })
  } catch {
    return fail('bad_consent_key', 'The consent key could not be imported.')
  }

  if (!crypto.verify('sha256', payloadBytes, publicKey, signatureBytes)) {
    return fail(
      'bad_consent_signature',
      'The payment consent signature did not verify against the device key.',
      401,
    )
  }

  const keyFingerprint = sha256Base64Url(jwk.x, jwk.y)

  if (CONSENT_TRUST_MODE === 'allowlist') {
    if (!TRUSTED_CONSENT_KEYS.has(keyFingerprint)) {
      return fail(
        'untrusted_consent_key',
        'This device key is not registered for payment consent. Register the ' +
          'device public key (fingerprint) with the backend before paying.',
        403,
      )
    }
  } else if (CONSENT_TRUST_MODE === 'unconfigured') {
    return fail(
      'consent_trust_not_configured',
      'This backend has no registered device keys. Set CONSENT_TRUSTED_KEY_FINGERPRINTS ' +
        'before accepting payments.',
      503,
    )
  }

  const now = Math.floor(Date.now() / 1000)
  if (payload.iss !== CONSENT_ISSUER) {
    return fail('bad_consent_issuer', 'The consent issuer is not the Honey app.')
  }
  if (payload.aud !== CONSENT_AUDIENCE) {
    return fail('bad_consent_audience', 'The consent audience is not this Stripe backend.')
  }
  if (!Number.isInteger(payload.iat) || !Number.isInteger(payload.exp) || payload.exp < now) {
    return fail('consent_expired', 'The payment consent has expired. Pay again to re-consent.')
  }
  if (payload.exp - payload.iat > CONSENT_MAX_TTL_SECONDS) {
    return fail('consent_ttl_too_long', 'The payment consent lives too long to be trusted.')
  }
  if (typeof payload.jti !== 'string' || payload.jti.length < 8) {
    return fail('bad_consent_nonce', 'The payment consent is missing a one-time nonce.')
  }
  if (payload.auth_method !== CONSENT_AUTH_METHOD) {
    return fail(
      'weak_consent_auth',
      `The payment consent must assert ${CONSENT_AUTH_METHOD}.`,
    )
  }

  if (payload.amount !== amount) {
    return fail(
      'consent_amount_mismatch',
      `The consent was biometrically signed for ${(payload.amount / 100).toFixed(2)} ` +
        `${currency.toUpperCase()}, but the re-priced basket is ${(amount / 100).toFixed(2)} ` +
        `${currency.toUpperCase()}. Refresh the shelf and pay again.`,
    )
  }
  if (String(payload.currency || '').toLowerCase() !== currency.toLowerCase()) {
    return fail('consent_currency_mismatch', 'The consent currency does not match the basket.')
  }

  // Every line the user signed must be exactly the basket being charged  -  ids
  // and quantities, not just the total.
  const signed = (payload.line_items || [])
    .map((line) => `${line.product_id}:${line.quantity}`)
    .sort()
  const charged = lines.map((line) => `${line.id}:${line.quantity}`).sort()
  if (JSON.stringify(signed) !== JSON.stringify(charged)) {
    return fail(
      'consent_lines_mismatch',
      'The consented basket lines do not match the basket being charged. Pay again.',
    )
  }

  if (payload.age_verified !== ageVerified) {
    return fail(
      'consent_age_mismatch',
      'The age assertion in the consent does not match the request.',
    )
  }
  if (restrictedCount > 0 && payload.age_verified !== true) {
    return fail(
      'consent_age_missing',
      'The basket contains age-restricted lines but the consent does not assert 18+.',
    )
  }

  // One-time use: burn the nonce before Stripe is called. If Stripe then
  // fails, the user simply re-authenticates with a fresh consent.
  const nowMs = Date.now()
  pruneConsentNonces(nowMs)
  if (usedConsentNonces.has(payload.jti)) {
    return fail(
      'consent_replayed',
      'This payment consent was already used. Pay again to re-consent.',
      409,
    )
  }
  usedConsentNonces.set(payload.jti, payload.exp * 1000)

  return {
    present: true,
    jti: payload.jti,
    hash: sha256Base64Url(payloadBytes),
    keyFingerprint,
    unpinned: CONSENT_TRUST_MODE !== 'allowlist',
    checkoutHash: payload.checkout_hash,
    authMethod: payload.auth_method,
  }
}

// Server-issued identifier for the priced basket snapshot that precedes the
// PaymentIntent. It is echoed in the response and stored in PaymentIntent
// metadata so the two halves of a receipt can be related.
function makeCheckoutIntentId() {
  return `ci_${crypto.randomBytes(12).toString('hex')}`
}

// --------------------------------------------------------------------- catalog

const CATALOG_TTL_SECONDS = Number(process.env.CATALOG_CACHE_SECONDS)
const CATALOG_TTL_MS =
  (Number.isFinite(CATALOG_TTL_SECONDS) ? Math.max(0, CATALOG_TTL_SECONDS) : 300) * 1000
let catalogCache = { at: 0, data: null }

async function fetchSupabaseCatalog() {
  const table = encodeURIComponent(SUPABASE_TABLE)
  const url = `${SUPABASE_URL}/rest/v1/${table}?select=*&active=eq.true&order=name.asc`
  const headers = {
    apikey: SUPABASE_KEY,
    accept: 'application/json',
  }
  // Legacy Supabase keys are JWTs; new publishable/secret keys use apikey only.
  if (SUPABASE_KEY.startsWith('eyJ')) {
    headers.Authorization = `Bearer ${SUPABASE_KEY}`
  }
  const response = await fetch(url, { headers })
  if (!response.ok) {
    throw new Error(`Supabase catalog request failed with HTTP ${response.status}`)
  }
  const rows = await response.json()
  if (!Array.isArray(rows)) {
    throw new Error('Supabase catalog response did not contain a JSON array')
  }
  const currency = String(rows[0]?.currency || 'EUR')
  return {
    merchant: { name: MERCHANT_NAME },
    currency,
    products: rows.map((row) => {
      const price = Number(row.price_minor ?? row.price)
      const stock = Number(row.stock || 0)
      const restriction = row.age_restriction || null
      return {
        id: String(row.id),
        sku: String(row.sku || ''),
        name: String(row.name || ''),
        description: String(row.subtitle || row.description || ''),
        category: String(row.category || ''),
        price,
        price_minor_units: price,
        currency: String(row.currency || currency),
        stock,
        in_stock: stock > 0,
        age_restriction: restriction,
        requires_age_verification: Boolean(restriction),
        url: '',
        image: String(row.image_url || ''),
      }
    }),
  }
}

async function fetchStorefrontCatalog() {
  if (!STORE_URL) {
    throw new Error(
      'No catalog source configured: set STORE_URL, or SUPABASE_URL and SUPABASE_ANON_KEY',
    )
  }
  const response = await fetch(`${STORE_URL}/catalog.json`, {
    headers: { accept: 'application/json' },
  })
  if (!response.ok) {
    throw new Error(`Catalog request failed with HTTP ${response.status}`)
  }
  const data = await response.json()
  if (!Array.isArray(data.products)) {
    throw new Error('Catalog response did not contain a products array')
  }
  return data
}

async function getCatalog() {
  if (catalogCache.data && Date.now() - catalogCache.at < CATALOG_TTL_MS) {
    return catalogCache.data
  }
  const data = SUPABASE_CONFIGURED
    ? await fetchSupabaseCatalog()
    : await fetchStorefrontCatalog()
  catalogCache = { at: Date.now(), data }
  return data
}

function normaliseItems(rawItems) {
  if (!Array.isArray(rawItems) || rawItems.length === 0) {
    return { error: 'Add at least one product before paying.' }
  }

  const merged = new Map()
  for (const item of rawItems) {
    if (!item || typeof item.id !== 'string' || !item.id.trim()) {
      return { error: 'Every basket line needs a product id.' }
    }
    const quantity = Number(item.quantity)
    if (!Number.isInteger(quantity) || quantity < 1 || quantity > 99) {
      return { error: 'Quantities must be whole numbers between 1 and 99.' }
    }
    const id = item.id.trim()
    const next = (merged.get(id) || 0) + quantity
    if (next > 99) {
      return { error: 'A basket line cannot exceed 99 units.' }
    }
    merged.set(id, next)
  }
  return { items: [...merged].map(([id, quantity]) => ({ id, quantity })) }
}

app.get('/health', (_req, res) => {
  res.json({
    ok: true,
    status: 'ok',
    mode: 'test',
    stripeKeysConfigured: configured,
    storeConfigured: Boolean(STORE_URL),
    catalogSource: SUPABASE_CONFIGURED ? 'supabase' : 'storefront',
    supabaseConfigured: SUPABASE_CONFIGURED,
    consentVerification: 'es256-device-key-required',
    consentRequired: true,
    trustedConsentKeys: TRUSTED_CONSENT_KEYS.size,
    consentTrustMode: CONSENT_TRUST_MODE,
  })
})

app.post('/create-payment-intent', createLimiter, async (req, res) => {
  if (!configured) {
    return res.status(503).json({
      error: {
        code: 'stripe_not_configured',
        message:
          'The Stripe test backend is running without keys. Set STRIPE_SECRET_KEY and STRIPE_PUBLISHABLE_KEY in .env, then restart it.',
      },
    })
  }

  const parsed = normaliseItems(req.body?.items)
  if (parsed.error) {
    return res.status(400).json({ error: { code: 'invalid_basket', message: parsed.error } })
  }

  let catalog
  try {
    catalog = await getCatalog()
  } catch (error) {
    console.error('catalog:', error.message)
    return res.status(502).json({
      error: {
        code: 'catalog_unavailable',
        message: 'Could not read the store catalog. Try again in a moment.',
      },
    })
  }

  const byId = new Map(catalog.products.map((product) => [product.id, product]))
  const lines = []
  let amount = 0
  let restricted = 0

  for (const item of parsed.items) {
    const product = byId.get(item.id)
    if (!product) {
      return res.status(400).json({
        error: { code: 'unknown_product', message: `Product ${item.id} is no longer on the shelf.` },
      })
    }
    if (!product.in_stock || Number(product.stock) < item.quantity) {
      return res.status(409).json({
        error: {
          code: 'not_enough_stock',
          message: `Only ${Math.max(0, Number(product.stock) || 0)} × ${product.name} left on the shelf.`,
        },
      })
    }

    const ageRestricted = Boolean(product.requires_age_verification || product.age_restriction)
    if (ageRestricted) restricted += 1

    const unitPrice = Number(product.price)
    if (!Number.isInteger(unitPrice) || unitPrice <= 0) {
      return res.status(500).json({
        error: { code: 'bad_catalog_price', message: `The shelf price for ${product.name} is invalid.` },
      })
    }

    amount += unitPrice * item.quantity
    lines.push({
      id: product.id,
      name: product.name,
      quantity: item.quantity,
      unitPrice,
      lineTotal: unitPrice * item.quantity,
      ageRestricted,
    })
  }

  const ageVerified = req.body?.ageVerified === true || req.body?.age_verified === true
  if (restricted > 0 && !ageVerified) {
    return res.status(400).json({
      error: {
        code: 'age_verification_required',
        message:
          'Basket contains age-restricted lines. Confirm you are 18 or over in the app, then try again.',
      },
    })
  }

  const currency = String(catalog.currency || 'EUR').toLowerCase()

  // Device-signed consent: required and verified before Stripe is called, so
  // only a biometrically approved basket can reach a PaymentIntent.
  const consent = verifyConsent(req.body?.consent, {
    amount,
    currency,
    lines,
    ageVerified,
    restrictedCount: restricted,
  })
  if (consent.error) {
    console.warn(`consent rejected: ${consent.error.code}`)
    return res.status(consent.error.status).json({ error: consent.error })
  }

  const checkoutIntentId = makeCheckoutIntentId()
  const checkoutIntentCreated = Math.floor(Date.now() / 1000)
  const checkoutIntent = {
    id: checkoutIntentId,
    object: 'checkout_intent',
    created: checkoutIntentCreated,
    status: 'pending_payment',
    livemode: false,
    merchant: MERCHANT_NAME,
    amount,
    currency,
    line_items: lines.map((line) => ({
      product_id: line.id,
      name: line.name,
      quantity: line.quantity,
      unit_price: line.unitPrice,
      line_total: line.lineTotal,
      age_restricted: line.ageRestricted,
    })),
    age_verified: ageVerified,
    auth_method: consent.present ? consent.authMethod : 'none',
    consent_verified: Boolean(consent.present),
    consent_jti: consent.present ? consent.jti : null,
    checkout_hash: consent.present ? consent.checkoutHash : null,
    consent_hash: consent.present ? consent.hash : null,
    consent_key_fingerprint: consent.present ? consent.keyFingerprint : null,
  }

  try {
    const intent = await stripe.paymentIntents.create({
      amount,
      currency,
      automatic_payment_methods: { enabled: true },
      description: `Test order · ${lines.reduce((n, line) => n + line.quantity, 0)} item(s)`,
      metadata: {
        merchant: MERCHANT_NAME,
        environment: 'test',
        checkout_intent_id: checkoutIntentId,
        age_verified: String(ageVerified),
        items: lines.map((line) => `${line.id}x${line.quantity}`).join(',').slice(0, 500),
        ...(consent.present
          ? {
              consent_jti: consent.jti,
              consent_hash: consent.hash,
              consent_key: consent.keyFingerprint,
              ...(consent.checkoutHash ? { checkout_hash: consent.checkoutHash } : {}),
            }
          : {}),
      },
    })

    console.log(
      `checkout ${checkoutIntentId} → payment intent ${intent.id}: ` +
        `${(amount / 100).toFixed(2)} ${currency.toUpperCase()} · ` +
        `${lines.length} line(s) · ${ageVerified ? 'age asserted' : 'no age gate'}` +
        `${consent.present ? ` · consent ${consent.hash.slice(0, 12)} verified` : ' · no consent'}`,
    )

    return res.json({
      clientSecret: intent.client_secret,
      publishableKey: PUBLISHABLE_KEY,
      paymentIntentId: intent.id,
      amount: intent.amount,
      currency: intent.currency,
      status: intent.status,
      lines,
      checkoutIntent,
      paymentIntent: {
        id: intent.id,
        status: intent.status,
        amount: intent.amount,
        amount_received: intent.amount_received,
        currency: intent.currency,
        created: intent.created,
        description: intent.description || '',
        payment_method_types: intent.payment_method_types || [],
        livemode: intent.livemode,
        metadata: intent.metadata,
      },
      ...(consent.present
        ? { consent: { verified: true, hash: consent.hash } }
        : {}),
    })
  } catch (error) {
    console.error('stripe:', error.type || error.name, '-', error.message)
    return res.status(502).json({
      error: {
        code: 'stripe_error',
        message: 'Stripe could not create the test payment.',
      },
    })
  }
})

/**
 * Read the authoritative PaymentIntent after PaymentSheet completes. The app
 * stores this snapshot in the wallet receipt: final status, amount received,
 * card brand/last4, receipt URL and the checkout-intent link in metadata.
 *
 * Test-mode only. The caller must present the client secret returned when the
 * intent was created, so a bare PaymentIntent id is not enough to read it.
 */
app.get('/payment-intent/:id', readLimiter, async (req, res) => {
  if (!configured) {
    return res.status(503).json({
      error: {
        code: 'stripe_not_configured',
        message: 'The Stripe test backend is running without keys.',
      },
    })
  }

  const id = String(req.params.id || '')
  if (!/^pi_[A-Za-z0-9]+$/.test(id)) {
    return res.status(400).json({
      error: { code: 'invalid_payment_intent', message: 'Not a Stripe PaymentIntent id.' },
    })
  }
  const presentedSecret = String(req.get('x-client-secret') || '')
  if (!presentedSecret) {
    return res.status(401).json({
      error: {
        code: 'client_secret_required',
        message: 'Read a PaymentIntent with the client secret returned at creation.',
      },
    })
  }

  try {
    const intent = await stripe.paymentIntents.retrieve(id, {
      expand: ['latest_charge'],
    })
    if (!secretsMatch(presentedSecret, intent.client_secret)) {
      return res.status(403).json({
        error: { code: 'forbidden', message: 'That client secret does not own this PaymentIntent.' },
      })
    }
    if (intent.livemode) {
      return res.status(403).json({
        error: { code: 'live_mode_refused', message: 'This service only reads test-mode intents.' },
      })
    }

    const charge = intent.latest_charge && typeof intent.latest_charge === 'object'
      ? intent.latest_charge
      : null
    const card = charge?.payment_method_details?.card || null

    return res.json({
      id: intent.id,
      status: intent.status,
      amount: intent.amount,
      amount_received: intent.amount_received,
      currency: intent.currency,
      created: intent.created,
      description: intent.description || '',
      payment_method_types: intent.payment_method_types || [],
      payment_method:
        typeof intent.payment_method === 'object' && intent.payment_method
          ? intent.payment_method.id
          : intent.payment_method || null,
      receipt_url: charge?.receipt_url || null,
      card_brand: card?.brand || null,
      card_last4: card?.last4 || null,
      livemode: false,
      checkout_intent_id: intent.metadata?.checkout_intent_id || null,
      metadata: intent.metadata || {},
    })
  } catch (error) {
    const notFound = error?.statusCode === 404
    console.error('payment intent lookup:', error.type || error.name, '-', error.message)
    return res.status(notFound ? 404 : 502).json({
      error: {
        code: notFound ? 'payment_intent_not_found' : 'stripe_error',
        message: notFound
          ? 'That PaymentIntent was not found in the test account.'
          : 'Stripe could not read the PaymentIntent.',
      },
    })
  }
})

app.use((_req, res) => {
  res.status(404).json({ error: { code: 'not_found', message: 'Unknown endpoint.' } })
})

app.listen(PORT, HOST, () => {
  console.log(`Stripe test backend listening on http://${HOST}:${PORT}`)
  console.log(`Android emulator: http://10.0.2.2:${PORT}`)
  console.log(`Stripe keys: ${configured ? 'configured (test mode)' : 'MISSING  -  see .env.example'}`)
  console.log(
    `Catalog: ${
      SUPABASE_CONFIGURED
        ? `${SUPABASE_URL}/rest/v1/${SUPABASE_TABLE}`
        : STORE_URL
          ? `${STORE_URL}/catalog.json`
          : 'MISSING  -  set STORE_URL or Supabase credentials'
    }`,
  )
  console.log(`Consent trust: ${CONSENT_TRUST_MODE}`)
  if (CONSENT_TRUST_MODE === 'unconfigured') {
    console.warn(
      'Payments will be refused: set CONSENT_TRUSTED_KEY_FINGERPRINTS, or ' +
        'CONSENT_ALLOW_UNPINNED_DEVICE_KEYS=true for local development only.',
    )
  }
})
