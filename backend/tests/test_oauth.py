from types import SimpleNamespace

import pytest
from fastapi import HTTPException

from ramia import db
from ramia.main import get_or_create_oauth_user, oauth_exchange
from ramia.schemas import OAuthExchangeIn
import ramia.main as main


def _oauth_db(tmp_path, monkeypatch):
    monkeypatch.setattr(db, "settings", SimpleNamespace(database_path=str(tmp_path / "oauth.sqlite3")))
    db.initialize()
    monkeypatch.setattr(main, "hash_password", lambda value: "oauth-placeholder-hash")


def test_verified_provider_links_existing_account_and_reuses_identity(tmp_path, monkeypatch):
    _oauth_db(tmp_path, monkeypatch)
    user_id = "11111111-1111-4111-8111-111111111111"
    with db.connect() as conn:
        conn.execute(
            "INSERT INTO users VALUES(?,?,?,?,?,?,?)",
            (user_id, "Existing User", "existing_user", "person@example.com", "hash",
             "email_pending_verification", "2026-12-01T00:00:00+00:00"),
        )

    identity = {
        "provider": "google",
        "subject": "google-subject-123",
        "email": "person@example.com",
        "name": "Existing User",
        "email_verified": True,
    }
    assert get_or_create_oauth_user(identity) == user_id
    assert get_or_create_oauth_user(identity) == user_id

    with db.connect() as conn:
        user = conn.execute("SELECT account_status FROM users WHERE id=?", (user_id,)).fetchone()
        links = conn.execute("SELECT COUNT(*) AS n FROM oauth_accounts WHERE user_id=?", (user_id,)).fetchone()
    assert user["account_status"] == "account_active"
    assert links["n"] == 1


def test_new_verified_oauth_identity_creates_free_account(tmp_path, monkeypatch):
    _oauth_db(tmp_path, monkeypatch)
    identity = {
        "provider": "github",
        "subject": "github-user-42",
        "email": "new.person@example.com",
        "name": "New Person",
        "email_verified": True,
    }
    user_id = get_or_create_oauth_user(identity)
    with db.connect() as conn:
        user = conn.execute("SELECT name,email,account_status FROM users WHERE id=?", (user_id,)).fetchone()
        plan = conn.execute("SELECT plan,status FROM subscriptions WHERE user_id=?", (user_id,)).fetchone()
    assert user["name"] == "New Person"
    assert user["email"] == "new.person@example.com"
    assert user["account_status"] == "account_active"
    assert tuple(plan) == ("FREE", "FREE")


def test_unverified_provider_email_cannot_create_account(tmp_path, monkeypatch):
    _oauth_db(tmp_path, monkeypatch)
    identity = {
        "provider": "google",
        "subject": "unverified-subject",
        "email": "unverified@example.com",
        "name": "Unverified",
        "email_verified": False,
    }
    with pytest.raises(HTTPException) as error:
        get_or_create_oauth_user(identity)
    assert error.value.status_code == 403


def test_oauth_exchange_code_is_single_use(tmp_path, monkeypatch):
    _oauth_db(tmp_path, monkeypatch)
    monkeypatch.setattr(main, "check_request_limit", lambda *args, **kwargs: None)
    user_id = "22222222-2222-4222-8222-222222222222"
    code = "one-time-oauth-code-value-long-enough"
    with db.connect() as conn:
        conn.execute(
            "INSERT INTO users VALUES(?,?,?,?,?,?,?)",
            (user_id, "OAuth User", "oauth_user", "oauth@example.com", "hash",
             "account_active", "2026-12-01T00:00:00+00:00"),
        )
        conn.execute(
            "INSERT INTO oauth_login_codes(code_hash,user_id,expires_at,used_at) VALUES(?,?,?,NULL)",
            (main.token_hash(code), user_id, 2_000_000_000),
        )
    monkeypatch.setattr(main, "session", lambda conn, uid, device_id=None: {
        "access_token": "access", "refresh_token": "refresh", "device_id": device_id
    })
    result = oauth_exchange(OAuthExchangeIn(code=code, device_id="web-test"))
    assert result["device_id"] == "web-test"
    with pytest.raises(HTTPException) as error:
        oauth_exchange(OAuthExchangeIn(code=code))
    assert error.value.status_code == 400


def test_suspended_existing_account_cannot_be_linked_or_reactivated(tmp_path, monkeypatch):
    _oauth_db(tmp_path, monkeypatch)
    user_id = "33333333-3333-4333-8333-333333333333"
    with db.connect() as conn:
        conn.execute(
            "INSERT INTO users VALUES(?,?,?,?,?,?,?)",
            (user_id, "Suspended User", "suspended_user", "suspended@example.com", "hash",
             "suspended", "2026-12-01T00:00:00+00:00"),
        )

    identity = {
        "provider": "google",
        "subject": "google-suspended-user",
        "email": "suspended@example.com",
        "name": "Suspended User",
        "email_verified": True,
    }
    with pytest.raises(HTTPException) as error:
        get_or_create_oauth_user(identity)
    assert error.value.status_code == 403

    with db.connect() as conn:
        user = conn.execute("SELECT account_status FROM users WHERE id=?", (user_id,)).fetchone()
        links = conn.execute("SELECT COUNT(*) AS n FROM oauth_accounts WHERE user_id=?", (user_id,)).fetchone()
    assert user["account_status"] == "suspended"
    assert links["n"] == 0


def test_previously_linked_suspended_account_cannot_login_again(tmp_path, monkeypatch):
    _oauth_db(tmp_path, monkeypatch)
    user_id = "44444444-4444-4444-8444-444444444444"
    with db.connect() as conn:
        conn.execute(
            "INSERT INTO users VALUES(?,?,?,?,?,?,?)",
            (user_id, "Blocked User", "blocked_user", "blocked@example.com", "hash",
             "suspended", "2026-12-01T00:00:00+00:00"),
        )
        conn.execute(
            "INSERT INTO oauth_accounts(provider,provider_subject,user_id,created_at) VALUES(?,?,?,?)",
            ("github", "github-blocked-user", user_id, "2026-12-01T00:00:00+00:00"),
        )
    identity = {
        "provider": "github",
        "subject": "github-blocked-user",
        "email": "blocked@example.com",
        "name": "Blocked User",
        "email_verified": True,
    }
    with pytest.raises(HTTPException) as error:
        get_or_create_oauth_user(identity)
    assert error.value.status_code == 403

    with db.connect() as conn:
        user = conn.execute("SELECT account_status FROM users WHERE id=?", (user_id,)).fetchone()
    assert user["account_status"] == "suspended"
