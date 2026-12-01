from types import SimpleNamespace
import pytest
from fastapi import HTTPException
import ramia.db as dbmod
import ramia.main as main


def _database(tmp_path,monkeypatch):
    monkeypatch.setattr(dbmod,"settings",SimpleNamespace(database_path=str(tmp_path/"reset.sqlite3")))
    dbmod.initialize()
    monkeypatch.setattr(main,"check_auth_limit",lambda *args,**kwargs:None)
    monkeypatch.setattr(main,"record_auth_attempt",lambda *args,**kwargs:None)
    monkeypatch.setattr(main,"hash_code",lambda value:"code-hash:"+value)
    monkeypatch.setattr(main,"hash_password",lambda value:"password-hash:"+value)


def test_password_reset_is_one_time_and_revokes_existing_sessions(tmp_path,monkeypatch):
    _database(tmp_path,monkeypatch)
    user_id="22222222-2222-4222-8222-222222222222"
    with dbmod.connect() as db:
        db.execute("INSERT INTO users VALUES(?,?,?,?,?,?,?)",(user_id,"Test User","reset_user","reset@example.com","old-password-hash","email_verified","2026-01-01T00:00:00+00:00"))
        db.execute("INSERT INTO sessions VALUES(?,?,?,?,?,?,NULL)",("session-1",user_id,"refresh-hash","desktop","2026-01-01T00:00:00+00:00",9999999999))
    sent=[]
    monkeypatch.setattr(main,"new_code",lambda:"123456")
    monkeypatch.setattr(main,"send_password_reset",lambda email,code:sent.append((email,code)) or True)
    response=main.forgot_password(main.PasswordResetRequestIn(email="reset@example.com"))
    assert response["status"]=="if_account_exists_email_sent"
    assert sent==[("reset@example.com","123456")]
    result=main.reset_password(main.PasswordResetIn(email="reset@example.com",code="123456",new_password="a-new-strong-password"))
    assert result["status"]=="password_reset"
    with dbmod.connect() as db:
        user=db.execute("SELECT password_hash FROM users WHERE id=?",(user_id,)).fetchone()
        session=db.execute("SELECT revoked_at FROM sessions WHERE id='session-1'").fetchone()
        reset=db.execute("SELECT used_at FROM password_resets WHERE user_id=?",(user_id,)).fetchone()
    assert user["password_hash"]=="password-hash:a-new-strong-password"
    assert session["revoked_at"] is not None
    assert reset["used_at"] is not None
    with pytest.raises(HTTPException) as error:
        main.reset_password(main.PasswordResetIn(email="reset@example.com",code="123456",new_password="another-strong-password"))
    assert error.value.status_code==400


def test_forgot_password_does_not_reveal_unknown_accounts(tmp_path,monkeypatch):
    _database(tmp_path,monkeypatch)
    sent=[]
    monkeypatch.setattr(main,"send_password_reset",lambda email,code:sent.append((email,code)) or True)
    response=main.forgot_password(main.PasswordResetRequestIn(email="missing@example.com"))
    assert response["status"]=="if_account_exists_email_sent"
    assert sent==[]
