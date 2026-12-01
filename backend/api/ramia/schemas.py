from typing import Literal
from pydantic import BaseModel, ConfigDict, EmailStr, Field, model_validator

class RegisterIn(BaseModel):
    name: str = Field(min_length=1,max_length=100)
    username: str = Field(min_length=3,max_length=32,pattern=r"^[A-Za-z0-9_.-]+$")
    email: EmailStr
    password: str = Field(min_length=12,max_length=128)
    device_id: str | None = Field(default=None,max_length=128)
class VerifyIn(BaseModel): email: EmailStr; code: str = Field(pattern=r"^\d{6}$")
class ResendVerifyIn(BaseModel): email: EmailStr
class PasswordResetRequestIn(BaseModel): email: EmailStr
class PasswordResetIn(BaseModel):
    email: EmailStr
    code: str = Field(pattern=r"^\d{6}$")
    new_password: str = Field(min_length=12,max_length=128)
class LoginIn(BaseModel):
    email: EmailStr
    password: str
    device_id: str | None = Field(default=None, max_length=128)
class RefreshIn(BaseModel): refresh_token: str\nclass OAuthExchangeIn(BaseModel):\n    code: str = Field(min_length=20, max_length=200)\n    device_id: str | None = Field(default=None, max_length=128)
class ConversationIn(BaseModel): title: str = Field(default="Nouvelle conversation",max_length=160)
class MessageIn(BaseModel): content: str = Field(min_length=1,max_length=12000)
class AgentTurnIn(MessageIn): conversation_id: str | None = Field(default=None,max_length=64)
class MemoryIn(BaseModel): content: str = Field(min_length=1,max_length=2000); category: str = Field(default="note",max_length=64)
class MemoryUpdateIn(MemoryIn): pass
class TaskIn(BaseModel): intent: str = Field(min_length=1,max_length=500); plan: dict; risk_level: str = Field(pattern="^(LOW|MEDIUM|HIGH)$")
class ConfirmIn(BaseModel): confirmed: bool
class URLCheckIn(BaseModel): url: str = Field(min_length=1, max_length=2048)
class BrowserMissionIn(BaseModel): mission: str = Field(min_length=1, max_length=6000)
class BrowserConfirmIn(BaseModel): approved: bool
class ActionLogIn(BaseModel):
    action_type: str = Field(min_length=1, max_length=120)
    mechanism: str = Field(min_length=1, max_length=80)
    status: str = Field(pattern="^(SUCCEEDED|FAILED|REDIRECTED)$")
    detail: str | None = Field(default=None, max_length=2000)
class VisionIn(BaseModel):
    consent: bool
    question: str = Field(default="Analyse cette capture d’écran", max_length=1000)
    mime_type: str = Field(pattern="^image/(jpeg|png|webp)$")
    image_base64: str = Field(min_length=1, max_length=12_000_000)
class CheckoutIn(BaseModel):
    method: str = Field(pattern="^(momo|card)$")
    network: str | None = Field(default=None, max_length=32)
    country_code: str | None = Field(default=None, min_length=2, max_length=2)
    phone: str = Field(min_length=8, max_length=20)

class NewsletterSubscribeIn(BaseModel):
    email: EmailStr
    consent: Literal[True]
    website: str = Field(default="", max_length=200)

class AutomationTriggerIn(BaseModel):
    model_config = ConfigDict(extra="forbid")
    type: Literal["SCHEDULE", "EVENT"]
    event: str | None = Field(default=None, max_length=120)
    frequency: Literal["ONCE", "DAILY", "WEEKLY", "MONTHLY", "DELAY"] | None = None
    at_epoch_millis: int | None = Field(default=None, gt=0)
    hour: int | None = Field(default=None, ge=0, le=23)
    minute: int | None = Field(default=None, ge=0, le=59)
    day_of_week: int | None = Field(default=None, ge=1, le=7)
    day_of_month: int | None = Field(default=None, ge=1, le=31)
    delay_minutes: int | None = Field(default=None, ge=1, le=525600)
    time_zone: str | None = Field(default=None, max_length=80)

    @model_validator(mode="after")
    def validate_shape(self):
        if self.type == "EVENT":
            if not self.event or not self.event.strip(): raise ValueError("Un déclencheur événementiel doit nommer un événement")
        elif self.frequency is None:
            raise ValueError("Une fréquence est requise pour un déclencheur planifié")
        elif self.frequency == "ONCE" and self.at_epoch_millis is None:
            raise ValueError("Une date est requise pour un déclenchement ponctuel")
        elif self.frequency == "DAILY" and (self.hour is None or self.minute is None):
            raise ValueError("Une heure est requise pour un déclenchement quotidien")
        elif self.frequency == "WEEKLY" and (self.day_of_week is None or self.hour is None or self.minute is None):
            raise ValueError("Un jour et une heure sont requis pour un déclenchement hebdomadaire")
        elif self.frequency == "MONTHLY" and (self.day_of_month is None or self.hour is None or self.minute is None):
            raise ValueError("Un jour et une heure sont requis pour un déclenchement mensuel")
        elif self.frequency == "DELAY" and self.delay_minutes is None:
            raise ValueError("Un délai est requis")
        return self

class AutomationConditionIn(BaseModel):
    model_config = ConfigDict(extra="forbid")
    type: str = Field(min_length=1, max_length=80)
    arguments: dict[str, str] = Field(default_factory=dict)

class AutomationActionIn(BaseModel):
    model_config = ConfigDict(extra="forbid")
    tool: str = Field(min_length=1, max_length=120)
    arguments: dict[str, str] = Field(default_factory=dict)
    requires_confirmation: bool = False

class AutomationCreateIn(BaseModel):
    model_config = ConfigDict(extra="forbid")
    name: str = Field(min_length=1, max_length=120)
    trigger: AutomationTriggerIn
    conditions: list[AutomationConditionIn] = Field(default_factory=list, max_length=20)
    actions: list[AutomationActionIn] = Field(min_length=1, max_length=20)
    requires_confirmation: bool = False
    failure_policy: Literal["STOP", "CONTINUE"] = "STOP"

class AutomationStatusIn(BaseModel):
    model_config = ConfigDict(extra="forbid")
    status: Literal["ACTIVE", "PAUSED", "DISABLED"]

class AutomationRunFinishIn(BaseModel):
    model_config = ConfigDict(extra="forbid")
    status: Literal["SUCCEEDED", "FAILED", "AWAITING_CONFIRMATION", "CANCELLED"]
    steps: list[dict] = Field(default_factory=list, max_length=20)
    error: str | None = Field(default=None, max_length=2000)
    result_summary: str | None = Field(default=None, max_length=2000)


class SkillUpsertIn(BaseModel):
    model_config = ConfigDict(extra="forbid")
    description: str = Field(min_length=1, max_length=300)
    content: str = Field(min_length=1, max_length=48000)

class WorkspaceFileIn(BaseModel):
    model_config = ConfigDict(extra="forbid")
    path: str = Field(min_length=1, max_length=500)
    content: str = Field(max_length=256000)

class TerminalCommandIn(BaseModel):
    model_config = ConfigDict(extra="forbid")
    argv: list[str] = Field(min_length=1, max_length=12)


class SandboxExecuteIn(BaseModel):
    model_config = ConfigDict(extra="forbid")
    confirmed: bool
    argv: list[str] = Field(min_length=1, max_length=8)
    files: list[WorkspaceFileIn] = Field(default_factory=list, max_length=8)
    timeout_seconds: int = Field(default=30, ge=1, le=45)



class McpCallIn(BaseModel):
    model_config = ConfigDict(extra="forbid")
    name: str = Field(min_length=1, max_length=120)
    arguments: dict = Field(default_factory=dict)
    confirmed: bool


class McpEnableIn(BaseModel):
    model_config = ConfigDict(extra="forbid")
    tools: list[str] = Field(max_length=50)
