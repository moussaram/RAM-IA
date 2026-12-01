from dataclasses import replace
from pathlib import Path
import re

import pytest

from ramia.config import Settings, integration_status, validate_runtime_settings


def test_integration_status_only_reports_provider_configuration():
    config = Settings(
        openai_api_key="openai-secret",
        google_client_id="google-id",
        google_client_secret="google-secret",
        github_client_id="",
        github_client_secret="",
        apple_client_id="apple-id",
        apple_team_id="team",
        apple_key_id="key",
        apple_private_key="private-key",
        smtp_host="smtp.example.test",
        smtp_user="user",
        smtp_password="password",
        smtp_from="ram@example.test",
        saspay_api_key="saspay-key",
        saspay_webhook_secret="saspay-hook",
    )
    status = integration_status(config)

    assert status["openai"] is True
    assert status["smtp"] is True
    assert status["oauth"] == {"google": True, "github": False, "apple": True}
    assert status["saspay"] is True
    assert "openai-secret" not in repr(status)
    assert "private-key" not in repr(status)


def test_production_requires_strong_jwt_secret():
    config = replace(Settings(), environment="production", jwt_secret="too-short")
    with pytest.raises(RuntimeError, match="RAMIA_JWT_SECRET"):
        validate_runtime_settings(config)


def test_production_requires_public_https_urls():
    config = replace(
        Settings(),
        environment="production",
        jwt_secret="x" * 48,
        public_base_url="http://ram-ia.onrender.com",
    )
    with pytest.raises(RuntimeError, match="RAMIA_PUBLIC_BASE_URL"):
        validate_runtime_settings(config)


def test_production_accepts_secure_urls_and_strong_secret():
    config = replace(
        Settings(),
        environment="production",
        jwt_secret="x" * 48,
        public_base_url="https://ram-ia.onrender.com",
        oauth_api_public_url="https://ram-ia.onrender.com",
        oauth_web_base_url="https://ram-ia.onrender.com",
        database_path="/data/ramia.sqlite3",
    )
    validate_runtime_settings(config)


def test_development_does_not_require_production_secrets():
    config = replace(Settings(), environment="development", jwt_secret="")
    validate_runtime_settings(config)


def test_render_blueprint_declares_every_environment_template_variable():
    repository_root = Path(__file__).resolve().parents[2]
    env_template = (repository_root / "backend" / ".env.example").read_text()
    blueprint = (repository_root / "render.yaml").read_text()
    env_keys = set(re.findall(r"^([A-Z][A-Z0-9_]*)=", env_template, re.MULTILINE))
    render_keys = set(re.findall(r"^\s+- key: ([A-Z][A-Z0-9_]*)", blueprint, re.MULTILINE))
    assert env_keys == render_keys
