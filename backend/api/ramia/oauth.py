"""OAuth provider clients for Google, GitHub and Sign in with Apple."""
from __future__ import annotations

import time
import hmac
import secrets
import re
import jwt
from authlib.integrations.starlette_client import OAuth
from fastapi import HTTPException, Request

from .config import settings

oauth = OAuth()


def _apple_client_secret() -> str:
    if not all((settings.apple_client_id, settings.apple_team_id, settings.apple_key_id, settings.apple_private_key)):
        raise HTTPException(503, "La connexion Apple n’est pas encore configurée.")
    try:
        return jwt.encode(
            {
                "iss": settings.apple_team_id,
                "iat": int(time.time()),
                "exp": int(time.time()) + 300,
                "aud": "https://appleid.apple.com",
                "sub": settings.apple_client_id,
            },
            settings.apple_private_key.replace("\\n", "\n"),
            algorithm="ES256",
            headers={"kid": settings.apple_key_id},
        )
    except Exception as exc:
        raise HTTPException(503, "Impossible de préparer la connexion Apple.") from exc


def get_oauth_client(provider: str):
    if provider == "google":
        if not settings.google_client_id or not settings.google_client_secret:
            raise HTTPException(503, "La connexion Google n’est pas encore configurée.")
        return oauth.create_client("google") or oauth.register(
            name="google",
            client_id=settings.google_client_id,
            client_secret=settings.google_client_secret,
            server_metadata_url="https://accounts.google.com/.well-known/openid-configuration",
            client_kwargs={"scope": "openid email profile"},
        )
    if provider == "github":
        if not settings.github_client_id or not settings.github_client_secret:
            raise HTTPException(503, "La connexion GitHub n’est pas encore configurée.")
        return oauth.create_client("github") or oauth.register(
            name="github",
            client_id=settings.github_client_id,
            client_secret=settings.github_client_secret,
            authorize_url="https://github.com/login/oauth/authorize",
            access_token_url="https://github.com/login/oauth/access_token",
            api_base_url="https://api.github.com/",
            client_kwargs={"scope": "read:user user:email"},
        )
    if provider == "apple":
        if not all((settings.apple_client_id, settings.apple_team_id, settings.apple_key_id, settings.apple_private_key)):
            raise HTTPException(503, "La connexion Apple n’est pas encore configurée.")
        client = oauth.create_client("apple")
        if client is None:
            client = oauth.register(
                name="apple",
                client_id=settings.apple_client_id,
                client_secret=_apple_client_secret(),
                token_endpoint_auth_method="client_secret_post",
                server_metadata_url="https://appleid.apple.com/.well-known/openid-configuration",
                client_kwargs={"scope": "name email"},
            )
        else:
            client.client_secret = _apple_client_secret()
        return client
    raise HTTPException(404, "Fournisseur de connexion inconnu.")


async def authorize_redirect(client, request: Request, redirect_uri: str, provider: str):
    if provider == "apple":
        nonce = secrets.token_urlsafe(32)
        request.session["apple_oauth_nonce"] = nonce
        return await client.authorize_redirect(
            request,
            redirect_uri,
            response_type="code id_token",
            response_mode="form_post",
            scope="name email",
            nonce=nonce,
        )
    return await client.authorize_redirect(request, redirect_uri)


def verify_apple_id_token(id_token: str, expected_nonce: str | None) -> dict:
    if not id_token or not expected_nonce:
        raise HTTPException(401, "Jeton ou nonce Apple manquant.")
    try:
        signing_key = jwt.PyJWKClient("https://appleid.apple.com/auth/keys").get_signing_key_from_jwt(id_token).key
        claims = jwt.decode(
            id_token,
            signing_key,
            algorithms=["RS256"],
            audience=settings.apple_client_id,
            issuer="https://appleid.apple.com",
            options={"require": ["exp", "iat", "sub", "email"]},
        )
        if not hmac.compare_digest(str(claims.get("nonce", "")), expected_nonce):
            raise ValueError("nonce")
        if claims.get("email_verified") not in (True, "true", "True", 1):
            raise ValueError("email not verified")
        return claims
    except Exception as exc:
        raise HTTPException(401, "Le jeton d’identité Apple n’a pas pu être vérifié.") from exc


async def verified_identity(client, request: Request, provider: str, token: dict) -> dict:
    if provider == "apple":
        claims = verify_apple_id_token(token.get("id_token", ""), request.session.pop("apple_oauth_nonce", None))
        email = claims.get("email")
        user_data = token.get("apple_user") or {}
        raw_name = user_data.get("name") or {}
        first = raw_name.get("firstName", "") if isinstance(raw_name, dict) else ""
        last = raw_name.get("lastName", "") if isinstance(raw_name, dict) else ""
        name = re.sub(r"[\x00-\x1f\x7f]", "", f"{first} {last}").strip()[:100] or email.split("@", 1)[0]
        return {"provider": provider, "subject": str(claims["sub"]), "email": email.lower(), "name": name, "email_verified": True}

    if provider == "google":
        try:
            # Authlib validates OIDC id_tokens during authorize_access_token
            # and exposes the verified claims as token["userinfo"].
            claims = token.get("userinfo")
            if not claims:
                claims = await client.parse_id_token(request, token)
        except Exception as exc:
            raise HTTPException(401, "La vérification du compte fournisseur a échoué.") from exc
        verified = claims.get("email_verified") in (True, "true", "True", 1)
        email = claims.get("email")
        if not email or not verified:
            raise HTTPException(403, "Le fournisseur n’a pas confirmé cette adresse e-mail.")
        name = claims.get("name") or claims.get("given_name") or email.split("@", 1)[0]
        return {"provider": provider, "subject": str(claims["sub"]), "email": email.lower(), "name": name, "email_verified": True}

    profile_response = await client.get("user", token=token)
    if profile_response.status_code != 200:
        raise HTTPException(401, "Impossible de lire le profil GitHub.")
    profile = profile_response.json()
    emails_response = await client.get("user/emails", token=token)
    if emails_response.status_code != 200:
        raise HTTPException(401, "Impossible de vérifier l’adresse e-mail GitHub.")
    verified_email = next(
        (item.get("email") for item in emails_response.json() if item.get("primary") and item.get("verified")),
        None,
    ) or next((item.get("email") for item in emails_response.json() if item.get("verified")), None)
    if not verified_email:
        raise HTTPException(403, "Ajoutez et vérifiez une adresse e-mail sur GitHub avant de continuer.")
    return {
        "provider": provider,
        "subject": str(profile["id"]),
        "email": verified_email.lower(),
        "name": profile.get("name") or profile.get("login") or verified_email.split("@", 1)[0],
        "email_verified": True,
    }
