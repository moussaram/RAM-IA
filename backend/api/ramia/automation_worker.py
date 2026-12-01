"""Durable SQLite-backed automation scheduler for single-worker deployments.

This worker executes only the notification.remind action already allowed by the
automation API. It persists a user inbox event; it never sends messages or runs
arbitrary commands. A production multi-worker deployment should move this loop
to one dedicated worker process and use PostgreSQL row locking.
"""
from __future__ import annotations
import calendar, json, logging, threading, time, uuid
from datetime import datetime, timedelta, timezone
from zoneinfo import ZoneInfo
from .db import connect

logger=logging.getLogger(__name__)
_stop=threading.Event()
_thread:threading.Thread|None=None

def _next(trigger:dict, after:datetime)->str|None:
    freq=trigger.get("frequency")
    if freq in {"ONCE","DELAY"}: return None
    zone=ZoneInfo(trigger.get("time_zone") or "UTC")
    local=after.astimezone(zone)
    candidate=local.replace(hour=trigger["hour"],minute=trigger["minute"],second=0,microsecond=0)
    if freq=="DAILY":
        if candidate<=local: candidate+=timedelta(days=1)
    elif freq=="WEEKLY":
        candidate+=timedelta(days=(trigger["day_of_week"]-local.isoweekday())%7)
        if candidate<=local: candidate+=timedelta(days=7)
    elif freq=="MONTHLY":
        day=min(trigger["day_of_month"],calendar.monthrange(candidate.year,candidate.month)[1])
        candidate=candidate.replace(day=day)
        if candidate<=local:
            month=candidate.month+1; year=candidate.year+(month>12); month=(month-1)%12+1
            candidate=candidate.replace(year=year,month=month,day=min(trigger["day_of_month"],calendar.monthrange(year,month)[1]))
    return candidate.astimezone(timezone.utc).isoformat()

def run_due_once(now:datetime|None=None)->int:
    current=now or datetime.now(timezone.utc)
    stamp=current.isoformat()
    processed=0
    # Claim one row at a time under BEGIN IMMEDIATE to prevent duplicate runs.
    while True:
        with connect() as db:
            db.execute("BEGIN IMMEDIATE")
            row=db.execute("""SELECT a.*,s.plan,s.status subscription_status,s.current_period_end
                FROM automations a JOIN subscriptions s ON s.user_id=a.user_id
                WHERE a.status='ACTIVE' AND a.is_running=0 AND a.next_run IS NOT NULL
                AND a.next_run<=? AND s.plan IN ('ULTRA','AGENT') AND s.status='ACTIVE'
                AND (s.current_period_end IS NULL OR s.current_period_end>?)
                ORDER BY a.next_run LIMIT 1""",(stamp,stamp)).fetchone()
            if not row: break
            run_id=str(uuid.uuid4()); started=current.isoformat()
            changed=db.execute("UPDATE automations SET is_running=1 WHERE id=? AND is_running=0 AND status='ACTIVE'",(row["id"],))
            if changed.rowcount!=1: continue
            db.execute("INSERT INTO automation_runs(id,automation_id,started_at,status,steps_json) VALUES(?,?,?,'RUNNING','[]')",(run_id,row["id"],started))
            actions=json.loads(row["actions_json"]); results=[]; error=None
            for action in actions:
                if action.get("tool")!="notification.remind" or set(action.get("arguments",{}))!={"text"}:
                    error="Action non prise en charge par le worker serveur."
                    results.append({"tool":action.get("tool"),"status":"FAILED","error":error})
                    if row["failure_policy"]=="STOP": break
                    continue
                body=action["arguments"]["text"]
                if not isinstance(body,str) or not body.strip() or len(body)>500:
                    error="Contenu du rappel invalide."
                    results.append({"tool":"notification.remind","status":"FAILED","error":error})
                    if row["failure_policy"]=="STOP": break
                    continue
                db.execute("INSERT INTO agent_notifications(id,user_id,automation_id,title,body,created_at) VALUES(?,?,?,?,?,?)",
                           (str(uuid.uuid4()),row["user_id"],row["id"],row["name"],body,started))
                results.append({"tool":"notification.remind","status":"SUCCEEDED"})
            failed=any(item["status"]=="FAILED" for item in results)
            status="FAILED" if failed else "SUCCEEDED"
            trigger=json.loads(row["trigger_json"])
            next_run=_next(trigger,current+timedelta(seconds=1))
            if failed or next_run is None:
                new_status="ERROR" if failed else "DISABLED"
            else: new_status="ACTIVE"
            db.execute("UPDATE automation_runs SET ended_at=?,status=?,steps_json=?,error=?,result_summary=? WHERE id=?",
                       (started,status,json.dumps(results,ensure_ascii=False),error,
                        "Rappel ajouté à la boîte de notifications." if not failed else error,run_id))
            db.execute("""UPDATE automations SET is_running=0,last_run=?,last_result=?,run_count=run_count+1,
                next_run=?,status=? WHERE id=?""",(started,error or "Rappel ajouté à la boîte de notifications.",next_run,new_status,row["id"]))
            processed+=1
    return processed

def _loop():
    while not _stop.is_set():
        try: run_due_once()
        except Exception:
            logger.exception("Échec du cycle du worker d’automatisation RAM IA")
        _stop.wait(5)

def start():
    global _thread
    if _thread and _thread.is_alive(): return
    _stop.clear(); _thread=threading.Thread(target=_loop,name="ramia-automation-worker",daemon=True); _thread.start()

def stop():
    _stop.set()
    if _thread: _thread.join(timeout=2)
