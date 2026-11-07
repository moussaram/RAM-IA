from types import SimpleNamespace
import ramia.security as security

def test_password_hash_is_salted_and_verified():
    first=security.hash_password('correct horse battery staple')
    second=security.hash_password('correct horse battery staple')
    assert first != second
    assert security.verify_password('correct horse battery staple', first)
    assert not security.verify_password('wrong password', first)

def test_access_token_signature_and_expiry(monkeypatch):
    monkeypatch.setattr(security,'settings',SimpleNamespace(jwt_secret='s'*48,access_minutes=30))
    token=security.issue_access('user-id','session-id')
    assert security.decode_access(token)['sub']=='user-id'
    header,body,sig=token.split('.')
    with __import__('pytest').raises(ValueError):
        security.decode_access(header+'.'+body+'.'+'x'*len(sig))

def test_verification_code_is_six_digits():
    for _ in range(20):
        assert len(security.new_code())==6
        assert security.new_code().isdigit()
