from ramia.platform_capabilities import capability_manifest

def test_platform_manifest_includes_linux_desktop_without_server_side_local_actions():
    manifest=capability_manifest()
    caps=manifest["capabilities"]
    assert "linux" in caps["conversation"]["available_on"]
    assert "linux" in caps["local_desktop_actions"]["available_on"]
    assert caps["local_desktop_actions"]["server"] is False
    assert caps["local_desktop_actions"]["confirmation_required"] is True
    assert manifest["client_ui_status"]["linux"] == "partial"
