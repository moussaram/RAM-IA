import asyncio
import pytest
from fastapi import HTTPException
import ramia.main as main


def test_public_url_validation_uses_browser_agent_guard(monkeypatch):
    monkeypatch.setattr(main,"check_request_limit",lambda *args,**kwargs:None)
    monkeypatch.setattr(main,"record_auth_attempt",lambda *args,**kwargs:None)
    async def allowed(url): return url=="https://example.com/path"
    monkeypatch.setattr(main.browser_agent,"_public_https",allowed)
    result=asyncio.run(main.validate_agent_url(main.URLCheckIn(url="https://example.com/path"),{"id":"user-1"}))
    assert result=={"valid":True}


def test_public_url_validation_rejects_private_or_non_https_targets(monkeypatch):
    monkeypatch.setattr(main,"check_request_limit",lambda *args,**kwargs:None)
    monkeypatch.setattr(main,"record_auth_attempt",lambda *args,**kwargs:None)
    async def denied(url): return False
    monkeypatch.setattr(main.browser_agent,"_public_https",denied)
    with pytest.raises(HTTPException) as error:
        asyncio.run(main.validate_agent_url(main.URLCheckIn(url="https://127.0.0.1/admin"),{"id":"user-1"}))
    assert error.value.status_code==422
