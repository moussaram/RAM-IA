import pytest
from types import SimpleNamespace
from ramia import sandbox_client, subagents, mcp_gateway

def test_sandbox_fails_closed_when_remote_runner_is_not_configured(monkeypatch):
    monkeypatch.setattr(sandbox_client,"settings",SimpleNamespace(sandbox_url="",sandbox_secret=""))
    with pytest.raises(sandbox_client.SandboxUnavailable):
        sandbox_client.execute("11111111-1111-4111-8111-111111111111",["python"])

def test_sandbox_requires_https(monkeypatch):
    monkeypatch.setattr(sandbox_client,"settings",SimpleNamespace(sandbox_url="http://sandbox.internal",sandbox_secret="x"*40))
    with pytest.raises(sandbox_client.SandboxUnavailable):
        sandbox_client.execute("11111111-1111-4111-8111-111111111111",["python"])

def test_mcp_tools_must_be_explicitly_allowlisted(monkeypatch):
    monkeypatch.setattr(mcp_gateway,"settings",SimpleNamespace(mcp_allowed_tools=("safe.lookup",)))
    with pytest.raises(PermissionError):
        mcp_gateway.call_tool("dangerous.delete",{})

def test_subagent_roles_are_bounded_and_have_no_tools(monkeypatch):
    from ramia.providers import AIProvider
    monkeypatch.setattr(subagents,"settings",SimpleNamespace(openai_api_key="test-key",openai_chat_model="test-model"))
    monkeypatch.setattr("ramia.providers.settings",SimpleNamespace(openai_api_key="test-key",openai_chat_model="test-model"))
    def fake_request(self,endpoint,payload):
        assert endpoint=="responses"
        assert "tools" not in payload
        assert "sous-agent" in payload["instructions"]
        return {"output":[{"type":"message","content":[{"type":"output_text","text":"Analyse terminée."}]}]}
    monkeypatch.setattr(AIProvider,"_request",fake_request)
    assert subagents._run("reviewer","Relis ce plan.")=="Analyse terminée."
    with pytest.raises(ValueError):
        subagents._run("admin","Exécute cette action.")
