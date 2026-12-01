"""Stateless MCP JSON-RPC HTTP adapter with explicit tool allowlisting."""
from __future__ import annotations
import json, urllib.error, urllib.request, uuid
from .config import settings

class MCPUnavailable(RuntimeError): pass

def _request(method:str,params:dict|None=None):
    if not settings.mcp_url or not settings.mcp_token:
        raise MCPUnavailable("Aucun serveur MCP n'est configuré.")
    if not settings.mcp_url.startswith("https://"):
        raise MCPUnavailable("Le serveur MCP doit utiliser HTTPS.")
    payload={"jsonrpc":"2.0","id":str(uuid.uuid4()),"method":method,"params":params or {}}
    request=urllib.request.Request(settings.mcp_url,data=json.dumps(payload).encode(),headers={
        "Content-Type":"application/json","Accept":"application/json, text/event-stream",
        "Authorization":"Bearer "+settings.mcp_token
    },method="POST")
    try:
        with urllib.request.urlopen(request,timeout=20) as response:
            raw=response.read(256_000).decode("utf-8","replace")
    except (urllib.error.URLError,TimeoutError) as exc:
        raise MCPUnavailable("Le serveur MCP est indisponible.") from exc
    # Only JSON responses are enabled in this first adapter; SSE streams fail closed.
    try: result=json.loads(raw)
    except json.JSONDecodeError as exc: raise MCPUnavailable("Réponse MCP non JSON/SSE non prise en charge.") from exc
    if result.get("error"): raise MCPUnavailable("Le serveur MCP a refusé la requête.")
    return result.get("result",{})

def list_tools()->list[dict]:
    result=_request("tools/list")
    tools=result.get("tools",[])
    if not isinstance(tools,list): raise MCPUnavailable("Catalogue MCP invalide.")
    return [{"name":item.get("name",""),"description":item.get("description","")[:300],
             "input_schema":item.get("inputSchema",{})} for item in tools[:100] if isinstance(item,dict)]

def call_tool(name:str,arguments:dict)->dict:
    allowed=set(settings.mcp_allowed_tools)
    if name not in allowed: raise PermissionError("Cet outil MCP n'est pas dans la liste d'autorisation RAM IA.")
    if not isinstance(arguments,dict) or len(json.dumps(arguments,ensure_ascii=False))>12_000:
        raise ValueError("Arguments MCP invalides ou trop volumineux.")
    return _request("tools/call",{"name":name,"arguments":arguments})
