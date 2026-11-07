import smtplib
from email.message import EmailMessage
from .config import settings

def send_verification(email: str, code: str) -> bool:
    if not all((settings.smtp_host, settings.smtp_user, settings.smtp_password, settings.smtp_from)):
        return False
    msg=EmailMessage(); msg["Subject"]="Votre code de vérification RAM IA"; msg["From"]=settings.smtp_from; msg["To"]=email
    msg.set_content(f"Votre code de vérification RAM IA est : {code}. Il expire dans 15 minutes.")
    with smtplib.SMTP(settings.smtp_host, settings.smtp_port, timeout=10) as server:
        server.starttls(); server.login(settings.smtp_user, settings.smtp_password); server.send_message(msg)
    return True

def send_newsletter_confirmation(email: str, confirmation_url: str, unsubscribe_url: str) -> bool:
    if not all((settings.smtp_host, settings.smtp_user, settings.smtp_password, settings.smtp_from)):
        return False
    msg=EmailMessage(); msg["Subject"]="Confirmez votre inscription à la newsletter RAM IA"; msg["From"]=settings.smtp_from; msg["To"]=email
    msg.set_content(f"Confirmez votre inscription à la newsletter RAM IA : {confirmation_url}\n\nPour vous désinscrire : {unsubscribe_url}\n")
    try:
        with smtplib.SMTP(settings.smtp_host, settings.smtp_port, timeout=10) as server:
            server.starttls(); server.login(settings.smtp_user, settings.smtp_password); server.send_message(msg)
        return True
    except Exception:
        return False
