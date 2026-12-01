import pytest
from types import SimpleNamespace
from ramia import agent_runtime as runtime
from ramia.db import initialize

@pytest.fixture
def runtime_env(tmp_path, monkeypatch):
    monkeypatch.setattr(runtime, "WORKSPACE_ROOT", tmp_path / "workspaces")
    from ramia import db
    monkeypatch.setattr(db, "settings", SimpleNamespace(database_path=str(tmp_path / "ram.sqlite3")))
    initialize()
    return tmp_path

def test_skill_crud_is_user_scoped(runtime_env):
    a="11111111-1111-4111-8111-111111111111"
    b="22222222-2222-4222-8222-222222222222"
    runtime.save_skill(a,"python-helper","Aide Python","Toujours écrire des tests.")
    assert runtime.get_skill(a,"python-helper")["content"] == "Toujours écrire des tests."
    assert runtime.get_skill(b,"python-helper") is None
    assert runtime.delete_skill(a,"python-helper") is True
    assert runtime.get_skill(a,"python-helper") is None

def test_workspace_file_roundtrip_and_path_traversal(runtime_env):
    uid="11111111-1111-4111-8111-111111111111"
    runtime.write_workspace_file(uid,"notes/hello.txt","Bonjour RAM")
    assert runtime.read_workspace_file(uid,"notes/hello.txt") == "Bonjour RAM"
    with pytest.raises(ValueError):
        runtime.write_workspace_file(uid,"../../outside.txt","nope")

def test_terminal_is_read_only_and_confined(runtime_env):
    uid="11111111-1111-4111-8111-111111111111"
    result=runtime.run_readonly_command(uid,["pwd"])
    assert result["exit_code"] == 0
    with pytest.raises(ValueError):
        runtime.run_readonly_command(uid,["find",".","-exec","id"])
    with pytest.raises(ValueError):
        runtime.run_readonly_command(uid,["cat","/etc/passwd"])
    with pytest.raises(ValueError):
        runtime.run_readonly_command(uid,["git","push"])


def test_central_tool_registry_is_strict_and_account_scoped(runtime_env):
    from ramia import agent_tools
    a="11111111-1111-4111-8111-111111111111"
    b="22222222-2222-4222-8222-222222222222"
    runtime.save_skill(a,"python-helper","Aide Python","Écrire des tests avant les changements.")
    result=agent_tools.execute("skills_search",{"query":"python tests"},a)
    assert result["ok"] is True
    assert "python-helper" in result["result"]["skills"]
    other=agent_tools.execute("skills_search",{"query":"python tests"},b)
    assert other["ok"] is True
    assert other["result"]["skills"] == ""
    rejected=agent_tools.execute("workspace_read",{"path":"../../etc/passwd"},a)
    assert rejected["ok"] is False
    unknown=agent_tools.execute("run_shell",{"command":"id"},a)
    assert unknown["ok"] is False
    assert all(tool["strict"] is True for tool in agent_tools.definitions())
