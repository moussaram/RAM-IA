import json
import pytest
from types import SimpleNamespace
from fastapi import HTTPException
import ramia.db as dbmod
import ramia.main as main


def test_task_confirmation_only_allows_planned_or_redirected(tmp_path,monkeypatch):
    monkeypatch.setattr(dbmod,"settings",SimpleNamespace(database_path=str(tmp_path/"tasks.sqlite3")))
    monkeypatch.setattr(main,"connect",dbmod.connect)
    dbmod.initialize()
    user_id="11111111-1111-4111-8111-111111111111"
    with dbmod.connect() as db:
        db.execute("INSERT INTO users VALUES(?,?,?,?,?,?,?)",(user_id,"Test User","test_user","task@example.com","hash","account_active","2026-01-01T00:00:00+00:00"))
        for task_id,status in (("planned-task","PLANNED"),("redirected-task","REDIRECTED"),("cancelled-task","CANCELED")):
            db.execute("INSERT INTO agent_tasks VALUES(?,?,?,?,?,?,?,NULL)",(task_id,user_id,"Test action",json.dumps({"steps":[{"action":"web.open"}]}),status,"HIGH","2026-01-01T00:00:00+00:00"))
    user={"id":user_id}
    assert main.confirm("planned-task",main.ConfirmIn(confirmed=True),user)["status"]=="CONFIRMED"
    assert main.confirm("planned-task",main.ConfirmIn(confirmed=True),user)["already_confirmed"] is True
    assert main.confirm("redirected-task",main.ConfirmIn(confirmed=True),user)["status"]=="CONFIRMED"
    assert main.confirm("cancelled-task",main.ConfirmIn(confirmed=False),user)["already_canceled"] is True
    with pytest.raises(HTTPException) as error:
        main.confirm("cancelled-task",main.ConfirmIn(confirmed=True),user)
    assert error.value.status_code==409
