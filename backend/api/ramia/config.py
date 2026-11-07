import os
from dataclasses import dataclass

@dataclass(frozen=True)
class Settings:
    database_path: str = os.getenv("RAMIA_DATABASE_PATH", "./ramia.sqlite3")
    jwt_secret: str = os.getenv("RAMIA_JWT_SECRET", "")
    access_minutes: int = int(os.getenv("RAMIA_ACCESS_TOKEN_MINUTES", "30"))
    refresh_days: int = int(os.getenv("RAMIA_REFRESH_TOKEN_DAYS", "30"))
    free_limit: int = int(os.getenv("RAMIA_FREE_MESSAGES_LIMIT", "25"))
    pro_limit: int = int(os.getenv("RAMIA_PRO_MESSAGES_LIMIT", "1000"))
    smtp_host: str = os.getenv("RAMIA_SMTP_HOST", "")
    smtp_port: int = int(os.getenv("RAMIA_SMTP_PORT", "587"))
    smtp_user: str = os.getenv("RAMIA_SMTP_USER", "")
    smtp_password: str = os.getenv("RAMIA_SMTP_PASSWORD", "")
    smtp_from: str = os.getenv("RAMIA_SMTP_FROM", "")
    public_base_url: str = os.getenv("RAMIA_PUBLIC_BASE_URL", "http://localhost:8000")
    cors_origins: tuple[str, ...] = tuple(origin.strip().rstrip("/") for origin in os.getenv("RAMIA_CORS_ORIGINS", "").split(",") if origin.strip())
    saspay_api_base_url: str = os.getenv("SASPAY_API_BASE_URL", "https://api.saspay.me/api/v1").rstrip("/")
    saspay_api_key: str = os.getenv("SASPAY_API_KEY", "")
    saspay_webhook_secret: str = os.getenv("SASPAY_WEBHOOK_SIGNING_SECRET", "")
    openai_api_key: str = os.getenv("OPENAI_API_KEY", "")
    openai_chat_model: str = os.getenv("RAMIA_OPENAI_CHAT_MODEL", "gpt-5-mini")
    openai_browser_model: str = os.getenv("RAMIA_OPENAI_BROWSER_MODEL", "gpt-5.6-sol")
    openai_stt_model: str = os.getenv("RAMIA_OPENAI_STT_MODEL", "gpt-4o-mini-transcribe")
    openai_tts_model: str = os.getenv("RAMIA_OPENAI_TTS_MODEL", "gpt-4o-mini-tts")
    openai_tts_voice: str = os.getenv("RAMIA_OPENAI_TTS_VOICE", "coral")

settings = Settings()
