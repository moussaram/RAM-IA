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

def send_password_reset(email: str, code: str) -> bool:
    if not all([settings.smtp_host,settings.smtp_user,settings.smtp_password,settings.mail_from]):
        return False
    message=EmailMessage()
    message["Subject"]="Réinitialisation de votre mot de passe RAM IA"
    message["From"]=settings.mail_from
    message["To"]=email
    message.set_content(
        "Bonjour,\\n\\nVoici votre code de réinitialisation RAM IA : "+code+
        "\\n\\nCe code expire dans 15 minutes et ne peut être utilisé qu’une seule fois.\\n"+
        "Si vous n’avez pas demandé cette réinitialisation, ignorez ce message.\\n"
    )
    with smtplib.SMTP(settings.smtp_host,settings.smtp_port,timeout=15) as server:
        server.starttls()
        server.login(settings.smtp_user,settings.smtp_password)
        server.send_message(message)
    return True
