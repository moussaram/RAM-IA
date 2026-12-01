from types import SimpleNamespace
import pytest
from fastapi import HTTPException
from ramia import db
from ramia.schemas import AutomationStatusIn
from ramia.main import set_automation_status


def test_pausing_automation_cancels_inflight_run_and_clears_lock(tmp_path,monkeypatch):
    monkeypatch.setattr(db,"settings",SimpleNamespace(database_path=str(tmp_path/"automation-status.sqlite3")))
    db.initialize()
    user_id="11111111-1111-4111-8111-111111111111"
    stamp="2026-12-01T10:00:00+00:00"
    with db.connect() as conn:
        conn.execute("INSERT INTO users VALUES(?,?,?,?,?,?,?)",(user_id,"Test","test_user","status@example.com","hash","account_active",stamp))
        conn.execute("""INSERT INTO automations(id,user_id,name,status,trigger_json,conditions_json,actions_json,
            requires_confirmation,failure_policy,created_at,next_run,is_running)
            VALUES(?,?,?,'ACTIVE','{}','[]','[]',0,'STOP',?,?,1)""",("auto1",user_id,"Rappel",stamp,stamp))
        conn.execute("INSERT INTO automation_runs(id,automation_id,started_at,status,steps_json) VALUES(?,?,?,'RUNNING','[]')",("run1","auto1",stamp))
    result=set_automation_status("auto1",AutomationStatusIn(status="PAUSED"),{"id":user_id})
    assert result=={"status":"PAUSED"}
    with db.connect() as conn:
        automation=conn.execute("SELECT status,is_running FROM automations WHERE id='auto1'").fetchone()
        run=conn.execute("SELECT status,ended_at,error FROM automation_runs WHERE id='run1'").fetchone()
    assert automation["status"]=="PAUSED" and automation["is_running"]==0
    assert run["status"]=="CANCELLED" and run["ended_at"] and "mise en pause" in run["error"]


def test_user_cannot_pause_another_accounts_automation(tmp_path,monkeypatch):
    monkeypatch.setattr(db,"settings",SimpleNamespace(database_path=str(tmp_path/"automation-owner.sqlite3")))
    db.initialize()
    stamp="2026-12-01T10:00:00+00:00"
    owner="11111111-1111-4111-8111-111111111111"
    other="22222222-2222-4222-8222-222222222222"
    with db.connect() as conn:
        conn.execute("INSERT INTO users VALUES(?,?,?,?,?,?,?)",(owner,"Owner","owner","owner@example.com","hash","account_active",stamp))
        conn.execute("INSERT INTO users VALUES(?,?,?,?,?,?,?)",(other,"Other","other","other@example.com","hash","account_active",stamp))
        conn.execute("""INSERT INTO automations(id,user_id,name,status,trigger_json,conditions_json,actions_json,
            requires_confirmation,failure_policy,created_at,next_run) VALUES(?,?,?,'ACTIVE','{}','[]','[]',0,'STOP',?,?)""",("auto1",owner,"Rappel",stamp,stamp))
    with pytest.raises(HTTPException) as error:
        set_automation_status("auto1",AutomationStatusIn(status="PAUSED"),{"id":other})
    assert error.value.status_code==404
