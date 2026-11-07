import hashlib
import hmac
import time
from types import SimpleNamespace

import ramia.main as main


def test_webhook_signature_uses_timestamp_and_raw_body(monkeypatch):
    secret = "test-signing-secret"
    monkeypatch.setattr(main, "settings", SimpleNamespace(saspay_webhook_secret=secret))
    body = b'{"event":"transaction.success","data":{"id":"provider-id"}}'
    timestamp = str(int(time.time()))
    signature = hmac.new(secret.encode(), timestamp.encode() + b"." + body, hashlib.sha256).hexdigest()
    assert main.webhook_signature_valid(body, signature, timestamp)
    assert not main.webhook_signature_valid(body + b" ", signature, timestamp)
    assert not main.webhook_signature_valid(body, signature, str(int(timestamp) - 301))


def test_subscription_prices_are_server_defined():
    assert main.PAYMENT_PRICES == {"momo": (23000, "XOF"), "card": (4000, "USD")}


def test_verified_amounts_are_normalized():
    assert main.normalized_amount("23000") == "23000.00"
    assert main.normalized_amount("40.00") == "40.00"
    assert main.normalized_amount("invalid") == ""
