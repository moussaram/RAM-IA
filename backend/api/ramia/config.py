"""Centralized runtime configuration for every RAM IA backend integration."""
import os
from dataclasses import dataclass
from urllib.parse import urlsplit


def _int_env(name: str, default: int) -> int:
    raw = os.getenv(name, str(default)).strip()
    try:
        value = int(raw)
    except ValueError as exc:
        raise RuntimeError(f"{name} must be an integer") from exc
    if value <= 0:
        raise RuntimeError(f"{name} must be greater than zero")
    return value


def _url_env(name: str, default: str) -> str:
    return os.getenv(name, default).strip().rstrip("/")


@dataclass(frozen=True)
class Settings:
    # Runtime and persistence
    environment: str = os.getenv("RAMIA_ENV", "development").strip().lower()
    log_level: str = os.getenv("RAMIA_LOG_LEVEL", "INFO").strip().upper()
    database_path: str = os.getenv("RAMIA_DATABASE_PATH", "./ramia.sqlite3").strip()
    jwt_secret: str = os.getenv("RAMIA_JWT_SECRET", "")
    access_minutes: int = _int_env("RAMIA_ACCESS_TOKEN_MINUTES", 30)
    refresh_days: int = _int_env("RAMIA_REFRESH_TOKEN_DAYS", 30)
    free_limit: int = _int_env("RAMIA_FREE_MESSAGES_LIMIT", 25)
    pro_limit: int = _int_env("RAMIA_PRO_MESSAGES_LIMIT", 1000)

    # Public URLs and browser access
    public_base_url: str = _url_env("RAMIA_PUBLIC_BASE_URL", "http://localhost:8000")
    oauth_api_public_url: str = _url_env("RAMIA_API_PUBLIC_URL", os.getenv("RAMIA_PUBLIC_BASE_URL", "http://localhost:8000"))
    oauth_web_base_url: str = _url_env("RAMIA_WEB_BASE_URL", os.getenv("RAMIA_PUBLIC_BASE_URL", "http://localhost:8000"))
    cors_origins: tuple[str, ...] = tuple(origin.strip().rstrip("/") for origin in os.getenv("RAMIA_CORS_ORIGINS", "").split(",") if origin.strip())

    # Email delivery
    smtp_host: str = os.getenv("RAMIA_SMTP_HOST", "").strip()
    smtp_port: int = _int_env("RAMIA_SMTP_PORT", 587)
    smtp_user: str = os.getenv("RAMIA_SMTP_USER", "").strip()
    smtp_password: str = os.getenv("RAMIA_SMTP_PASSWORD", "")
    smtp_from: str = os.getenv("RAMIA_SMTP_FROM", "").strip()

    # OAuth providers
    google_client_id: str = os.getenv("GOOGLE_CLIENT_ID", "").strip()
    google_client_secret: str = os.getenv("GOOGLE_CLIENT_SECRET", "")
    github_client_id: str = os.getenv("GITHUB_CLIENT_ID", "").strip()
    github_client_secret: str = os.getenv("GITHUB_CLIENT_SECRET", "")
    apple_client_id: str = os.getenv("APPLE_CLIENT_ID", "").strip()
    apple_team_id: str = os.getenv("APPLE_TEAM_ID", "").strip()
    apple_key_id: str = os.getenv("APPLE_KEY_ID", "").strip()
    apple_private_key: str = os.getenv("APPLE_PRIVATE_KEY", "")

    # AI APIs
    openai_base_url: str = _url_env("OPENAI_BASE_URL", "https://api.openai.com/v1")
    openai_api_key: str = os.getenv("OPENAI_API_KEY", "")
    openai_chat_model: str = os.getenv("RAMIA_OPENAI_CHAT_MODEL", "gpt-5-mini").strip()
    openai_browser_model: str = os.getenv("RAMIA_OPENAI_BROWSER_MODEL", "gpt-5.6-sol").strip()
    openai_stt_model: str = os.getenv("RAMIA_OPENAI_STT_MODEL", "gpt-4o-mini-transcribe").strip()
    openai_tts_model: str = os.getenv("RAMIA_OPENAI_TTS_MODEL", "gpt-4o-mini-tts").strip()
    openai_tts_voice: str = os.getenv("RAMIA_OPENAI_TTS_VOICE", "coral").strip()

    # Payment API
    saspay_api_base_url: str = _url_env("SASPAY_API_BASE_URL", "https://api.saspay.me/api/v1")
    saspay_api_key: str = os.getenv("SASPAY_API_KEY", "")
    saspay_webhook_secret: str = os.getenv("SASPAY_WEBHOOK_SIGNING_SECRET", "")


settings = Settings()


def _is_https_url(value: str) -> bool:
    parsed = urlsplit(value)
    return parsed.scheme == "https" and bool(parsed.netloc)


def validate_runtime_settings(config: Settings = settings) -> None:
    """Fail fast for mandatory production settings, never for optional providers."""
    if config.environment != "production":
        return
    if len(config.jwt_secret.encode("utf-8")) < 32:
        raise RuntimeError("RAMIA_JWT_SECRET must contain at least 32 characters in production")
    for name, value in (
        ("RAMIA_PUBLIC_BASE_URL", config.public_base_url),
        ("RAMIA_API_PUBLIC_URL", config.oauth_api_public_url),
        ("RAMIA_WEB_BASE_URL", config.oauth_web_base_url),
    ):
        if not _is_https_url(value):
            raise RuntimeError(f"{name} must be a valid public HTTPS URL in production")
    if not config.database_path:
        raise RuntimeError("RAMIA_DATABASE_PATH must be configured")


def integration_status(config: Settings = settings) -> dict:
    """Return safe configuration diagnostics; never expose credential values."""
    missing = []

    def require(names: tuple[str, ...], values: tuple[str, ...]) -> bool:
        absent = [name for name, value in zip(names, values) if not value or not value.strip()]
        missing.extend(absent)
        return not absent

    runtime = {
        "jwt_secret": len(config.jwt_secret.encode("utf-8")) >= 32,
        "database_path": bool(config.database_path),
        "public_https": all((
            _is_https_url(config.public_base_url),
            _is_https_url(config.oauth_api_public_url),
            _is_https_url(config.oauth_web_base_url),
        )),
    }
    if not runtime["jwt_secret"]:
        missing.append("RAMIA_JWT_SECRET (minimum 32 characters)")
    if not runtime["database_path"]:
        missing.append("RAMIA_DATABASE_PATH")
    if not runtime["public_https"]:
        missing.extend([
            name for name, value in (
                ("RAMIA_PUBLIC_BASE_URL", config.public_base_url),
                ("RAMIA_API_PUBLIC_URL", config.oauth_api_public_url),
                ("RAMIA_WEB_BASE_URL", config.oauth_web_base_url),
            ) if not _is_https_url(value)
        ])

    return {
        "runtime": runtime,
        "openai": require(("OPENAI_API_KEY",), (config.openai_api_key,)),
        "smtp": require(
            ("RAMIA_SMTP_HOST", "RAMIA_SMTP_USER", "RAMIA_SMTP_PASSWORD", "RAMIA_SMTP_FROM"),
            (config.smtp_host, config.smtp_user, config.smtp_password, config.smtp_from),
        ),
        "oauth": {
            "google": require(
                ("GOOGLE_CLIENT_ID", "GOOGLE_CLIENT_SECRET"),
                (config.google_client_id, config.google_client_secret),
            ),
            "github": require(
                ("GITHUB_CLIENT_ID", "GITHUB_CLIENT_SECRET"),
                (config.github_client_id, config.github_client_secret),
            ),
            "apple": require(
                ("APPLE_CLIENT_ID", "APPLE_TEAM_ID", "APPLE_KEY_ID", "APPLE_PRIVATE_KEY"),
                (config.apple_client_id, config.apple_team_id, config.apple_key_id, config.apple_private_key),
            ),
        },
        "saspay": require(
            ("SASPAY_API_KEY", "SASPAY_WEBHOOK_SIGNING_SECRET"),
            (config.saspay_api_key, config.saspay_webhook_secret),
        ),
        "missing_variables": sorted(set(missing)),
    }
