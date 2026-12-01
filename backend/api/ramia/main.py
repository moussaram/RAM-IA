"""RAM IA REST API, including server-verified SasPay subscriptions."""
import asyncio, base64, binascii, hashlib, hmac, json, logging, re, secrets, time, uuid
from pathlib import Path
from datetime import datetime, timedelta, timezone
from urllib.parse import urlencode
from zoneinfo import ZoneInfo, ZoneInfoNotFoundError
from fastapi import FastAPI, Depends, HTTPException, UploadFile, File, Request, Form
from fastapi.staticfiles import StaticFiles
from fastapi.middleware.cors import CORSMiddleware
from fastapi.security import HTTPBearer, HTTPAuthorizationCredentials
from starlette.middleware.sessions import SessionMiddleware
from fastapi.responses import RedirectResponse
from .config import settings, validate_runtime_settings, integration_status
from .db import connect, initialize
from .mail import send_verification, send_newsletter_confirmation
from .schemas import *
from .security import *
from .providers import AIProvider, VisionProvider
from .browser_agent import BrowserAgent
from .memory import retrieve_context
from .saspay import SasPayClient, SasPayError
from .oauth import get_oauth_client, authorize_redirect, verified_identity

logger=logging.getLogger("ramia.api")
app=FastAPI(title="RAM IA API",version="0.1.0")
app.add_middleware(SessionMiddleware, secret_key=settings.jwt_secret or secrets.token_urlsafe(32), same_site="none", https_only=settings.environment == "production")
# Always install CORS middleware; an empty allow-list denies cross-origin browser calls.
# Add exact HTTPS origins in RAMIA_CORS_ORIGINS only when the frontend is hosted separately.
app.add_middleware(CORSMiddleware, allow_origins=list(settings.cors_origins), allow_credentials=False, allow_methods=["GET","POST","PUT","PATCH","DELETE","OPTIONS"], allow_headers=["Authorization","Content-Type"])
auth=HTTPBearer(auto_error=False); ai=AIProvider(); vision_provider=VisionProvider(); browser_agent=BrowserAgent(ai); saspay=SasPayClient()
def uid(): return str(uuid.uuid4())
def now(): return datetime.now(timezone.utc).isoformat()
@app.on_event("startup")
def startup():
    validate_runtime_settings()
    initialize()
@app.on_event("shutdown")
async def shutdown(): await browser_agent.close()
@app.get('/health')
def health():
    return {"status":"ok", "environment":settings.environment, "integrations":integration_status()}

@app.get('/health/integrations')
def health_integrations():
    return {"integrations":integration_status()}

def user(c:HTTPAuthorizationCredentials|None=Depends(auth)):
    if not c: raise HTTPException(401,"Authentification requise")
    try: claims=decode_access(c.credentials)
    except Exception: raise HTTPException(401,"Session invalide ou expirée")
    with connect() as db: row=db.execute("SELECT s.*,u.account_status FROM sessions s JOIN users u ON u.id=s.user_id WHERE s.id=? AND s.user_id=?",(claims.get('sid'),claims.get('sub'))).fetchone()
    if not row or row['revoked_at'] or row['expires_at']<int(time.time()) or row['account_status']!='account_active': raise HTTPException(401,"Session inactive")
    return {"id":claims['sub'],"sid":claims['sid']}
def pro(u=Depends(user)):
    with connect() as db: r=db.execute("SELECT status,current_period_end FROM subscriptions WHERE user_id=? AND plan='PRO' ORDER BY rowid DESC LIMIT 1",(u['id'],)).fetchone()
    if not has_active_pro(r): raise HTTPException(403,"Fonction Pro requise")
    return u

def automation_plan(u=Depends(user)):
    """Automation entitlement is server-verified and deliberately stricter than PRO."""
    require_automation_entitlement(u['id'])
    return u

def require_automation_entitlement(user_id):
    allowed=False
    with connect() as db:
        row=db.execute("SELECT status,current_period_end FROM subscriptions WHERE user_id=? AND plan IN ('ULTRA','AGENT') ORDER BY rowid DESC LIMIT 1",(user_id,)).fetchone()
        allowed=has_active_pro(row)
        if not allowed:
            db.execute("UPDATE automations SET status='PAUSED',is_running=0 WHERE user_id=? AND status='ACTIVE'",(user_id,))
    if not allowed: raise HTTPException(403,"Les automatisations nécessitent un abonnement ULTRA ou AGENT actif")
def has_active_pro(row):
    if not row or row['status']!='ACTIVE': return False
    end=row['current_period_end']
    if not end: return True
    try: return datetime.fromisoformat(end.replace('Z','+00:00')) > datetime.now(timezone.utc)
    except ValueError: return False
def subscription_for(user_id):
    with connect() as db:
        row=db.execute("SELECT id,plan,status,started_at,current_period_end FROM subscriptions WHERE user_id=? ORDER BY rowid DESC LIMIT 1",(user_id,)).fetchone()
        if row and row['plan'] in ('PRO','ULTRA','AGENT') and row['status']=='ACTIVE' and not has_active_pro(row):
            db.execute("UPDATE subscriptions SET status='EXPIRED' WHERE id=?",(row['id'],))
            return {**dict(row),'status':'EXPIRED'}
        return dict(row) if row else {"plan":"FREE","status":"FREE"}
def session(db,uid,device_id=None):
    sid=globals()['uid'](); token=new_refresh(); exp=int(time.time())+settings.refresh_days*86400
    db.execute("INSERT INTO sessions VALUES(?,?,?,?,?,?,NULL)",(sid,uid,token_hash(token),device_id,now(),exp))
    return {"access_token":issue_access(uid,sid),"refresh_token":token,"token_type":"bearer","expires_in":settings.access_minutes*60}
def check_auth_limit(action,subject,limit,window_seconds):
    hashed=hash_subject(subject); cutoff=int(time.time())-window_seconds
    with connect() as db:
        count=db.execute("SELECT COUNT(*) AS n FROM auth_attempts WHERE subject_hash=? AND action=? AND succeeded=0 AND attempted_at>=?",(hashed,action,cutoff)).fetchone()['n']
    if count>=limit: raise HTTPException(429,"Trop de tentatives. Réessayez plus tard.")
def record_auth_attempt(action,subject,succeeded):
    hashed=hash_subject(subject); stamp=int(time.time())
    with connect() as db:
        db.execute("INSERT INTO auth_attempts VALUES(?,?,?,?,?)",(uid(),hashed,action,int(succeeded),stamp))
        db.execute("DELETE FROM auth_attempts WHERE attempted_at<?",(stamp-30*86400,))
def check_request_limit(action,subject,limit,window_seconds):
    """Rate-limit all requests for an action, independently of success or failure."""
    hashed=hash_subject(subject); cutoff=int(time.time())-window_seconds
    with connect() as db:
        count=db.execute("SELECT COUNT(*) AS n FROM auth_attempts WHERE subject_hash=? AND action=? AND attempted_at>=?",(hashed,action,cutoff)).fetchone()['n']
    if count>=limit: raise HTTPException(429,"Trop de demandes. Réessayez plus tard.")
    record_auth_attempt(action,subject,True)
def get_or_create_oauth_user(identity):
    provider=identity["provider"]
    subject=identity["subject"]
    email=identity["email"].strip().lower()
    if provider not in {"google", "github", "apple"}:
        raise HTTPException(400, "Fournisseur de connexion non pris en charge.")
    if not subject or len(subject) > 255:
        raise HTTPException(403, "Identifiant du fournisseur invalide.")
    if not identity.get("email_verified") or not email or len(email)>320:
        raise HTTPException(403,"Une adresse e-mail vérifiée est nécessaire.")

    # A verified provider email may complete an unverified email registration,
    # but it must never revive a suspended, blocked, or deleted RAM IA account.
    linkable_statuses = {"email_pending_verification", "email_verified", "account_active"}
    stamp=now()
    with connect() as db:
        db.execute("BEGIN IMMEDIATE")
        linked=db.execute(
            "SELECT u.id, u.account_status FROM oauth_accounts a "
            "JOIN users u ON u.id=a.user_id "
            "WHERE a.provider=? AND a.provider_subject=?",
            (provider,subject),
        ).fetchone()

        if linked:
            if linked["account_status"] not in linkable_statuses:
                raise HTTPException(403, "Ce compte RAM IA est suspendu ou désactivé. Contactez l’assistance.")
            user_id=linked["id"]
        else:
            existing=db.execute(
                "SELECT id,account_status FROM users WHERE email=? COLLATE NOCASE",
                (email,),
            ).fetchone()
            if existing:
                if existing["account_status"] not in linkable_statuses:
                    raise HTTPException(403, "Cette adresse est associée à un compte RAM IA suspendu ou désactivé.")
                user_id=existing["id"]
            else:
                display_name=(identity.get("name") or email.split("@",1)[0]).strip()[:100] or "Utilisateur RAM IA"
                base=re.sub(r"[^a-zA-Z0-9_.-]+","-",email.split("@",1)[0]).strip("._-").lower() or "ramia-user"
                username=(base[:22]+"-"+secrets.token_hex(4))[:32]
                user_id=uid()
                db.execute(
                    "INSERT INTO users VALUES(?,?,?,?,?,?,?)",
                    (user_id,display_name,username,email,hash_password(secrets.token_urlsafe(48)),"account_active",stamp),
                )
                db.execute(
                    "INSERT INTO subscriptions(id,user_id,plan,status) VALUES(?,?,?,?)",
                    (uid(),user_id,"FREE","FREE"),
                )

            db.execute(
                "INSERT INTO oauth_accounts(provider,provider_subject,user_id,created_at) VALUES(?,?,?,?)",
                (provider,subject,user_id,stamp),
            )

        # Verified OAuth identity may complete a pending email registration.
        # Only the three explicitly linkable states can reach this update.
        if linked and linked["account_status"] != "account_active":
            db.execute("UPDATE users SET account_status='account_active' WHERE id=?", (user_id,))
        elif not linked and existing and existing["account_status"] != "account_active":
            db.execute("UPDATE users SET account_status='account_active' WHERE id=?", (user_id,))
    return user_id

@app.get('/auth/oauth/{provider}')
async def oauth_start(provider:str, request:Request):
    if len(settings.jwt_secret.encode())<32:
        raise HTTPException(503,"RAMIA_JWT_SECRET (32 caractères minimum) doit être configuré.")
    if not settings.oauth_api_public_url.startswith("https://") or not settings.oauth_web_base_url.startswith("https://"):
        raise HTTPException(503,"Les URL publiques OAuth de l’API et du site doivent utiliser HTTPS.")
    host=request.client.host if request.client else "unknown"
    check_request_limit("oauth_start",f"{provider}:{host}",15,900)
    client=get_oauth_client(provider)
    callback=f"{settings.oauth_api_public_url}/auth/oauth/{provider}/callback"
    return await authorize_redirect(client,request,callback,provider)

@app.get('/auth/oauth/{provider}/callback')
@app.post('/auth/oauth/{provider}/callback')
async def oauth_callback(provider:str, request:Request):
    client=get_oauth_client(provider)
    try:
        oauth_request=request
        apple_user=None
        if provider=="apple" and request.method=="POST":
            form=await request.form()
            if form.get("error"):
                raise HTTPException(400,"La connexion Apple a été annulée ou refusée.")
            params={key:form.get(key) for key in ("code","state") if form.get(key)}
            if not params.get("code") or not params.get("state"):
                raise HTTPException(400,"Réponse Apple incomplète.")
            if form.get("user"):
                try:
                    apple_user=json.loads(form.get("user"))
                except (TypeError, ValueError):
                    apple_user=None
            # Authlib's Starlette callback reads code/state from query_params;
            # Apple sends them as application/x-www-form-urlencoded in form_post.
            scope=dict(request.scope)
            scope["method"]="GET"
            scope["query_string"]=urlencode(params).encode()
            oauth_request=Request(scope,receive=request.receive)
        token=await client.authorize_access_token(oauth_request)
        if apple_user:
            token["apple_user"]=apple_user
        identity=await verified_identity(client,oauth_request,provider,token)
        user_id=get_or_create_oauth_user(identity)
    except HTTPException:
        raise
    except Exception as exc:
        logger.exception("OAuth callback failed for provider %s",provider)
        raise HTTPException(401,"La connexion avec ce fournisseur a échoué. Réessayez.") from exc
    code=secrets.token_urlsafe(36)
    with connect() as db:
        db.execute("INSERT INTO oauth_login_codes(code_hash,user_id,expires_at,used_at) VALUES(?,?,?,NULL)",(token_hash(code),user_id,int(time.time())+180))
    target=f"{settings.oauth_web_base_url}/connexion/?{urlencode({'oauth_code':code})}"
    from fastapi.responses import RedirectResponse
    return RedirectResponse(target,status_code=303)

@app.post('/auth/oauth/exchange')
def oauth_exchange(x:OAuthExchangeIn):
    check_request_limit("oauth_exchange",hashlib.sha256(x.code.encode()).hexdigest(),8,900)
    stamp=int(time.time())
    with connect() as db:
        db.execute("BEGIN IMMEDIATE")
        row=db.execute("SELECT user_id,expires_at,used_at FROM oauth_login_codes WHERE code_hash=?",(token_hash(x.code),)).fetchone()
        if not row or row["used_at"] is not None or row["expires_at"]<stamp:
            raise HTTPException(400,"Le lien de connexion a expiré ou a déjà été utilisé.")
        changed=db.execute("UPDATE oauth_login_codes SET used_at=? WHERE code_hash=? AND used_at IS NULL AND expires_at>=?",(stamp,token_hash(x.code),stamp))
        if changed.rowcount!=1:
            raise HTTPException(400,"Le lien de connexion a déjà été utilisé.")
        result=session(db,row["user_id"],x.device_id)
        db.execute("DELETE FROM oauth_login_codes WHERE expires_at<? OR used_at IS NOT NULL",(stamp-86400,))
        return result

def check_request_limit(action,subject,limit,window_seconds):
    """Rate-limit all requests for an action, independently of success or failure."""
    hashed=hash_subject(subject); cutoff=int(time.time())-window_seconds
    with connect() as db:
        count=db.execute("SELECT COUNT(*) AS n FROM auth_attempts WHERE subject_hash=? AND action=? AND attempted_at>=?",(hashed,action,cutoff)).fetchone()['n']
    if count>=limit: raise HTTPException(429,"Trop de demandes. Réessayez plus tard.")
    record_auth_attempt(action,subject,True)
def get_or_create_oauth_user(identity):
    provider=identity["provider"]
    subject=identity["subject"]
    email=identity["email"].strip().lower()
    if provider not in {"google", "github", "apple"}:
        raise HTTPException(400, "Fournisseur de connexion non pris en charge.")
    if not subject or len(subject) > 255:
        raise HTTPException(403, "Identifiant du fournisseur invalide.")
    if not identity.get("email_verified") or not email or len(email)>320:
        raise HTTPException(403,"Une adresse e-mail vérifiée est nécessaire.")

    # A verified provider email may complete an unverified email registration,
    # but it must never revive a suspended, blocked, or deleted RAM IA account.
    linkable_statuses = {"email_pending_verification", "email_verified", "account_active"}
    stamp=now()
    with connect() as db:
        db.execute("BEGIN IMMEDIATE")
        linked=db.execute(
            "SELECT u.id, u.account_status FROM oauth_accounts a "
            "JOIN users u ON u.id=a.user_id "
            "WHERE a.provider=? AND a.provider_subject=?",
            (provider,subject),
        ).fetchone()

        if linked:
            if linked["account_status"] not in linkable_statuses:
                raise HTTPException(403, "Ce compte RAM IA est suspendu ou désactivé. Contactez l’assistance.")
            user_id=linked["id"]
        else:
            existing=db.execute(
                "SELECT id,account_status FROM users WHERE email=? COLLATE NOCASE",
                (email,),
            ).fetchone()
            if existing:
                if existing["account_status"] not in linkable_statuses:
                    raise HTTPException(403, "Cette adresse est associée à un compte RAM IA suspendu ou désactivé.")
                user_id=existing["id"]
            else:
                display_name=(identity.get("name") or email.split("@",1)[0]).strip()[:100] or "Utilisateur RAM IA"
                base=re.sub(r"[^a-zA-Z0-9_.-]+","-",email.split("@",1)[0]).strip("._-").lower() or "ramia-user"
                username=(base[:22]+"-"+secrets.token_hex(4))[:32]
                user_id=uid()
                db.execute(
                    "INSERT INTO users VALUES(?,?,?,?,?,?,?)",
                    (user_id,display_name,username,email,hash_password(secrets.token_urlsafe(48)),"account_active",stamp),
                )
                db.execute(
                    "INSERT INTO subscriptions(id,user_id,plan,status) VALUES(?,?,?,?)",
                    (uid(),user_id,"FREE","FREE"),
                )

            db.execute(
                "INSERT INTO oauth_accounts(provider,provider_subject,user_id,created_at) VALUES(?,?,?,?)",
                (provider,subject,user_id,stamp),
            )

        # Verified OAuth identity may complete a pending email registration.
        # Only the three explicitly linkable states can reach this update.
        if linked and linked["account_status"] != "account_active":
            db.execute("UPDATE users SET account_status='account_active' WHERE id=?", (user_id,))
        elif not linked and existing and existing["account_status"] != "account_active":
            db.execute("UPDATE users SET account_status='account_active' WHERE id=?", (user_id,))
    return user_id

@app.get('/auth/oauth/{provider}')
async def oauth_start(provider:str, request:Request):
    if len(settings.jwt_secret.encode())<32:
        raise HTTPException(503,"RAMIA_JWT_SECRET (32 caractères minimum) doit être configuré.")
    if not settings.oauth_api_public_url.startswith("https://") or not settings.oauth_web_base_url.startswith("https://"):
        raise HTTPException(503,"Les URL publiques OAuth de l’API et du site doivent utiliser HTTPS.")
    host=request.client.host if request.client else "unknown"
    check_request_limit("oauth_start",f"{provider}:{host}",15,900)
    client=get_oauth_client(provider)
    callback=f"{settings.oauth_api_public_url}/auth/oauth/{provider}/callback"
    return await authorize_redirect(client,request,callback,provider)

@app.get('/auth/oauth/{provider}/callback')
@app.post('/auth/oauth/{provider}/callback')
async def oauth_callback(provider:str, request:Request):
    client=get_oauth_client(provider)
    try:
        oauth_request=request
        apple_user=None
        if provider=="apple" and request.method=="POST":
            form=await request.form()
            if form.get("error"):
                raise HTTPException(400,"La connexion Apple a été annulée ou refusée.")
            params={key:form.get(key) for key in ("code","state") if form.get(key)}
            if not params.get("code") or not params.get("state"):
                raise HTTPException(400,"Réponse Apple incomplète.")
            if form.get("user"):
                try:
                    apple_user=json.loads(form.get("user"))
                except (TypeError, ValueError):
                    apple_user=None
            # Authlib's Starlette callback reads code/state from query_params;
            # Apple sends them as application/x-www-form-urlencoded in form_post.
            scope=dict(request.scope)
            scope["method"]="GET"
            scope["query_string"]=urlencode(params).encode()
            oauth_request=Request(scope,receive=request.receive)
        token=await client.authorize_access_token(oauth_request)
        if apple_user:
            token["apple_user"]=apple_user
        identity=await verified_identity(client,oauth_request,provider,token)
        user_id=get_or_create_oauth_user(identity)
    except HTTPException:
        raise
    except Exception as exc:
        logger.exception("OAuth callback failed for provider %s",provider)
        raise HTTPException(401,"La connexion avec ce fournisseur a échoué. Réessayez.") from exc
    code=secrets.token_urlsafe(36)
    with connect() as db:
        db.execute("INSERT INTO oauth_login_codes(code_hash,user_id,expires_at,used_at) VALUES(?,?,?,NULL)",(token_hash(code),user_id,int(time.time())+180))
    target=f"{settings.oauth_web_base_url}/connexion/?{urlencode({'oauth_code':code})}"
    from fastapi.responses import RedirectResponse
    return RedirectResponse(target,status_code=303)

@app.post('/auth/oauth/exchange')
def oauth_exchange(x:OAuthExchangeIn):
    check_request_limit("oauth_exchange",hashlib.sha256(x.code.encode()).hexdigest(),8,900)
    stamp=int(time.time())
    with connect() as db:
        db.execute("BEGIN IMMEDIATE")
        row=db.execute("SELECT user_id,expires_at,used_at FROM oauth_login_codes WHERE code_hash=?",(token_hash(x.code),)).fetchone()
        if not row or row["used_at"] is not None or row["expires_at"]<stamp:
            raise HTTPException(400,"Le lien de connexion a expiré ou a déjà été utilisé.")
        changed=db.execute("UPDATE oauth_login_codes SET used_at=? WHERE code_hash=? AND used_at IS NULL AND expires_at>=?",(stamp,token_hash(x.code),stamp))
        if changed.rowcount!=1:
            raise HTTPException(400,"Le lien de connexion a déjà été utilisé.")
        result=session(db,row["user_id"],x.device_id)
        db.execute("DELETE FROM oauth_login_codes WHERE expires_at<? OR used_at IS NOT NULL",(stamp-86400,))
        return result

@app.post('/auth/register',status_code=201)
def register(x:RegisterIn):
    if len(settings.jwt_secret)<32: raise HTTPException(503,"RAMIA_JWT_SECRET (32 caractères minimum) absent")
    ident=uid(); code=new_code(); stamp=now()
    try:
        with connect() as db:
            db.execute("BEGIN IMMEDIATE")
            db.execute("INSERT INTO users VALUES(?,?,?,?,?,?,?)",(ident,x.name.strip(),x.username,str(x.email).lower(),hash_password(x.password),'email_pending_verification',stamp))
            db.execute("INSERT INTO verifications VALUES(?,?,?,?,NULL)",(uid(),ident,hash_code(code),int(time.time())+900))
            db.execute("INSERT INTO subscriptions(id,user_id,plan,status) VALUES(?,?,?,?)",(uid(),ident,'FREE','FREE'))
    except Exception as e:
        if 'UNIQUE' in str(e): raise HTTPException(409,"Email ou nom d’utilisateur déjà utilisé")
        raise
    try: sent=send_verification(str(x.email),code)
    except Exception: sent=False
    if not sent: raise HTTPException(503,"Compte en attente ; SMTP doit être configuré pour envoyer le code")
    return {"status":"email_pending_verification"}
@app.post('/auth/verify-email')
def verify(x:VerifyIn):
    check_auth_limit('verify',str(x.email),8,900)
    with connect() as db:
        r=db.execute("SELECT u.id,v.id vid,v.code_hash,v.expires_at FROM users u JOIN verifications v ON v.user_id=u.id WHERE u.email=? AND u.account_status='email_pending_verification' AND v.verified_at IS NULL ORDER BY v.expires_at DESC LIMIT 1",(str(x.email).lower(),)).fetchone()
        if not r or r['expires_at']<int(time.time()) or not secrets.compare_digest(r['code_hash'],hash_code(x.code)):
            record_auth_attempt('verify',str(x.email),False)
            raise HTTPException(400,"Code invalide ou expiré")
        db.execute("UPDATE verifications SET verified_at=? WHERE id=?",(int(time.time()),r['vid'])); db.execute("UPDATE users SET account_status='email_verified' WHERE id=?",(r['id'],))
    record_auth_attempt('verify',str(x.email),True)
    return {"status":"email_verified"}
@app.post('/auth/resend-verification')
def resend_verification(x:ResendVerifyIn):
    with connect() as db:
        account=db.execute("SELECT id FROM users WHERE email=? AND account_status='email_pending_verification'",(str(x.email).lower(),)).fetchone()
        if not account: return {"status":"if_pending_code_sent"}
        latest=db.execute("SELECT expires_at FROM verifications WHERE user_id=? AND verified_at IS NULL ORDER BY expires_at DESC LIMIT 1",(account['id'],)).fetchone()
        if latest and latest['expires_at']-int(time.time())>840: raise HTTPException(429,"Attendez avant de demander un nouveau code")
        code=new_code(); db.execute("INSERT INTO verifications VALUES(?,?,?,?,NULL)",(uid(),account['id'],hash_code(code),int(time.time())+900))
    try: sent=send_verification(str(x.email),code)
    except Exception: sent=False
    if not sent: raise HTTPException(503,"Serveur email indisponible ; code non envoyé")
    return {"status":"if_pending_code_sent"}

@app.post('/newsletter/subscribe', status_code=202)
def newsletter_subscribe(x: NewsletterSubscribeIn):
    email = str(x.email).strip().lower()
    check_auth_limit('newsletter', email, 5, 3600)
    # Count every submission (not just failures) to limit repeated confirmation mail.
    record_auth_attempt('newsletter', email, False)
    if x.website:
        return {"status":"confirmation_required"}
    with connect() as db:
        existing = db.execute("SELECT verified_at FROM newsletter_subscribers WHERE email=?", (email,)).fetchone()
    if existing and existing["verified_at"]:
        return {"status":"confirmation_required"}
    if not settings.public_base_url.startswith("https://"):
        raise HTTPException(503, "La confirmation newsletter nécessite une URL publique HTTPS")
    confirmation = secrets.token_urlsafe(32)
    unsubscribe = secrets.token_urlsafe(32)
    expiry = int(time.time()) + 86400
    stamp = now()
    with connect() as db:
        db.execute("INSERT INTO newsletter_subscribers(email,confirmation_hash,confirmation_expires_at,unsubscribe_hash,subscribed_at,verified_at) VALUES(?,?,?,?,?,NULL) ON CONFLICT(email) DO UPDATE SET confirmation_hash=excluded.confirmation_hash,confirmation_expires_at=excluded.confirmation_expires_at,unsubscribe_hash=excluded.unsubscribe_hash,subscribed_at=excluded.subscribed_at WHERE newsletter_subscribers.verified_at IS NULL", (email, token_hash(confirmation), expiry, token_hash(unsubscribe), stamp))
    base = settings.public_base_url.rstrip("/")
    sent = send_newsletter_confirmation(email, f"{base}/newsletter/confirm?token={confirmation}", f"{base}/newsletter/unsubscribe?token={unsubscribe}")
    if not sent:
        with connect() as db:
            db.execute("DELETE FROM newsletter_subscribers WHERE email=? AND verified_at IS NULL", (email,))
        raise HTTPException(503, "Le service e-mail newsletter n’est pas configuré ou disponible")
    return {"status":"confirmation_required"}

@app.get('/newsletter/confirm')
def newsletter_confirm(token: str):
    if not token or len(token) > 200:
        raise HTTPException(400, "Lien de confirmation invalide ou expiré")
    digest = token_hash(token)
    with connect() as db:
        row = db.execute("SELECT 1 FROM newsletter_subscribers WHERE confirmation_hash=? AND confirmation_expires_at>?", (digest, int(time.time()))).fetchone()
    if not row:
        raise HTTPException(400, "Lien de confirmation invalide ou expiré")
    return HTMLResponse(f"<!doctype html><html lang='fr'><meta charset='utf-8'><meta name='viewport' content='width=device-width'><title>RAM IA — Newsletter</title><body><h1>Confirmer l’inscription</h1><p>Confirmez votre inscription à la newsletter RAM IA.</p><form method='post' action='/newsletter/confirm'><input type='hidden' name='token' value='{token}'><button type='submit'>Confirmer mon adresse</button></form></body></html>")

@app.post('/newsletter/confirm')
def newsletter_confirm_submit(token: str = Form(...)):
    if not token or len(token) > 200:
        raise HTTPException(400, "Lien de confirmation invalide ou expiré")
    digest = token_hash(token)
    with connect() as db:
        result = db.execute("UPDATE newsletter_subscribers SET verified_at=?,confirmation_hash=NULL,confirmation_expires_at=NULL WHERE confirmation_hash=? AND confirmation_expires_at>?", (now(), digest, int(time.time())))
    if result.rowcount != 1:
        raise HTTPException(400, "Lien de confirmation invalide ou expiré")
    return HTMLResponse("<!doctype html><html lang='fr'><meta charset='utf-8'><meta name='viewport' content='width=device-width'><title>RAM IA — Newsletter</title><body><h1>Inscription confirmée</h1><p>Votre adresse est inscrite à la newsletter RAM IA.</p><p>Un lien de désinscription se trouve dans le courriel de confirmation.</p></body></html>")

@app.get('/newsletter/unsubscribe')
def newsletter_unsubscribe(token: str):
    if not token or len(token) > 200:
        raise HTTPException(400, "Lien de désinscription invalide")
    digest = token_hash(token)
    with connect() as db:
        row = db.execute("SELECT 1 FROM newsletter_subscribers WHERE unsubscribe_hash=?", (digest,)).fetchone()
    if not row:
        raise HTTPException(400, "Lien de désinscription invalide ou déjà utilisé")
    return HTMLResponse(f"<!doctype html><html lang='fr'><meta charset='utf-8'><meta name='viewport' content='width=device-width'><title>RAM IA — Newsletter</title><body><h1>Confirmer la désinscription</h1><p>Confirmez le retrait de votre adresse de la newsletter RAM IA.</p><form method='post' action='/newsletter/unsubscribe'><input type='hidden' name='token' value='{token}'><button type='submit'>Me désinscrire</button></form></body></html>")

@app.post('/newsletter/unsubscribe')
def newsletter_unsubscribe_submit(token: str = Form(...)):
    if not token or len(token) > 200:
        raise HTTPException(400, "Lien de désinscription invalide ou déjà utilisé")
    digest = token_hash(token)
    with connect() as db:
        result = db.execute("DELETE FROM newsletter_subscribers WHERE unsubscribe_hash=?", (digest,))
    if result.rowcount != 1:
        raise HTTPException(400, "Lien de désinscription invalide ou déjà utilisé")
    return HTMLResponse("<!doctype html><html lang='fr'><meta charset='utf-8'><meta name='viewport' content='width=device-width'><title>RAM IA — Newsletter</title><body><h1>Désinscription effectuée</h1><p>Votre adresse a été retirée de la newsletter RAM IA.</p></body></html>")

@app.post('/auth/login')
def login(x:LoginIn):
    check_auth_limit('login',str(x.email),10,900)
    with connect() as db: r=db.execute("SELECT * FROM users WHERE email=? COLLATE NOCASE",(str(x.email),)).fetchone()
    if not r or not verify_password(x.password,r['password_hash']):
        record_auth_attempt('login',str(x.email),False)
        raise HTTPException(401,"Identifiants invalides")
    if r['account_status'] not in ('email_verified','account_active'):
        record_auth_attempt('login',str(x.email),False)
        raise HTTPException(403,"Email à vérifier")
    record_auth_attempt('login',str(x.email),True)
    with connect() as db:
        if x.device_id:
            db.execute("UPDATE sessions SET revoked_at=? WHERE user_id=? AND device_id=? AND revoked_at IS NULL",(int(time.time()),r['id'],x.device_id))
        db.execute("UPDATE users SET account_status='account_active' WHERE id=?",(r['id'],))
        return session(db,r['id'],x.device_id)
@app.post('/auth/refresh')
def refresh(x:RefreshIn):
    with connect() as db:
        r=db.execute("SELECT * FROM sessions WHERE refresh_hash=? AND revoked_at IS NULL",(token_hash(x.refresh_token),)).fetchone()
        if not r or r['expires_at']<int(time.time()): raise HTTPException(401,"Refresh token invalide")
        new=new_refresh(); db.execute("UPDATE sessions SET refresh_hash=? WHERE id=?",(token_hash(new),r['id']))
        return {"access_token":issue_access(r['user_id'],r['id']),"refresh_token":new,"token_type":"bearer","expires_in":settings.access_minutes*60}
@app.post('/auth/logout')
def logout(u=Depends(user)):
    with connect() as db: db.execute("UPDATE sessions SET revoked_at=? WHERE id=?",(int(time.time()),u['sid']))
    return {"status":"logged_out"}
@app.get('/me')
def me(u=Depends(user)):
    with connect() as db: return dict(db.execute("SELECT id,name,username,email,account_status,created_at FROM users WHERE id=?",(u['id'],)).fetchone())
@app.post('/conversations',status_code=201)
def new_conversation(x:ConversationIn,u=Depends(user)):
    ident=uid(); stamp=now()
    with connect() as db: db.execute("INSERT INTO conversations VALUES(?,?,?,?,?)",(ident,u['id'],x.title,stamp,stamp))
    return {"id":ident,"title":x.title,"created_at":stamp}
@app.get('/conversations')
def conversations(u=Depends(user)):
    with connect() as db: return [dict(r) for r in db.execute("SELECT id,title,created_at,updated_at FROM conversations WHERE user_id=? ORDER BY updated_at DESC",(u['id'],))]
@app.get('/conversations/{cid}')
def conversation(cid:str,u=Depends(user)):
    with connect() as db:
        c=db.execute("SELECT id,title FROM conversations WHERE id=? AND user_id=?",(cid,u['id'])).fetchone()
        if not c: raise HTTPException(404,"Conversation introuvable")
        msgs=db.execute("SELECT id,role,content,created_at FROM messages WHERE conversation_id=? ORDER BY created_at,rowid",(cid,)).fetchall()
    return {**dict(c),"messages":[dict(m) for m in msgs]}
@app.post('/conversations/{cid}/messages')
async def message(cid:str,x:MessageIn,u=Depends(user)):
    period=datetime.now(timezone.utc).strftime('%Y-%m')
    with connect() as db:
        db.execute("BEGIN IMMEDIATE")
        c=db.execute("SELECT id FROM conversations WHERE id=? AND user_id=?",(cid,u['id'])).fetchone()
        if not c: raise HTTPException(404,"Conversation introuvable")
        s=db.execute("SELECT status,current_period_end FROM subscriptions WHERE user_id=? ORDER BY rowid DESC LIMIT 1",(u['id'],)).fetchone(); ispro=has_active_pro(s); limit=settings.pro_limit if ispro else settings.free_limit
        history=db.execute("SELECT role,content FROM messages WHERE conversation_id=? ORDER BY rowid DESC LIMIT 20",(cid,)).fetchall()
        stamp=now()
        db.execute("INSERT INTO usage_quotas VALUES(?,?,?,?,?) ON CONFLICT(user_id,period) DO NOTHING",(u['id'],period,0,limit,stamp))
        reserved=db.execute("UPDATE usage_quotas SET messages_used=messages_used+1,updated_at=? WHERE user_id=? AND period=? AND messages_used<?",(stamp,u['id'],period,limit))
        if reserved.rowcount!=1: raise HTTPException(429,"Quota mensuel atteint")
        q=db.execute("SELECT messages_used FROM usage_quotas WHERE user_id=? AND period=?",(u['id'],period)).fetchone(); used=q['messages_used']
    try:
        messages=[{"role":r['role'],"content":r['content']} for r in reversed(history)]+[{"role":"user","content":x.content}]
        answer=await ai.reply(messages, retrieve_context(u['id'], " ".join([x.content] + [r['content'] for r in history if r['role']=='user'][-4:]), cid))
    except Exception as error:
        with connect() as db: db.execute("UPDATE usage_quotas SET messages_used=MAX(0,messages_used-1),updated_at=? WHERE user_id=? AND period=?",(now(),u['id'],period))
        if isinstance(error,RuntimeError): raise HTTPException(503,"Fournisseur IA non configuré ; quota non consommé")
        raise HTTPException(502,"Le fournisseur IA a échoué ; quota non consommé")
    stamp=now()
    with connect() as db:
        db.execute("BEGIN IMMEDIATE"); db.execute("INSERT INTO messages VALUES(?,?,?,?,?)",(uid(),cid,'user',x.content,stamp)); db.execute("INSERT INTO messages VALUES(?,?,?,?,?)",(uid(),cid,'assistant',answer,stamp))
        db.execute("UPDATE conversations SET updated_at=? WHERE id=?",(stamp,cid))
    return {"role":"assistant","content":answer,"usage":{"plan":"PRO" if ispro else "FREE","used":used,"limit":limit}}

@app.post('/agent/turn')
async def agent_turn(x:AgentTurnIn,u=Depends(user)):
    """Context-aware OpenAI tool selection. Device actions are proposals only; Android confirms and executes them."""
    period=datetime.now(timezone.utc).strftime('%Y-%m'); stamp=now()
    with connect() as db:
        db.execute("BEGIN IMMEDIATE")
        conversation=(db.execute("SELECT id FROM conversations WHERE id=? AND user_id=?",(x.conversation_id,u['id'])).fetchone()
                      if x.conversation_id else
                      db.execute("SELECT id FROM conversations WHERE user_id=? ORDER BY updated_at DESC LIMIT 1",(u['id'],)).fetchone())
        if x.conversation_id and not conversation: raise HTTPException(404,"Conversation introuvable")
        cid=conversation['id'] if conversation else uid()
        if not conversation: db.execute("INSERT INTO conversations VALUES(?,?,?,?,?)",(cid,u['id'],'RAM IA',stamp,stamp))
        history=db.execute("SELECT role,content FROM messages WHERE conversation_id=? ORDER BY rowid DESC LIMIT 20",(cid,)).fetchall()
        subscription=db.execute("SELECT status,current_period_end FROM subscriptions WHERE user_id=? ORDER BY rowid DESC LIMIT 1",(u['id'],)).fetchone()
        ispro=has_active_pro(subscription); limit=settings.pro_limit if ispro else settings.free_limit
        db.execute("INSERT INTO usage_quotas VALUES(?,?,?,?,?) ON CONFLICT(user_id,period) DO NOTHING",(u['id'],period,0,limit,stamp))
        reserved=db.execute("UPDATE usage_quotas SET messages_used=messages_used+1,updated_at=? WHERE user_id=? AND period=? AND messages_used<?",(stamp,u['id'],period,limit))
        if reserved.rowcount!=1: raise HTTPException(429,"Quota mensuel atteint")
        used=db.execute("SELECT messages_used FROM usage_quotas WHERE user_id=? AND period=?",(u['id'],period)).fetchone()['messages_used']
    try:
        messages=[{"role":r['role'],"content":r['content']} for r in reversed(history)]+[{"role":"user","content":x.content}]
        result=await ai.agent_turn(messages, retrieve_context(u['id'], " ".join([x.content] + [r['content'] for r in history if r['role']=='user'][-4:]), cid))
    except Exception as error:
        with connect() as db: db.execute("UPDATE usage_quotas SET messages_used=MAX(0,messages_used-1),updated_at=? WHERE user_id=? AND period=?",(now(),u['id'],period))
        if isinstance(error,RuntimeError): raise HTTPException(503,"Fournisseur IA non configuré ; quota non consommé")
        raise HTTPException(502,"L’agent RAM IA a échoué ; quota non consommé")
    actions=result.get('actions',[])
    if not ispro and any(action.get('action')=='web.browser.mission' for action in actions):
        actions=[action for action in actions if action.get('action')!='web.browser.mission']
        result['content'] += " Les missions de navigation automatisée sont disponibles avec l’abonnement Pro."
    if not ispro and len(actions)>1:
        actions=actions[:1]
        result['content'] += " Pour enchaîner plusieurs actions, l’abonnement Pro est requis."
    stamp=now()
    with connect() as db:
        db.execute("BEGIN IMMEDIATE")
        db.execute("INSERT INTO messages VALUES(?,?,?,?,?)",(uid(),cid,'user',x.content,stamp))
        db.execute("INSERT INTO messages VALUES(?,?,?,?,?)",(uid(),cid,'assistant',result['content'],stamp))
        db.execute("UPDATE conversations SET updated_at=? WHERE id=?",(stamp,cid))
    return {"role":"assistant","content":result['content'],"actions":actions,"conversation_id":cid,
            "usage":{"plan":"PRO" if ispro else "FREE","used":used,"limit":limit}}

def append_browser_answer(user_id:str, content:str):
    stamp=now()
    with connect() as db:
        conversation=db.execute("SELECT id FROM conversations WHERE user_id=? ORDER BY updated_at DESC LIMIT 1",(user_id,)).fetchone()
        if conversation:
            db.execute("INSERT INTO messages VALUES(?,?,?,?,?)",(uid(),conversation['id'],'assistant',content[:12000],stamp))
            db.execute("UPDATE conversations SET updated_at=? WHERE id=?",(stamp,conversation['id']))

@app.post('/agent/browser/mission')
async def browser_mission(x:BrowserMissionIn,u=Depends(pro)):
    """Run a multi-step visual browser mission in the caller's isolated Playwright session."""
    with connect() as db:
        conversation=db.execute("SELECT id FROM conversations WHERE user_id=? ORDER BY updated_at DESC LIMIT 1",(u['id'],)).fetchone()
        history=[]
        if conversation:
            rows=db.execute("SELECT role,content FROM messages WHERE conversation_id=? ORDER BY rowid DESC LIMIT 18",(conversation['id'],)).fetchall()
            history=[{"role":row['role'],"content":row['content']} for row in reversed(rows)]
    try:
        result=await asyncio.wait_for(browser_agent.start_mission(u['id'],history,x.mission),timeout=240)
    except asyncio.TimeoutError:
        raise HTTPException(504,"La mission navigateur a dépassé sa limite de temps")
    except LookupError:
        raise HTTPException(404,"Session navigateur introuvable")
    except RuntimeError as error:
        if str(error)=="OPENAI_API_KEY_NOT_CONFIGURED": raise HTTPException(503,"OpenAI n’est pas configuré côté serveur")
        if str(error)=="BROWSER_ACTION_AWAITING_CONFIRMATION": raise HTTPException(409,"Une confirmation navigateur est déjà en attente")
        raise HTTPException(503,"Le navigateur isolé n’est pas disponible")
    except Exception:
        raise HTTPException(502,"La mission navigateur a échoué")
    if result['status'] in ('completed','cancelled','manual_handoff'):
        append_browser_answer(u['id'],result['content'])
    return result

@app.post('/agent/browser/{session_id}/confirm')
async def confirm_browser_action(session_id:str,x:BrowserConfirmIn,u=Depends(pro)):
    try:
        result=await asyncio.wait_for(browser_agent.confirm(u['id'],session_id,x.approved),timeout=240)
    except asyncio.TimeoutError:
        raise HTTPException(504,"La reprise du navigateur a dépassé sa limite de temps")
    except LookupError:
        raise HTTPException(404,"Session navigateur introuvable")
    except RuntimeError:
        raise HTTPException(409,"Aucune action navigateur n’attend cette confirmation")
    except Exception:
        raise HTTPException(502,"La reprise de la mission navigateur a échoué")
    if result['status'] in ('completed','cancelled','manual_handoff'):
        append_browser_answer(u['id'],result['content'])
    return result

@app.post('/voice/speech')
async def voice_speech(x:MessageIn,u=Depends(user)):
    """Generate RAM's reply audio. Text remains the canonical persisted conversation."""
    from fastapi.responses import Response
    try:
        audio=await ai.speech(x.content)
    except RuntimeError:
        raise HTTPException(503,"Voix OpenAI non configurée")
    except Exception:
        raise HTTPException(502,"La synthèse vocale OpenAI a échoué")
    return Response(content=audio,media_type="audio/mpeg",headers={"Cache-Control":"no-store"})

@app.post('/voice/transcribe')
async def voice_transcribe(audio:UploadFile=File(...),u=Depends(user)):
    """Transcribe a short PCM WAV captured in-session; audio is never persisted by RAM IA."""
    if audio.content_type not in ('audio/wav','audio/x-wav','audio/wave'):
        raise HTTPException(415,"La capture vocale doit être un fichier WAV")
    data=await audio.read(8*1024*1024+1)
    await audio.close()
    if not data or len(data)>8*1024*1024:
        raise HTTPException(413,"Capture audio vide ou supérieure à 8 Mo")
    try:
        text=await ai.transcribe(data)
    except RuntimeError:
        raise HTTPException(503,"Transcription OpenAI non configurée")
    except Exception:
        raise HTTPException(502,"La transcription OpenAI a échoué")
    return {"text":text}
@app.get('/usage')
def usage(u=Depends(user)):
    period=datetime.now(timezone.utc).strftime('%Y-%m')
    with connect() as db:
        q=db.execute("SELECT messages_used FROM usage_quotas WHERE user_id=? AND period=?",(u['id'],period)).fetchone(); s=db.execute("SELECT status,current_period_end FROM subscriptions WHERE user_id=? ORDER BY rowid DESC LIMIT 1",(u['id'],)).fetchone()
    ispro=has_active_pro(s); return {"plan":"PRO" if ispro else "FREE","used":q['messages_used'] if q else 0,"limit":settings.pro_limit if ispro else settings.free_limit}
@app.get('/subscription')
def subscription(u=Depends(user)):
    return subscription_for(u['id'])

@app.get('/automations/access')
def automations_access(u=Depends(automation_plan)):
    """Called at workflow creation and again before every scheduled execution."""
    with connect() as db:
        active=db.execute("SELECT COUNT(*) AS n FROM automations WHERE user_id=? AND status='ACTIVE'",(u['id'],)).fetchone()['n']
        midnight=datetime.now(timezone.utc).replace(hour=0,minute=0,second=0,microsecond=0).isoformat()
        runs=db.execute("SELECT COUNT(*) AS n FROM automation_runs r JOIN automations a ON a.id=r.automation_id WHERE a.user_id=? AND r.started_at>=?",(u['id'],midnight)).fetchone()['n']
    return {"allowed":True,"plan":"ULTRA/AGENT","max_active":20,"max_runs_per_day":100,"active":active,"runs_today":runs}

def automation_next_run(trigger, after=None):
    after=after or datetime.now(timezone.utc)
    zone_name=trigger.get('time_zone') or 'UTC'
    try: zone=ZoneInfo(zone_name)
    except ZoneInfoNotFoundError: raise HTTPException(422,"Fuseau horaire invalide")
    if trigger['frequency']=='ONCE': return datetime.fromtimestamp(trigger['at_epoch_millis']/1000,timezone.utc).isoformat()
    if trigger['frequency']=='DELAY': return (after+timedelta(minutes=trigger['delay_minutes'])).isoformat()
    local=after.astimezone(zone); hour=trigger['hour']; minute=trigger['minute']
    candidate=local.replace(hour=hour,minute=minute,second=0,microsecond=0)
    if trigger['frequency']=='DAILY':
        if candidate<=local: candidate+=timedelta(days=1)
    elif trigger['frequency']=='WEEKLY':
        candidate+=timedelta(days=(trigger['day_of_week']-local.isoweekday())%7)
        if candidate<=local: candidate+=timedelta(days=7)
    elif trigger['frequency']=='MONTHLY':
        import calendar
        day=min(trigger['day_of_month'],calendar.monthrange(candidate.year,candidate.month)[1])
        candidate=candidate.replace(day=day)
        if candidate<=local:
            month=candidate.month+1; year=candidate.year+(month>12); month=(month-1)%12+1
            candidate=candidate.replace(year=year,month=month,day=min(trigger['day_of_month'],calendar.monthrange(year,month)[1]))
    return candidate.astimezone(timezone.utc).isoformat()

def automation_public(row):
    return {"id":row['id'],"name":row['name'],"status":row['status'],"trigger":json.loads(row['trigger_json']),
        "conditions":json.loads(row['conditions_json']),"actions":json.loads(row['actions_json']),
        "requires_confirmation":bool(row['requires_confirmation']),"failure_policy":row['failure_policy'],
        "created_at":row['created_at'],"last_run":row['last_run'],"next_run":row['next_run'],
        "last_result":row['last_result'],"run_count":row['run_count'],"is_running":bool(row['is_running'])}

@app.post('/automations',status_code=201)
def create_automation(x:AutomationCreateIn,u=Depends(automation_plan)):
    if x.trigger.type!='SCHEDULE': raise HTTPException(422,"Ce déclencheur événementiel n’est pas encore disponible sur cet appareil")
    if x.conditions: raise HTTPException(422,"Les conditions ne sont pas encore prises en charge")
    for index,action in enumerate(x.actions,1):
        if action.tool!='notification.remind': raise HTTPException(422,f"Étape {index} : seul l’outil notification.remind est activé actuellement")
        if set(action.arguments)!={'text'} or not action.arguments['text'].strip() or len(action.arguments['text'])>500:
            raise HTTPException(422,f"Étape {index} : le texte du rappel est invalide")
        if action.requires_confirmation: raise HTTPException(422,"Un rappel local ne prend pas en charge une confirmation d’exécution")
    with connect() as db:
        db.execute("BEGIN IMMEDIATE")
        count=db.execute("SELECT COUNT(*) AS n FROM automations WHERE user_id=? AND status='ACTIVE'",(u['id'],)).fetchone()['n']
        if count>=20: raise HTTPException(429,"La limite de 20 automatisations actives est atteinte")
        ident=uid(); stamp=now(); trigger=x.trigger.model_dump(mode='json')
        next_run=automation_next_run(trigger)
        db.execute("INSERT INTO automations(id,user_id,name,status,trigger_json,conditions_json,actions_json,requires_confirmation,failure_policy,created_at,next_run) VALUES(?,?,?,'ACTIVE',?,?,?,?,?,?,?)",
            (ident,u['id'],x.name.strip(),json.dumps(trigger,ensure_ascii=False),json.dumps([],ensure_ascii=False),json.dumps([a.model_dump(mode='json') for a in x.actions],ensure_ascii=False),int(x.requires_confirmation),x.failure_policy,stamp,next_run))
        row=db.execute("SELECT * FROM automations WHERE id=?",(ident,)).fetchone()
    return automation_public(row)

@app.get('/automations')
def list_automations(u=Depends(user)):
    with connect() as db: rows=db.execute("SELECT * FROM automations WHERE user_id=? ORDER BY created_at DESC",(u['id'],)).fetchall()
    return [automation_public(row) for row in rows]

@app.get('/automations/{automation_id}')
def get_automation(automation_id:str,u=Depends(user)):
    with connect() as db:
        row=db.execute("SELECT * FROM automations WHERE id=? AND user_id=?",(automation_id,u['id'])).fetchone()
        if not row: raise HTTPException(404,"Automatisation introuvable")
        runs=db.execute("SELECT * FROM automation_runs WHERE automation_id=? ORDER BY started_at DESC LIMIT 50",(automation_id,)).fetchall()
    return {**automation_public(row),"runs":[{"id":r['id'],"started_at":r['started_at'],"ended_at":r['ended_at'],"status":r['status'],"steps":json.loads(r['steps_json']),"error":r['error'],"result_summary":r['result_summary']} for r in runs]}

@app.put('/automations/{automation_id}')
def update_automation(automation_id:str,x:AutomationCreateIn,u=Depends(user)):
    require_automation_entitlement(u['id'])
    if x.trigger.type!='SCHEDULE' or x.conditions: raise HTTPException(422,"Ce déclencheur ou cette condition n’est pas encore pris en charge")
    for index,action in enumerate(x.actions,1):
        if action.tool!='notification.remind' or set(action.arguments)!={'text'} or not action.arguments['text'].strip() or len(action.arguments['text'])>500:
            raise HTTPException(422,f"Étape {index} : seul un rappel local valide peut être enregistré")
    with connect() as db:
        db.execute("BEGIN IMMEDIATE")
        row=db.execute("SELECT * FROM automations WHERE id=? AND user_id=?",(automation_id,u['id'])).fetchone()
        if not row: raise HTTPException(404,"Automatisation introuvable")
        if row['is_running']: raise HTTPException(409,"Attends la fin de l’exécution avant de modifier ce rappel")
        if row['status']=='ACTIVE': require_automation_entitlement(u['id'])
        trigger=x.trigger.model_dump(mode='json'); next_run=automation_next_run(trigger)
        db.execute("UPDATE automations SET name=?,trigger_json=?,conditions_json='[]',actions_json=?,requires_confirmation=?,failure_policy=?,next_run=?,last_result=NULL WHERE id=? AND user_id=?",
            (x.name.strip(),json.dumps(trigger,ensure_ascii=False),json.dumps([a.model_dump(mode='json') for a in x.actions],ensure_ascii=False),int(x.requires_confirmation),x.failure_policy,next_run,automation_id,u['id']))
        updated=db.execute("SELECT * FROM automations WHERE id=?",(automation_id,)).fetchone()
    return automation_public(updated)

@app.patch('/automations/{automation_id}/status')
def set_automation_status(automation_id:str,x:AutomationStatusIn,u=Depends(user)):
    if x.status=='ACTIVE': require_automation_entitlement(u['id'])
    with connect() as db:
        row=db.execute("SELECT id FROM automations WHERE id=? AND user_id=?",(automation_id,u['id'])).fetchone()
        if not row: raise HTTPException(404,"Automatisation introuvable")
        if x.status=='ACTIVE':
            n=db.execute("SELECT COUNT(*) AS n FROM automations WHERE user_id=? AND status='ACTIVE'",(u['id'],)).fetchone()['n']
            if n>=20: raise HTTPException(429,"La limite de 20 automatisations actives est atteinte")
        db.execute("UPDATE automations SET status=?,is_running=CASE WHEN ?='ACTIVE' THEN is_running ELSE 0 END WHERE id=?",(x.status,x.status,automation_id))
    return {"status":x.status}

@app.delete('/automations/{automation_id}',status_code=204)
def delete_automation(automation_id:str,u=Depends(user)):
    with connect() as db: cur=db.execute("DELETE FROM automations WHERE id=? AND user_id=?",(automation_id,u['id']))
    if not cur.rowcount: raise HTTPException(404,"Automatisation introuvable")

@app.post('/automations/emergency-stop')
def emergency_stop_automations(u=Depends(user)):
    with connect() as db:
        db.execute("BEGIN IMMEDIATE")
        db.execute("UPDATE automation_runs SET status='CANCELLED',ended_at=?,error='Arrêt d’urgence' WHERE status='RUNNING' AND automation_id IN (SELECT id FROM automations WHERE user_id=?)",(now(),u['id']))
        cur=db.execute("UPDATE automations SET status='PAUSED',is_running=0 WHERE user_id=? AND status='ACTIVE'",(u['id'],))
    return {"paused":cur.rowcount}

@app.post('/automations/{automation_id}/runs/start',status_code=201)
def start_automation_run(automation_id:str,u=Depends(automation_plan)):
    stamp_dt=datetime.now(timezone.utc); stamp=stamp_dt.isoformat(); run_id=uid()
    with connect() as db:
        db.execute("BEGIN IMMEDIATE")
        automation=db.execute("SELECT * FROM automations WHERE id=? AND user_id=?",(automation_id,u['id'])).fetchone()
        if not automation: raise HTTPException(404,"Automatisation introuvable")
        if automation['status']!='ACTIVE': raise HTTPException(409,"Cette automatisation est suspendue")
        stale_before=(stamp_dt-timedelta(minutes=2)).isoformat()
        stale=db.execute("SELECT id FROM automation_runs WHERE automation_id=? AND status='RUNNING' AND started_at<?",(automation_id,stale_before)).fetchall()
        for run in stale: db.execute("UPDATE automation_runs SET status='FAILED',ended_at=?,error='Exécution interrompue ou expirée' WHERE id=?",(stamp,run['id']))
        if stale:
            db.execute("UPDATE automations SET is_running=0 WHERE id=?",(automation_id,))
            automation=db.execute("SELECT * FROM automations WHERE id=?",(automation_id,)).fetchone()
        if automation['is_running']: raise HTTPException(409,"Une exécution est déjà en cours")
        if automation['next_run'] and datetime.fromisoformat(automation['next_run'].replace('Z','+00:00'))>stamp_dt: raise HTTPException(409,"Le déclencheur n’est pas encore atteint")
        midnight=stamp_dt.replace(hour=0,minute=0,second=0,microsecond=0).isoformat()
        count=db.execute("SELECT COUNT(*) AS n FROM automation_runs r JOIN automations a ON a.id=r.automation_id WHERE a.user_id=? AND r.started_at>=?",(u['id'],midnight)).fetchone()['n']
        if count>=100: raise HTTPException(429,"La limite de 100 exécutions quotidiennes est atteinte")
        changed=db.execute("UPDATE automations SET is_running=1 WHERE id=? AND status='ACTIVE' AND is_running=0",(automation_id,))
        if changed.rowcount!=1: raise HTTPException(409,"Cette automatisation ne peut pas démarrer")
        db.execute("INSERT INTO automation_runs(id,automation_id,started_at,status,steps_json) VALUES(?,?,?,'RUNNING','[]')",(run_id,automation_id,stamp))
    return {"run_id":run_id,"automation":automation_public(automation),"actions":json.loads(automation['actions_json'])}

@app.post('/automations/{automation_id}/runs/{run_id}/authorize/{step_index}')
def authorize_automation_step(automation_id:str,run_id:str,step_index:int,u=Depends(automation_plan)):
    with connect() as db:
        row=db.execute("SELECT a.status,a.actions_json,r.status run_status FROM automations a JOIN automation_runs r ON r.automation_id=a.id WHERE a.id=? AND a.user_id=? AND r.id=?",(automation_id,u['id'],run_id)).fetchone()
    if not row: raise HTTPException(404,"Exécution introuvable")
    if row['status']!='ACTIVE' or row['run_status']!='RUNNING': raise HTTPException(409,"L’exécution a été suspendue ou annulée")
    actions=json.loads(row['actions_json'])
    if step_index<0 or step_index>=len(actions): raise HTTPException(422,"Étape invalide")
    return {"action":actions[step_index]}

@app.post('/automations/{automation_id}/runs/{run_id}/finish')
def finish_automation_run(automation_id:str,run_id:str,x:AutomationRunFinishIn,u=Depends(user)):
    stamp=now()
    if any(not isinstance(step,dict) or len(json.dumps(step,ensure_ascii=False))>2500 for step in x.steps): raise HTTPException(422,"Journal d’étapes invalide")
    with connect() as db:
        db.execute("BEGIN IMMEDIATE")
        row=db.execute("SELECT r.id,a.trigger_json FROM automation_runs r JOIN automations a ON a.id=r.automation_id WHERE r.id=? AND r.automation_id=? AND a.user_id=? AND r.status='RUNNING'",(run_id,automation_id,u['id'])).fetchone()
        if not row: raise HTTPException(404,"Exécution en cours introuvable")
        trigger=json.loads(row['trigger_json']); next_run=None
        if x.status not in ('FAILED','CANCELLED') and trigger.get('frequency') not in ('ONCE','DELAY'):
            next_run=automation_next_run(trigger,datetime.now(timezone.utc)+timedelta(seconds=1))
        db.execute("UPDATE automation_runs SET ended_at=?,status=?,steps_json=?,error=?,result_summary=? WHERE id=?",(stamp,x.status,json.dumps(x.steps,ensure_ascii=False),x.error,x.result_summary,run_id))
        db.execute("UPDATE automations SET is_running=0,last_run=?,last_result=?,run_count=run_count+1,next_run=COALESCE(?,next_run),status=CASE WHEN ? IN ('FAILED','CANCELLED') OR ? IN ('ONCE','DELAY') THEN CASE WHEN ? IN ('ONCE','DELAY') THEN 'DISABLED' ELSE 'ERROR' END ELSE status END WHERE id=?",
            (stamp,x.result_summary or x.error,next_run,x.status,trigger.get('frequency'),x.status,automation_id))
    return {"status":x.status,"ended_at":stamp}
@app.post('/memories',status_code=201)
def add_memory(x:MemoryIn,u=Depends(pro)):
    ident=uid(); stamp=now()
    with connect() as db: db.execute("INSERT INTO memories VALUES(?,?,?,?,?,?)",(ident,u['id'],x.content,x.category,stamp,stamp))
    return {"id":ident,"content":x.content,"category":x.category,"created_at":stamp}
@app.get('/memories')
def memories(u=Depends(user)):
    with connect() as db: return [dict(r) for r in db.execute("SELECT id,content,category,created_at,updated_at FROM memories WHERE user_id=? ORDER BY updated_at DESC",(u['id'],))]
@app.put('/memories/{mid}')
def edit_memory(mid:str,x:MemoryUpdateIn,u=Depends(pro)):
    with connect() as db: cur=db.execute("UPDATE memories SET content=?,category=?,updated_at=? WHERE id=? AND user_id=?",(x.content,x.category,now(),mid,u['id']))
    if not cur.rowcount: raise HTTPException(404,"Mémoire introuvable")
    return {"status":"updated"}
@app.delete('/memories/{mid}',status_code=204)
def delete_memory(mid:str,u=Depends(user)):
    with connect() as db: cur=db.execute("DELETE FROM memories WHERE id=? AND user_id=?",(mid,u['id']))
    if not cur.rowcount: raise HTTPException(404,"Mémoire introuvable")
@app.post('/vision/analyze')
async def analyze_vision(x:VisionIn,u=Depends(pro)):
    if not x.consent: raise HTTPException(400,"Consentement explicite requis pour cette analyse")
    try: image=base64.b64decode(x.image_base64,validate=True)
    except (ValueError,binascii.Error): raise HTTPException(422,"Image base64 invalide")
    if not image or len(image)>8*1024*1024: raise HTTPException(413,"Image vide ou supérieure à 8 Mo")
    try: return await vision_provider.analyze(image,x.question)
    except RuntimeError: raise HTTPException(503,"Fournisseur de vision non configuré ; image non conservée")
@app.post('/agent/tasks',status_code=201)
def create_task(x:TaskIn,u=Depends(user)):
    steps=x.plan.get('steps')
    if not isinstance(steps,list) or not steps or len(steps)>20:
        raise HTTPException(422,"Le plan doit comporter de 1 à 20 étapes structurées")
    if any(not isinstance(s,dict) or not isinstance(s.get('action'),str) or not s.get('action') for s in steps):
        raise HTTPException(422,"Chaque étape doit nommer une action")
    if any(s.get('requires_confirmation') for s in steps) and x.risk_level=='LOW':
        raise HTTPException(422,"Un plan sensible ne peut pas être classé faible risque")
    if len(steps)>1:
        with connect() as db: sub=db.execute("SELECT status,current_period_end FROM subscriptions WHERE user_id=? ORDER BY rowid DESC LIMIT 1",(u['id'],)).fetchone()
        if not has_active_pro(sub): raise HTTPException(403,"Automatisations multi-étapes réservées à Pro")
    ident=uid(); stamp=now()
    with connect() as db: db.execute("INSERT INTO agent_tasks VALUES(?,?,?,?,?,?,?,NULL)",(ident,u['id'],x.intent,json.dumps(x.plan,ensure_ascii=False),'PLANNED',x.risk_level,stamp))
    return {"id":ident,"intent":x.intent,"plan":x.plan,"status":"PLANNED","risk_level":x.risk_level}
@app.get('/agent/tasks')
def tasks(u=Depends(user)):
    with connect() as db: rows=db.execute("SELECT * FROM agent_tasks WHERE user_id=? ORDER BY created_at DESC LIMIT 100",(u['id'],)).fetchall()
    return [{"id":r['id'],"intent":r['intent'],"plan":json.loads(r['plan_json']),"status":r['status'],"risk_level":r['risk_level'],"created_at":r['created_at']} for r in rows]
@app.get('/agent/tasks/{tid}')
def task(tid:str,u=Depends(user)):
    with connect() as db:
        r=db.execute("SELECT * FROM agent_tasks WHERE id=? AND user_id=?",(tid,u['id'])).fetchone()
        if not r: raise HTTPException(404,"Tâche introuvable")
        logs=db.execute("SELECT action_type,mechanism,status,detail,created_at FROM action_logs WHERE agent_task_id=? ORDER BY created_at",(tid,)).fetchall()
    return {"id":r['id'],"intent":r['intent'],"plan":json.loads(r['plan_json']),"status":r['status'],"risk_level":r['risk_level'],"logs":[dict(x) for x in logs]}
@app.post('/agent/tasks/{tid}/confirm')
def confirm(tid:str,x:ConfirmIn,u=Depends(user)):
    with connect() as db:
        r=db.execute("SELECT * FROM agent_tasks WHERE id=? AND user_id=?",(tid,u['id'])).fetchone()
        if not r: raise HTTPException(404,"Tâche introuvable")
        status='CONFIRMED' if x.confirmed else 'CANCELED'
        db.execute("UPDATE agent_tasks SET status=? WHERE id=?",(status,tid))
    return {"status":status,"message":"Le téléphone doit encore exécuter puis vérifier les actions."}
@app.post('/agent/tasks/{tid}/logs',status_code=201)
def log_action(tid:str,x:ActionLogIn,u=Depends(user)):
    with connect() as db:
        task=db.execute("SELECT status FROM agent_tasks WHERE id=? AND user_id=?",(tid,u['id'])).fetchone()
        if not task: raise HTTPException(404,"Tâche introuvable")
        if task['status'] not in ('CONFIRMED','RUNNING'): raise HTTPException(409,"La tâche doit être confirmée avant exécution")
        db.execute("INSERT INTO action_logs VALUES(?,?,?,?,?,?,?)",(uid(),tid,x.action_type,x.mechanism,x.status,x.detail,now()))
        next_status='RUNNING' if x.status=='SUCCEEDED' else x.status
        db.execute("UPDATE agent_tasks SET status=? WHERE id=?",(next_status,tid))
    return {"status":"logged"}
@app.post('/agent/tasks/{tid}/complete')
def complete_task(tid:str,u=Depends(user)):
    with connect() as db:
        task=db.execute("SELECT * FROM agent_tasks WHERE id=? AND user_id=?",(tid,u['id'])).fetchone()
        if not task: raise HTTPException(404,"Tâche introuvable")
        if task['status'] not in ('CONFIRMED','RUNNING','REDIRECTED','FAILED'): raise HTTPException(409,"La tâche n’est pas en cours d’exécution")
        plan=json.loads(task['plan_json']); expected=len(plan.get('steps',[]))
        logs=db.execute("SELECT status FROM action_logs WHERE agent_task_id=? ORDER BY created_at",(tid,)).fetchall()
        states={row['status'] for row in logs}
        if len(logs)<expected and not states.intersection({'FAILED','REDIRECTED'}): raise HTTPException(409,"Toutes les étapes ne possèdent pas encore de résultat")
        final='FAILED' if 'FAILED' in states else ('REDIRECTED' if 'REDIRECTED' in states else 'SUCCEEDED')
        db.execute("UPDATE agent_tasks SET status=?,completed_at=? WHERE id=?",(final,now(),tid))
    return {"status":final,"completed_at":now()}

PAYMENT_PRICES = {"momo": (23000, "XOF"), "card": (4000, "USD")}


@app.get('/subscription/payment-options')
async def subscription_payment_options(u=Depends(user)):
    if not settings.saspay_api_key:
        raise HTTPException(503, "Le catalogue SasPay n’est pas configuré côté serveur")
    try:
        return {"countries": await saspay.payment_catalog()}
    except SasPayError as error:
        raise HTTPException(502, "Les moyens Mobile Money SasPay sont momentanément indisponibles") from error


def webhook_signature_valid(raw_body: bytes, signature: str, timestamp: str) -> bool:
    if not settings.saspay_webhook_secret or not signature or not timestamp.isdigit():
        return False
    if abs(int(time.time()) - int(timestamp)) > 300:
        return False
    expected = hmac.new(settings.saspay_webhook_secret.encode(), timestamp.encode() + b"." + raw_body, hashlib.sha256).hexdigest()
    return hmac.compare_digest(expected, signature)


def normalized_amount(value) -> str:
    try:
        return f"{float(value):.2f}"
    except (TypeError, ValueError):
        return ""


def apply_provider_payment_status(local_id: str, remote: dict, event_type: str, raw_payload: str = ""):
    """Persist a provider-confirmed transition once; only verified exact pay-ins grant PRO."""
    status = str(remote.get("status", "")).upper()
    if status not in {"SUCCESS", "FAILED", "CANCELLED", "PENDING", "EXPIRED"}:
        raise HTTPException(502, "Statut SasPay inconnu")
    stamp = now()
    with connect() as db:
        db.execute("BEGIN IMMEDIATE")
        payment = db.execute("SELECT * FROM payments WHERE id=?", (local_id,)).fetchone()
        if not payment:
            raise HTTPException(404, "Paiement introuvable")
        if status == "SUCCESS":
            if remote.get("id") and payment["provider_ref"] and remote["id"] != payment["provider_ref"]:
                raise HTTPException(409, "La transaction SasPay ne correspond pas au paiement")
            if remote.get("flow_direction") and str(remote["flow_direction"]).upper() != "INBOUND":
                raise HTTPException(409, "La transaction SasPay n’est pas un encaissement")
            remote_currency = str(remote.get("currency", "")).upper()
            remote_amount = normalized_amount(remote.get("requested_amount", remote.get("amount")))
            expected_amount = normalized_amount(payment["amount"] / 100 if payment["currency"] == "USD" else payment["amount"])
            if remote_currency != payment["currency"] or remote_amount != expected_amount:
                raise HTTPException(409, "Montant ou devise du paiement SasPay incorrect")
            if remote.get("transaction_type") and str(remote["transaction_type"]).upper() not in {"PAIEMENT", "PAYMENT"}:
                raise HTTPException(409, "La transaction SasPay n’est pas un paiement")
        db.execute("INSERT OR IGNORE INTO payment_events(id,payment_id,event_type,payload_raw,received_at,processed_at) VALUES(?,?,?,?,?,?)", (uid(), local_id, event_type, raw_payload[:20000], stamp, stamp))
        if status == "SUCCESS" and payment["status"] != "SUCCESS":
            db.execute("UPDATE payments SET status='SUCCESS',updated_at=? WHERE id=?", (stamp, local_id))
            subscription = db.execute("SELECT * FROM subscriptions WHERE id=? AND user_id=?", (payment["subscription_id"], payment["user_id"])).fetchone()
            current = datetime.now(timezone.utc)
            if subscription and subscription["status"] == "ACTIVE" and subscription["current_period_end"]:
                try:
                    existing_end = datetime.fromisoformat(subscription["current_period_end"].replace("Z", "+00:00"))
                    current = max(current, existing_end)
                except ValueError:
                    pass
            end = (current + timedelta(days=30)).isoformat()
            if subscription:
                db.execute("UPDATE subscriptions SET plan='PRO',status='ACTIVE',started_at=COALESCE(started_at,?),current_period_end=? WHERE id=?", (stamp, end, subscription["id"]))
            else:
                sid = uid()
                db.execute("INSERT INTO subscriptions(id,user_id,plan,status,started_at,current_period_end) VALUES(?,?,'PRO','ACTIVE',?,?)", (sid, payment["user_id"], stamp, end))
                db.execute("UPDATE payments SET subscription_id=? WHERE id=?", (sid, local_id))
        elif status in {"FAILED", "CANCELLED", "EXPIRED"} and payment["status"] == "PENDING":
            db.execute("UPDATE payments SET status=?,updated_at=? WHERE id=?", (status, stamp, local_id))
            db.execute("UPDATE subscriptions SET plan='FREE',status='FREE',started_at=NULL,current_period_end=NULL WHERE id=? AND status='PENDING'", (payment["subscription_id"],))
        elif status == "PENDING" and payment["status"] == "PENDING":
            db.execute("UPDATE payments SET updated_at=? WHERE id=?", (stamp, local_id))
        return dict(db.execute("SELECT id,user_id,subscription_id,amount,currency,method,status,provider_ref,checkout_url,created_at,updated_at FROM payments WHERE id=?", (local_id,)).fetchone())


async def reconcile_payment(local_id: str, raw_payload: str = ""):
    with connect() as db:
        payment = db.execute("SELECT provider_ref,status FROM payments WHERE id=?", (local_id,)).fetchone()
    if not payment:
        raise HTTPException(404, "Paiement introuvable")
    if payment["status"] == "SUCCESS":
        with connect() as db:
            return dict(db.execute("SELECT id,user_id,subscription_id,amount,currency,method,status,provider_ref,checkout_url,created_at,updated_at FROM payments WHERE id=?", (local_id,)).fetchone())
    if not payment["provider_ref"]:
        return apply_provider_payment_status(local_id, {"status": "PENDING"}, "verification.pending", raw_payload)
    try:
        verified = await saspay.verify_payment(payment["provider_ref"])
    except SasPayError as error:
        raise HTTPException(502, "Vérification SasPay indisponible") from error
    return apply_provider_payment_status(local_id, verified, f"verification.{str(verified.get('status','unknown')).lower()}", raw_payload)


@app.post('/subscription/checkout', status_code=201)
@app.post('/payments/init', status_code=201)
async def checkout(x: CheckoutIn, u=Depends(user)):
    if not settings.saspay_api_key or not settings.saspay_webhook_secret:
        raise HTTPException(503, "SasPay n’est pas configuré côté serveur")
    if x.method == "momo":
        if not x.country_code or not x.network:
            raise HTTPException(422, "Choisissez un pays et un opérateur Mobile Money")
        try:
            available = await saspay.payment_network_available(x.country_code.upper(), x.network)
        except SasPayError as error:
            raise HTTPException(502, "Impossible de vérifier la disponibilité SasPay") from error
        if not available:
            raise HTTPException(422, "Cet opérateur n’est pas disponible pour les paiements SasPay dans ce pays")
    if not settings.public_base_url.startswith("https://"):
        raise HTTPException(503, "Configurez RAMIA_PUBLIC_BASE_URL en HTTPS pour le retour SasPay")
    amount, currency = PAYMENT_PRICES[x.method]
    stamp = now(); payment_id = uid()
    with connect() as db:
        db.execute("BEGIN IMMEDIATE")
        pending = db.execute("SELECT id FROM payments WHERE user_id=? AND status='PENDING' ORDER BY created_at DESC LIMIT 1", (u["id"],)).fetchone()
        if pending:
            raise HTTPException(409, "Un paiement est déjà en attente. Vérifiez son statut avant d’en créer un autre.")
        subscription = db.execute("SELECT * FROM subscriptions WHERE user_id=? AND plan='PRO' ORDER BY rowid DESC LIMIT 1", (u["id"],)).fetchone()
        if not subscription:
            subscription_id = uid()
            db.execute("INSERT INTO subscriptions(id,user_id,plan,status) VALUES(?,?,'PRO','PENDING')", (subscription_id, u["id"]))
        else:
            subscription_id = subscription["id"]
        customer = db.execute("SELECT name,email FROM users WHERE id=?", (u["id"],)).fetchone()
        db.execute("INSERT INTO payments(id,user_id,subscription_id,amount,currency,method,status,provider_ref,checkout_url,created_at,updated_at) VALUES(?,?,?,?,?,?,'PENDING',NULL,NULL,?,?)", (payment_id,u["id"],subscription_id,amount,currency,x.method,stamp,stamp))
        if subscription and subscription["status"] != "ACTIVE":
            db.execute("UPDATE subscriptions SET status='PENDING' WHERE id=?", (subscription_id,))
    name_parts = customer["name"].strip().split()
    first = name_parts[0] if name_parts else "RAM IA"
    last = " ".join(name_parts[1:])
    return_url = f"{settings.public_base_url.rstrip('/')}/subscription/return?payment_id={payment_id}"
    provider_payload = {
        "amount": f"{amount / 100:.2f}" if currency == "USD" else f"{amount:.2f}",
        "currency": currency,
        "country": x.country_code.upper() if x.method == "momo" else "XX",
        "description": "Abonnement RAM IA PRO · 30 jours",
        "customer": {"email": customer["email"], "first_name": first, "last_name": last, "phone": x.phone},
        "network": x.network if x.method == "momo" else "card",
        "return_url": return_url,
        "fee_charge_mode": "DEDUCTED",
    }
    try:
        result = await saspay.create_payment(provider_payload, payment_id)
        provider_ref = str(result.get("id", ""))
        checkout_url = str(result.get("checkout_url", ""))
        status = str(result.get("status", "")).upper()
        if not provider_ref or status not in {"PENDING", "SUCCESS"}:
            raise SasPayError("SASPAY_INVALID_RESPONSE")
        with connect() as db:
            db.execute("UPDATE payments SET provider_ref=?,checkout_url=?,updated_at=? WHERE id=?", (provider_ref,checkout_url,now(),payment_id))
        if status == "SUCCESS":
            await reconcile_payment(payment_id)
    except SasPayError as error:
        error_text = str(error)
        # A timeout, 5xx, or malformed response can happen after SasPay created
        # the charge. Preserve PENDING so the same idempotency key can be reconciled.
        definitive_rejection = error_text.startswith("SASPAY_REJECTED:") or (
            error_text.startswith("SASPAY_HTTP_") and not any(
                error_text.startswith(f"SASPAY_HTTP_{code}:") for code in (429, 500, 501, 502, 503, 504)
            )
        )
        if definitive_rejection:
            with connect() as db:
                db.execute("UPDATE payments SET status='FAILED',updated_at=? WHERE id=?", (now(),payment_id))
                db.execute("UPDATE subscriptions SET plan='FREE',status='FREE',started_at=NULL,current_period_end=NULL WHERE id=? AND status='PENDING'", (subscription_id,))
        if error_text.startswith("SASPAY_HTTP_") or error_text.startswith("SASPAY_REJECTED:"):
            raise HTTPException(502, "SasPay n’a pas pu créer le paiement") from error
        raise HTTPException(503, "SasPay est indisponible ou mal configuré") from error
    return {"id":payment_id,"status":"PENDING" if status == "PENDING" else "SUCCESS","checkout_url":checkout_url,"amount":normalized_amount(amount / 100 if currency == "USD" else amount),"currency":currency,"subscription":subscription_for(u["id"])}


@app.get('/subscription/payments/{payment_id}')
async def subscription_payment_status(payment_id: str, u=Depends(user)):
    with connect() as db:
        payment = db.execute("SELECT id FROM payments WHERE id=? AND user_id=?", (payment_id,u["id"])).fetchone()
    if not payment:
        raise HTTPException(404, "Paiement introuvable")
    result = await reconcile_payment(payment_id)
    return {"id":result["id"],"status":result["status"],"subscription":subscription_for(u["id"])}


@app.post('/payments/webhook')
async def webhook(request: Request):
    raw = await request.body()
    signature = request.headers.get("X-Webhook-Signature", "")
    timestamp = request.headers.get("X-Webhook-Timestamp", "")
    if not webhook_signature_valid(raw, signature, timestamp):
        raise HTTPException(401, "Signature SasPay invalide ou expirée")
    try:
        event = json.loads(raw)
    except (ValueError, json.JSONDecodeError):
        raise HTTPException(400, "Événement SasPay invalide")
    event_type = str(event.get("event", ""))
    if request.headers.get("X-Webhook-Event") not in ("", event_type):
        raise HTTPException(400, "Type d’événement SasPay incohérent")
    data = event.get("data") or {}
    provider_ref = str(data.get("id", ""))
    if event_type not in {"transaction.success", "transaction.failed", "transaction.cancelled"} or not provider_ref:
        return {"received": True, "ignored": True}
    with connect() as db:
        payment = db.execute("SELECT id FROM payments WHERE provider_ref=?", (provider_ref,)).fetchone()
    if not payment:
        return {"received": True, "ignored": True}
    if event_type == "transaction.success":
        # The signed callback is only a trigger. The server independently fetches
        # the transaction and validates status, inbound direction, amount and currency.
        await reconcile_payment(payment["id"], raw.decode("utf-8", "replace"))
    else:
        status = "CANCELLED" if event_type.endswith("cancelled") else "FAILED"
        apply_provider_payment_status(payment["id"], {"status":status}, event_type, raw.decode("utf-8", "replace"))
    return {"received": True}


@app.get('/subscription/return')
def subscription_return(payment_id: str):
    # SasPay return redirects are UX only. The app still queries our authenticated API.
    from fastapi.responses import HTMLResponse
    from urllib.parse import quote
    safe_id = quote(payment_id, safe="")
    return HTMLResponse(f"<meta name='viewport' content='width=device-width'><title>RAM IA</title><p>Retournez dans RAM IA pour vérifier l’état du paiement.</p><a href='ramia://subscription/payment-return?payment_id={safe_id}'>Ouvrir RAM IA</a>")


# Serve the official website from the same Render service when its files are present.
# The repository-relative fallback keeps API tests and local development importable.
# Keep this catch-all mount last so API routes, /health and /docs take precedence.
website_dir = Path("/app/website")
if not website_dir.is_dir():
    website_dir = Path(__file__).resolve().parents[3] / "website"
if website_dir.is_dir():
    app.mount("/", StaticFiles(directory=str(website_dir), html=True), name="website")
