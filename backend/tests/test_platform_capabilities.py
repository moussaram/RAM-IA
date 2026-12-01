from ramia.platform_capabilities import capability_manifest

def test_platform_manifest_keeps_local_actions_client_side():
    manifest=capability_manifest()
    caps=manifest["capabilities"]
    assert "android" in caps["local_device_actions"]["available_on"]
    assert caps["local_device_actions"]["server"] is False
    assert caps["local_device_actions"]["confirmation_required"] is True
    assert set(caps["conversation"]["available_on"])=={"android","windows","macos","linux","web"}
    assert "linux" in caps["local_desktop_actions"]["available_on"]
    assert caps["local_desktop_actions"]["server"] is False
    assert caps["local_desktop_actions"]["confirmation_required"] is True
    assert manifest["client_ui_status"]["linux"] == "partial"
