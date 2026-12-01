"""Authenticated client for RAM IA's separately deployed sandbox runner.

The API process never launches user code. The runner must live on an isolated
host and enforce container-level CPU, memory, PID, filesystem and network limits.
"""
from __future__ import annotations
import hashlib, hmac, json, time, urllib.error, urllib.request
from .config import settings

class SandboxUnavailable(RuntimeError): pass

def execute(user_id: str, argv: list[str], files: list[dict] | None = None, timeout_seconds: int = 30) -> dict:
    if not settings.sandbox_url or not settings.sandbox_secret:
        raise SandboxUnavailable("Le sandbox isolé n'est pas configuré.")
    if not settings.sandbox_url.startswith("https://"):
        raise SandboxUnavailable("Le sandbox doit être exposé en HTTPS.")
    body=json.dumps({"user_id":user_id,"argv":argv,"files":files or [],"timeout_seconds":timeout_seconds},separators=(",",":"),ensure_ascii=False).encode()
    timestamp=str(int(time.time()))
    signature=hmac.new(settings.sandbox_secret.encode(),timestamp.encode()+b"." + body,hashlib.sha256).hexdigest()
    request=urllib.request.Request(settings.sandbox_url.rstrip("/")+"/v1/execute",data=body,headers={
        "Content-Type":"application/json","X-RAMIA-Timestamp":timestamp,"X-RAMIA-Signature":signature
    },method="POST")
    try:
        with urllib.request.urlopen(request,timeout=min(timeout_seconds+10,60)) as response:
            result=json.loads(response.read(256_000))
    except (urllib.error.URLError,TimeoutError,ValueError) as exc:
        raise SandboxUnavailable("Le service sandbox est indisponible ou a dépassé son délai.") from exc
    if not isinstance(result,dict) or not isinstance(result.get("exit_code"),int):
        raise SandboxUnavailable("Réponse sandbox invalide.")
    return result
