from datetime import datetime, timezone
from types import SimpleNamespace
from ramia.db import initialize, connect
from ramia import automation_worker

def test_due_automation_persists_notification_and_disables_one_shot(tmp_path,monkeypatch):
    db_path=tmp_path/"worker.sqlite3"
    from ramia import db
    monkeypatch.setattr(db,"settings",SimpleNamespace(database_path=str(db_path)))
    initialize()
    user_id="11111111-1111-4111-8111-111111111111"
    now="2026-12-01T10:00:00+00:00"
    with connect() as conn:
        conn.execute("INSERT INTO users VALUES(?,?,?,?,?,?,?)",(user_id,"Test","test_user","worker@example.com","hash","account_active",now))
        conn.execute("INSERT INTO subscriptions(id,user_id,plan,status) VALUES(?,?,?,?)",("sub1",user_id,"ULTRA","ACTIVE"))
        conn.execute("""INSERT INTO automations(id,user_id,name,status,trigger_json,conditions_json,actions_json,
            requires_confirmation,failure_policy,created_at,next_run) VALUES(?,?,?,'ACTIVE',?,'[]',?,0,'STOP',?,?)""",
            ("auto1",user_id,"Rappel test",'{"type":"SCHEDULE","frequency":"ONCE","at_epoch_millis":1796120000000}',
             '[{"tool":"notification.remind","arguments":{"text":"Tester RAM IA"},"requires_confirmation":false}]',now,"2026-12-01T09:59:00+00:00"))
    count=automation_worker.run_due_once(datetime(2026,12,1,10,0,tzinfo=timezone.utc))
    assert count==1
    with connect() as conn:
        notice=conn.execute("SELECT * FROM agent_notifications WHERE user_id=?",(user_id,)).fetchone()
        automation=conn.execute("SELECT status,is_running,run_count FROM automations WHERE id='auto1'").fetchone()
        run=conn.execute("SELECT status FROM automation_runs WHERE automation_id='auto1'").fetchone()
    assert notice["body"]=="Tester RAM IA"
    assert automation["status"]=="DISABLED" and automation["is_running"]==0 and automation["run_count"]==1
    assert run["status"]=="SUCCEEDED"
