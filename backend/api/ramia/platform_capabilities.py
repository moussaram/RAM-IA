"""Single capability contract shared by Android, desktop and web clients."""
from __future__ import annotations

DESKTOP=["windows","macos","linux"]
CLIENTS=["android",*DESKTOP,"web"]
CAPABILITIES={
 "voice_io":{"available_on":CLIENTS,"server":True},
 "conversation":{"available_on":CLIENTS,"server":True},
 "agent_tool_loop":{"available_on":CLIENTS,"server":True},
 "persistent_memory":{"available_on":CLIENTS,"server":True},
 "skills":{"available_on":CLIENTS,"server":True},
 "browser_missions":{"available_on":CLIENTS,"server":True},
 "local_device_actions":{"available_on":["android"],"server":False,"confirmation_required":True},
 "local_desktop_actions":{"available_on":DESKTOP,"server":False,"confirmation_required":True},
 "vision":{"available_on":CLIENTS,"server":True,"consent_required":True},
 "sandbox_python":{"available_on":CLIENTS,"server":True,"confirmation_required":True},
 "subagents":{"available_on":CLIENTS,"server":True},
 "scheduled_reminders":{"available_on":CLIENTS,"server":True},
 "mcp_connectors":{"available_on":CLIENTS,"server":True},
 "telegram_gateway":{"available_on":CLIENTS,"server":True},
}
def capability_manifest()->dict:
    return {"version":2,"availability_semantics":"available_on indique les clients autorisés à consommer l API ; cela ne certifie pas que leur interface native est intégrée.","client_ui_status":{"android":"partial","windows":"not_verified","macos":"not_verified","linux":"partial","web":"not_verified"},"capabilities":CAPABILITIES}
