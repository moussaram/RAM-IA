from types import SimpleNamespace
import sqlite3
import ramia.db as dbmod

def test_database_schema_initializes(tmp_path,monkeypatch):
    location=tmp_path/'ram.sqlite3'
    monkeypatch.setattr(dbmod,'settings',SimpleNamespace(database_path=str(location)))
    dbmod.initialize()
    with dbmod.connect() as db:
        names={r['name'] for r in db.execute("SELECT name FROM sqlite_master WHERE type='table'")}
    assert {'users','sessions','subscriptions','payments','payment_events','usage_quotas','conversations','messages','memories','agent_tasks','action_logs','automations','automation_runs','newsletter_subscribers'} <= names
