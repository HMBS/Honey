# x402 settlement evidence

All values below were produced against Base Sepolia (`eip155:84532`) and the
public `https://x402.org/facilitator`. Amounts are USDC atomic units (6
decimals).

## In-app auto payment

The debug build was launched with the funded test key in memory, x402 was
enabled in Wallet, and the chat prompt `premium data` was sent. The app
negotiated the live Quicknode x402 resource at
`https://x402.quicknode.com/base-sepolia` and settled automatically.

- Transaction: `0x3c999ffc1e76a8ed1b62e3b1171fabab102693954c3eb930214d98a9b3a34e92`
- Explorer: https://sepolia.basescan.org/tx/0x3c999ffc1e76a8ed1b62e3b1171fabab102693954c3eb930214d98a9b3a34e92
- Receipt: `status 1`, `85,768 gas`, 2 logs
- Logs: ERC-20 `Transfer` 1000 atomic to `0xF46394adDdA95A3d5bCC1124605E3d15D204623C`, plus `AuthorizationUsed`
- App receipt: `0.001 USDC paid · x402.quicknode.com`, `auto`

A consent-card payment was also settled from the app after tapping
`Approve once`:

- Transaction: `0x33db3b2f72d16d8c5386b5777ef2b39c793878de9596f2eed49c2f46c580717c`
- Receipt: `status 1`, `85,788 gas`, 2 logs
- App receipt: `0.001 USDC paid · x402.quicknode.com`, `approved`

## Controlled merchant balance delta

The local resource server in `tools/x402_resource_server.py` charged 0.42 USDC
to merchant `0xc4b4A78764ECC94F9e169eee29626d92b9437d40`.

Measured with `balanceOf` on Base Sepolia before and after:

| Account | Before | After | Delta |
| --- | ---: | ---: | ---: |
| Merchant | 0 | 420000 | +420000 |
| Payer | 9997000 | 9577000 | -420000 |

- Transaction: `0x374a1c3ca56eb41eb2392c0a1fb693c06f58e068dc0755a6e3462aed59899111`
- Explorer: https://sepolia.basescan.org/tx/0x374a1c3ca56eb41eb2392c0a1fb693c06f58e068dc0755a6e3462aed59899111
- Receipt: `status 1`, `102,880 gas`, 2 logs (`Transfer` and `AuthorizationUsed`)

## Failure modes

### Replay

The identical settled payload from
`0x635117ac3da939fd01e10127e7b041f2fb2d9eab4787191b4565dea5c5a4c4cf` was
posted to the facilitator `/settle` again:

```json
{
  "success": false,
  "errorReason": "invalid_exact_evm_nonce_already_used",
  "errorMessage": "The contract function \"transferWithAuthorization\" reverted ... FiatTokenV2: authorization is used or canceled"
}
```

### Tampered authorisation

Changing `authorization.value` after signing and posting to `/verify`:

```json
{"isValid":false,"invalidReason":"invalid_exact_evm_signature","payer":"0x4f560c8ACf1EC68294F667F05007676A790bBb90"}
```

The app also rejects a changed `to`, `value`, `asset` or `network` locally before
it reaches the facilitator. Before signing, the client reads
`DOMAIN_SEPARATOR()` from the token contract and compares it with the computed
EIP-712 domain; a mismatch returns `domain_separator_mismatch` without asking
the wallet for a signature.

### Zero balance

A fresh, unfunded signer produced:

```
empty-wallet-reason=invalid_exact_evm_insufficient_balance
```

The UI maps this to the faucet message at `https://faucet.circle.com`, not a
generic failure.

### Signature mismatch and recovery

A signer that reported `0x3C44CdDdB6a900fa2b585dd299e03d12FA4293BC` but signed
with another key was recovered as
`0x4f560c8ACf1EC68294F667F05007676A790bBb90`. The client rebuilt the
authorisation for the recovered account, signed again, and settled successfully.
The final `authorization.from` was the recovered account.

### Network dropped mid-settlement

A server that closed the connection after reading `PAYMENT-SIGNATURE` produced:

```
drop-reason=network_error
```

The client reports a recoverable state and tells the user to check Recent
activity before retrying. It does not report success.

## Notes on the brief

- The UI mockup says `€3.00 per task` and `€1.00` auto-approve, but the supplied
  `X402Allowance` defaults are `300_000` (0.30 USDC) and `100_000` (0.10 USDC).
  The app follows the atomic defaults and renders USDC from them.
- The x402 sheet in the mockup renders EUR. This build renders USDC amounts
  because the asset is USDC; the wallet summary uses a 1:1 display conversion
  for the EUR total, rounded to cents.
- The reference Python server is a signing UI, not a 402 resource server. The
  live test therefore uses a small proper resource server in
  `tools/x402_resource_server.py` for the controlled merchant delta, and the
  public Quicknode endpoint for the in-app run.
- The public `x402.org` facilitator supports Base Sepolia only. The network and
  asset are configurable; no mainnet facilitator key is bundled.
- The release APK ships no private key. Settlement in this evidence run used the
  debug-only in-memory signer. A production build needs an external wallet or
  signer bridge; the `X402Signer` interface is the integration point.
