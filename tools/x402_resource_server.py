#!/usr/bin/env python3
"""Local x402 v2 resource server used to prove settlement and replay rules.

    X402_MERCHANT_KEY_FILE=/path/to/merchant.key python3 tools/x402_resource_server.py

The payer signs EIP-3009; this server verifies and settles through the public
x402.org facilitator. It holds no payer key.
"""
import base64
import json
import os
import secrets
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

import requests
from eth_account import Account
from eth_account.messages import encode_typed_data
from web3 import Web3

RPC = os.environ.get("BASE_SEPOLIA_RPC", "https://sepolia.base.org")
FACILITATOR = os.environ.get("X402_FACILITATOR", "https://x402.org/facilitator")
NETWORK = os.environ.get("X402_NETWORK", "eip155:84532")
CHAIN_ID = 84532
USDC = Web3.to_checksum_address("0x036CbD53842c5426634e7929541eC2318f3dCF7e")
AMOUNT = int(os.environ.get("X402_AMOUNT", "420000"))  # 0.42 USDC
PORT = int(os.environ.get("PORT", "8789"))

merchant_file = os.environ.get("X402_MERCHANT_KEY_FILE", "")
if os.environ.get("X402_MERCHANT"):
    MERCHANT = Web3.to_checksum_address(os.environ["X402_MERCHANT"])
elif merchant_file:
    MERCHANT = Account.from_key(open(merchant_file).read().strip()).address
else:
    raise SystemExit("Set X402_MERCHANT or X402_MERCHANT_KEY_FILE")


def requirement(host):
    return {
        "scheme": "exact",
        "network": NETWORK,
        "amount": str(AMOUNT),
        "asset": USDC,
        "payTo": MERCHANT,
        "maxTimeoutSeconds": 600,
        "extra": {"name": "USDC", "version": "2", "assetTransferMethods": ["eip-3009"]},
    }


def resource(host, path="/paid-data"):
    return {
        "url": f"http://{host}{path}",
        "description": "HelperBee premium market data",
        "mimeType": "application/json",
    }


def typed_for(auth):
    return {
        "domain": {
            "name": "USDC",
            "version": "2",
            "chainId": CHAIN_ID,
            "verifyingContract": USDC,
        },
        "types": {
            "EIP712Domain": [
                {"name": "name", "type": "string"},
                {"name": "version", "type": "string"},
                {"name": "chainId", "type": "uint256"},
                {"name": "verifyingContract", "type": "address"},
            ],
            "TransferWithAuthorization": [
                {"name": "from", "type": "address"},
                {"name": "to", "type": "address"},
                {"name": "value", "type": "uint256"},
                {"name": "validAfter", "type": "uint256"},
                {"name": "validBefore", "type": "uint256"},
                {"name": "nonce", "type": "bytes32"},
            ],
        },
        "primaryType": "TransferWithAuthorization",
        "message": auth,
    }


class Handler(BaseHTTPRequestHandler):
    def log_message(self, *args):
        print(self.command, self.path, flush=True)

    def send_json(self, code, body, extra_headers=None):
        raw = json.dumps(body).encode()
        self.send_response(code)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(raw)))
        self.send_header("Cache-Control", "no-store")
        for key, value in (extra_headers or {}).items():
            self.send_header(key, value)
        self.end_headers()
        self.wfile.write(raw)

    def do_GET(self):
        if self.path == "/paid-data":
            self.send_json(200, {"data": "premium market data"})
        elif self.path == "/config":
            self.send_json(200, {"merchant": MERCHANT, "amount": str(AMOUNT), "network": NETWORK})
        else:
            self.send_json(404, {"error": "not found"})

    def do_POST(self):
        if self.path not in ("/paid-data", "/drop"):
            self.send_json(404, {"error": "not found"})
            return
        length = int(self.headers.get("Content-Length", "0"))
        request_body = json.loads(self.rfile.read(length) or b"{}")
        host = self.headers.get("Host", f"127.0.0.1:{PORT}")
        req = requirement(host)
        res = resource(host, self.path)
        signature_header = self.headers.get("PAYMENT-SIGNATURE")
        if not signature_header:
            challenge = {
                "x402Version": 2,
                "error": "payment required",
                "resource": res,
                "accepts": [req],
            }
            encoded = base64.b64encode(json.dumps(challenge).encode()).decode()
            self.send_json(402, challenge, {"PAYMENT-REQUIRED": encoded})
            return
        if self.path == "/drop":
            # Simulate a connection dying after the signed request left the app.
            self.close_connection = True
            return
        try:
            payload = json.loads(base64.b64decode(signature_header))
        except Exception:
            self.send_json(400, {"error": "bad payment signature header"})
            return
        accepted = payload.get("accepted", {})
        auth = payload.get("payload", {}).get("authorization", {})
        signature = payload.get("payload", {}).get("signature", "")
        if (str(accepted.get("payTo", "")).lower() != MERCHANT.lower()
                or str(accepted.get("amount")) != str(AMOUNT)
                or str(auth.get("to", "")).lower() != MERCHANT.lower()
                or str(auth.get("value")) != str(AMOUNT)):
            self.send_json(400, {"error": "authorisation does not match requirements"})
            return
        try:
            recovered = Account.recover_message(
                encode_typed_data(full_message=typed_for(auth)),
                signature=signature,
            )
        except Exception as error:
            self.send_json(400, {"error": f"recover failed: {error}"})
            return
        if recovered.lower() != str(auth.get("from", "")).lower():
            self.send_json(
                400,
                {
                    "error": "signature does not match authorization.from",
                    "recovered": recovered,
                    "expected": auth.get("from"),
                },
            )
            return
        request = {
            "x402Version": 2,
            "paymentPayload": payload,
            "paymentRequirements": accepted,
        }
        verify = requests.post(f"{FACILITATOR}/verify", json=request, timeout=60)
        if verify.status_code != 200:
            self.send_json(502, {"error": "verify failed", "raw": verify.text[:500]})
            return
        verified = verify.json()
        if not verified.get("isValid"):
            response = {
                "success": False,
                "errorReason": verified.get("invalidReason"),
                "errorMessage": verified.get("invalidMessage"),
                "transaction": "",
                "network": NETWORK,
                "payer": verified.get("payer", recovered),
            }
            header = base64.b64encode(json.dumps(response).encode()).decode()
            self.send_json(402, {"error": "payment rejected", "verify": verified}, {"PAYMENT-RESPONSE": header})
            return
        settle = requests.post(f"{FACILITATOR}/settle", json=request, timeout=120)
        if settle.status_code != 200:
            self.send_json(502, {"error": "settle failed", "raw": settle.text[:500]})
            return
        settlement = settle.json()
        header = base64.b64encode(json.dumps(settlement).encode()).decode()
        if not settlement.get("success"):
            self.send_json(402, {"error": "settlement rejected", "settle": settlement}, {"PAYMENT-RESPONSE": header})
            return
        self.send_json(
            200,
            {
                "data": "premium market data",
                "request": request_body,
                "merchant": MERCHANT,
                "amount": str(AMOUNT),
                "tx": settlement.get("transaction"),
            },
            {"PAYMENT-RESPONSE": header},
        )


if __name__ == "__main__":
    print(f"http://127.0.0.1:{PORT}/paid-data merchant={MERCHANT} amount={AMOUNT} network={NETWORK}", flush=True)
    ThreadingHTTPServer(("127.0.0.1", PORT), Handler).serve_forever()
