# Tools

Optional services and utilities for developing and testing the shop and payment
rails. None are required to build or run the Android app.

- `stripe-test-server/`  -  Express service that holds the Stripe **test** secret
  key, re-prices baskets, verifies the device-signed payment consent and creates
  test-mode PaymentIntents. Copy `.env.example` to `.env` and add your own test
  keys. See its [README](stripe-test-server/README.md).
- `x402_resource_server.py`  -  minimal x402 resource server for Base Sepolia.
  It needs a merchant address or a key file supplied through the environment;
  no key is stored here.

## Not included

- **Hermes Gadget SDK**  -  the ESP32 firmware, drivers and Linux bridge live in
  the upstream MIT project:
  <https://github.com/Adolanium/hermes-gadget-sdk>.
  Build, flashing and hardware tooling are documented there. Device flash dumps
  and NVS images are intentionally not part of this repository because they can
  contain Wi-Fi credentials and device keys.
- **Merchant storefront / MCP server**  -  a companion project. Point the app at
  your own endpoints in **Settings → Shop**.
