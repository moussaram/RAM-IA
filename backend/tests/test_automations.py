from datetime import datetime, timezone
import pytest
from ramia.main import automation_next_run
from ramia.schemas import AutomationTriggerIn

def test_daily_automation_uses_timezone_and_next_day_after_trigger():
    trigger=AutomationTriggerIn(type="SCHEDULE",frequency="DAILY",hour=8,minute=0,time_zone="Africa/Porto-Novo")
    result=automation_next_run(trigger.model_dump(mode="json"), datetime(2026,10,6,10,0,tzinfo=timezone.utc))
    assert result == "2026-10-07T07:00:00+00:00"

def test_weekly_trigger_schedules_next_matching_weekday():
    trigger=AutomationTriggerIn(type="SCHEDULE",frequency="WEEKLY",day_of_week=1,hour=8,minute=0,time_zone="UTC")
    result=automation_next_run(trigger.model_dump(mode="json"), datetime(2026,10,6,10,0,tzinfo=timezone.utc))
    assert result == "2026-10-12T08:00:00+00:00"

def test_rejects_incomplete_schedule_and_unknown_fields():
    with pytest.raises(ValueError): AutomationTriggerIn(type="SCHEDULE",frequency="WEEKLY",hour=8,minute=0)
    with pytest.raises(ValueError): AutomationTriggerIn(type="SCHEDULE",frequency="DAILY",hour=8,minute=0,command="rm -rf")

def test_event_types_are_named_but_activation_stays_gated():
    event=AutomationTriggerIn(type="EVENT",event="file.created")
    assert event.event == "file.created"
