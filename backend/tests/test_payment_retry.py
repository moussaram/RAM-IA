import asyncio
from types import SimpleNamespace
import ramia.db as dbmod
import ramia.main as main


def _payment_db(tmp_path,monkeypatch):
    monkeypatch.setattr(dbmod,"settings",SimpleNamespace(database_path=str(tmp_path/"payments.sqlite3")))
    dbmod.initialize()
    monkeypatch.setattr(main,"settings",SimpleNamespace(saspay_api_key="test-key",saspay_webhook_secret="test-secret",public_base_url="https://ramia.example"))
    monkeypatch.setattr(main,"subscription_for",lambda user_id:{"plan":"FREE","status":"FREE"})
    monkeypatch.setattr(main,"check_auth_limit",lambda *args,**kwargs:None)
    monkeypatch.setattr(main,"check_request_limit",lambda *args,**kwargs:None)
    monkeypatch.setattr(main,"record_auth_attempt",lambda *args,**kwargs:None)
    monkeypatch.setattr(main,"hash_code",lambda value:"phone-hash:"+value)
    user_id="33333333-3333-4333-8333-333333333333"
    with dbmod.connect() as db:
        db.execute("INSERT INTO users VALUES(?,?,?,?,?,?,?)",(user_id,"Payment User","payment_user","pay@example.com","hash","email_verified","2026-01-01T00:00:00+00:00"))
    return {"id":user_id},user_id


def test_uncertain_saspay_creation_can_be_retried_with_same_idempotency_key(tmp_path,monkeypatch):
    user,user_id=_payment_db(tmp_path,monkeypatch)
    class FakeSasPay:
        def __init__(self): self.keys=[]
        async def create_payment(self,payload,key):
            self.keys.append(key)
            if len(self.keys)==1: raise main.SasPayError("SASPAY_UNAVAILABLE")
            return {"id":"provider-payment-1","status":"PENDING","checkout_url":"https://checkout.example/pay"}
    fake=FakeSasPay();monkeypatch.setattr(main,"saspay",fake)
    request=main.CheckoutIn(method="card",phone="+22997000000")
    created=asyncio.run(main.checkout(request,user))
    assert created["status"]=="PENDING" and created["retry_required"] is True
    pending=main.pending_subscription_payment(user)
    assert pending["id"]==created["id"] and pending["retry_required"] is True
    assert pending["method"]=="card" and pending["network"]=="card"
    from fastapi import HTTPException
    wrong=main.CheckoutIn(method="card",phone="+22997111111")
    try:
        asyncio.run(main.retry_subscription_payment(created["id"],wrong,user))
        assert False,"Une relance avec un autre numéro doit être refusée"
    except HTTPException as error:
        assert error.status_code==422
    retried=asyncio.run(main.retry_subscription_payment(created["id"],request,user))
    assert retried["status"]=="PENDING" and retried["retry_required"] is False
    pending=main.pending_subscription_payment(user)
    assert pending["id"]==created["id"] and pending["retry_required"] is False
    assert fake.keys==[created["id"],created["id"]]
    with dbmod.connect() as db:
        payment=db.execute("SELECT status,provider_ref FROM payments WHERE id=?",(created["id"],)).fetchone()
    assert payment["status"]=="PENDING"
    assert payment["provider_ref"]=="provider-payment-1"


def test_checkout_does_not_claim_success_before_provider_verification(tmp_path,monkeypatch):
    user,user_id=_payment_db(tmp_path,monkeypatch)
    class FakeSasPay:
        async def create_payment(self,payload,key):
            return {"id":"provider-payment-2","status":"SUCCESS","checkout_url":"https://checkout.example/pay"}
        async def verify_payment(self,provider_id):
            return {"id":provider_id,"status":"PENDING"}
    monkeypatch.setattr(main,"saspay",FakeSasPay())
    created=asyncio.run(main.checkout(main.CheckoutIn(method="card",phone="+22997000000"),user))
    assert created["status"]=="PENDING"
    with dbmod.connect() as db:
        payment=db.execute("SELECT status FROM payments WHERE id=?",(created["id"],)).fetchone()
    assert payment["status"]=="PENDING"

def test_provider_timeout_and_idempotency_conflict_are_retryable():
    assert main.definitive_saspay_rejection("SASPAY_HTTP_400: invalid") is True
    for code in (408,409,425,429,500,502,503,504):
        assert main.definitive_saspay_rejection(f"SASPAY_HTTP_{code}: temporary") is False
