import base64, hashlib, hmac, json, secrets, time
from .config import settings

def hash_password(password: str) -> str:
    salt=secrets.token_bytes(16); digest=hashlib.scrypt(password.encode(), salt=salt, n=2**14, r=8, p=1)
    return base64.urlsafe_b64encode(salt).decode()+"."+base64.urlsafe_b64encode(digest).decode()

def verify_password(password: str, stored: str) -> bool:
    try:
        salt_s, digest_s=stored.split("."); salt=base64.urlsafe_b64decode(salt_s); expected=base64.urlsafe_b64decode(digest_s)
        actual=hashlib.scrypt(password.encode(), salt=salt, n=2**14, r=8, p=1)
        return hmac.compare_digest(actual, expected)
    except (ValueError, TypeError): return False

def _b64(data: bytes) -> str: return base64.urlsafe_b64encode(data).rstrip(b"=").decode()
def _sign(payload: dict) -> str:
    if len(settings.jwt_secret.encode()) < 32:
        raise RuntimeError("RAMIA_JWT_SECRET doit contenir au moins 32 caractères.")
    header=_b64(b'{"alg":"HS256","typ":"JWT"}')
    body=_b64(json.dumps(payload,separators=(",",":" )).encode())
    signing_input=header+"."+body
    signature=_b64(hmac.new(settings.jwt_secret.encode(),signing_input.encode(),hashlib.sha256).digest())
    return signing_input+"."+signature

def issue_access(user_id: str, session_id: str) -> str:
    return _sign({"sub":user_id,"sid":session_id,"exp":int(time.time())+settings.access_minutes*60,"typ":"access"})
def decode_access(token: str) -> dict:
    header,body,signature=token.split(".")
    header_json=json.loads(base64.urlsafe_b64decode(header+"="*((4-len(header)%4)%4)))
    if header_json!={"alg":"HS256","typ":"JWT"}: raise ValueError("algorithm")
    signing_input=header+"."+body
    expected=_b64(hmac.new(settings.jwt_secret.encode(),signing_input.encode(),hashlib.sha256).digest())
    if not hmac.compare_digest(signature,expected): raise ValueError("signature")
    payload=json.loads(base64.urlsafe_b64decode(body+"="*((4-len(body)%4)%4)))
    if payload.get("typ")!="access" or payload.get("exp",0)<int(time.time()): raise ValueError("expired")
    return payload

def new_refresh() -> str: return secrets.token_urlsafe(48)
def token_hash(token: str) -> str: return hashlib.sha256(token.encode()).hexdigest()
def new_code() -> str: return f"{secrets.randbelow(1_000_000):06d}"
def hash_code(code: str) -> str:
    if len(settings.jwt_secret.encode()) < 32: raise RuntimeError("RAMIA_JWT_SECRET doit contenir au moins 32 caractères.")
    return hmac.new(settings.jwt_secret.encode(),code.encode(),hashlib.sha256).hexdigest()
def hash_subject(subject: str) -> str:
    if len(settings.jwt_secret.encode()) < 32: raise RuntimeError("RAMIA_JWT_SECRET doit contenir au moins 32 caractères.")
    return hmac.new(settings.jwt_secret.encode(),subject.strip().lower().encode(),hashlib.sha256).hexdigest()
