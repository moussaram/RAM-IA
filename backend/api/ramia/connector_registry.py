"""Explicitly configured connector registry; integrations are disabled by default."""
from __future__ import annotations
import os
from dataclasses import dataclass

@dataclass(frozen=True)
class Connector:
    name:str
    kind:str
    endpoint:str
    enabled:bool

def configured_connectors()->list[Connector]:
    """Expose only integrations explicitly configured by the server operator."""
    values=[
        Connector("mcp_primary","mcp",os.getenv("RAMIA_MCP_PRIMARY_URL",""),bool(os.getenv("RAMIA_MCP_PRIMARY_URL") and os.getenv("RAMIA_MCP_PRIMARY_TOKEN"))),
        Connector("telegram","messaging",os.getenv("RAMIA_TELEGRAM_WEBHOOK_URL",""),bool(os.getenv("RAMIA_TELEGRAM_BOT_TOKEN") and os.getenv("RAMIA_TELEGRAM_WEBHOOK_SECRET"))),
        Connector("discord","messaging",os.getenv("RAMIA_DISCORD_WEBHOOK_URL",""),bool(os.getenv("RAMIA_DISCORD_BOT_TOKEN") and os.getenv("RAMIA_DISCORD_WEBHOOK_SECRET"))),
    ]
    return values

def public_status()->list[dict]:
    return [{"name":item.name,"kind":item.kind,"enabled":item.enabled} for item in configured_connectors()]
