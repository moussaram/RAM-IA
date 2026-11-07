from urllib.parse import parse_qs, urlparse
from types import SimpleNamespace

from fastapi.testclient import TestClient

import ramia.db as dbmod
import ramia.main as main
import ramia.security as security


def test_newsletter_requires_confirmation_and_supports_unsubscribe(tmp_path, monkeypatch):
    monkeypatch.setattr(dbmod, "settings", SimpleNamespace(database_path=str(tmp_path / "newsletter.sqlite3")))
    monkeypatch.setattr(main, "settings", SimpleNamespace(jwt_secret="n" * 40, public_base_url="https://api.example.test"))
    monkeypatch.setattr(security, "settings", SimpleNamespace(jwt_secret="n" * 40))
    sent = {}
    monkeypatch.setattr(main, "send_newsletter_confirmation", lambda email, confirm, unsubscribe: sent.update(email=email, confirm=confirm, unsubscribe=unsubscribe) or True)

    with TestClient(main.app) as client:
        response = client.post("/newsletter/subscribe", json={"email": "reader@example.test", "consent": True, "website": ""})
        assert response.status_code == 202
        assert response.json()["status"] == "confirmation_required"
        confirm_token = parse_qs(urlparse(sent["confirm"]).query)["token"][0]
        unsubscribe_token = parse_qs(urlparse(sent["unsubscribe"]).query)["token"][0]
        assert client.get("/newsletter/confirm", params={"token": confirm_token}).status_code == 200
        assert client.post("/newsletter/confirm", data={"token": confirm_token}).status_code == 200
        with dbmod.connect() as db:
            row = db.execute("SELECT verified_at,confirmation_hash FROM newsletter_subscribers WHERE email=?", ("reader@example.test",)).fetchone()
        assert row["verified_at"] and row["confirmation_hash"] is None
        assert client.get("/newsletter/unsubscribe", params={"token": unsubscribe_token}).status_code == 200
        assert client.post("/newsletter/unsubscribe", data={"token": unsubscribe_token}).status_code == 200
        with dbmod.connect() as db:
            assert db.execute("SELECT 1 FROM newsletter_subscribers WHERE email=?", ("reader@example.test",)).fetchone() is None


def test_newsletter_requires_explicit_consent():
    with TestClient(main.app) as client:
        response = client.post("/newsletter/subscribe", json={"email": "reader@example.test"})
    assert response.status_code == 422
