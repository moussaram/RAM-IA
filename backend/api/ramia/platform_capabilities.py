"""Single capability contract shared by Android, desktop and web clients."""
from __future__ import annotations

CAPABILITIES={
 "voice_io":{"available_on":["android","windows","macos","web"],"server":True},
 "conversation":{"available_on":["android","windows","macos","web"],"server":True},
 "agent_tool_loop":{"available_on":["android","windows","macos","web"],"server":True},
 "persistent_memory":{"available_on":["android","windows","macos","web"],"server":True},
 "skills":{"available_on":["android","windows","macos","web"],"server":True},
 "browser_missions":{"available_on":["android","windows","macos","web"],"server":True},
 "local_device_actions":{"available_on":["android"],"server":False,"confirmation_required":True},
 "local_desktop_actions":{"available_on":["windows","macos"],"server":False,"confirmation_required":True},
 "vision":{"available_on":["android","windows","macos","web"],"server":True,"consent_required":True},
 "sandbox_python":{"available_on":["android","windows","macos","web"],"server":True,"confirmation_required":True},
 "subagents":{"available_on":["android","windows","macos","web"],"server":True},
 "scheduled_reminders":{"available_on":["android","windows","macos","web"],"server":True},
 "mcp_connectors":{"available_on":["android","windows","macos","web"],"server":True},
 "telegram_gateway":{"available_on":["android","windows","macos","web"],"server":True},
}
def capability_manifest()->dict:
    return {
        "version": 1,
        "availability_semantics": "available_on indique les clients autorisés à consommer l'API ; cela ne certifie pas que leur interface native est déjà intégrée.",
        "client_ui_status": {
            "android": "partial",
            "windows": "not_verified",
            "macos": "not_verified",
            "web": "not_verified",
        },
        "capabilities": CAPABILITIES,
    }
