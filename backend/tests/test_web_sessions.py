import uuid
from types import SimpleNamespace

from fastapi.testclient import TestClient

import ramia.db as dbmod
import ramia.main as main
import ramia.security as security


def test_web_login_keeps_other_device_session(tmp_path, monkeypatch):
    secret = "m" * 40
    monkeypatch.setattr(dbmod, "settings", SimpleNamespace(database_path=str(tmp_path / "sessions.sqlite3")))
    monkeypatch.setattr(main, "settings", SimpleNamespace(jwt_secret=secret, access_minutes=30, refresh_days=30))
    monkeypatch.setattr(security, "settings", SimpleNamespace(jwt_secret=secret, access_minutes=30))
    dbmod.initialize()
    user_id = str(uuid.uuid4())
    with dbmod.connect() as db:
        db.execute("INSERT INTO users VALUES(?,?,?,?,?,?,?)", (user_id, "RAM User", "ram_user", "ram@example.test", security.hash_password("a secure passphrase 123"), "account_active", "2026-01-01T00:00:00+00:00"))

    with TestClient(main.app) as client:
        android = client.post("/auth/login", json={"email": "ram@example.test", "password": "a secure passphrase 123", "device_id": "android-device"})
        web = client.post("/auth/login", json={"email": "ram@example.test", "password": "a secure passphrase 123", "device_id": "web-device"})
    assert android.status_code == 200 and web.status_code == 200
    with dbmod.connect() as db:
        sessions = db.execute("SELECT device_id,revoked_at FROM sessions WHERE user_id=?", (user_id,)).fetchall()
    assert {row["device_id"] for row in sessions} == {"android-device", "web-device"}
    assert all(row["revoked_at"] is None for row in sessions)
