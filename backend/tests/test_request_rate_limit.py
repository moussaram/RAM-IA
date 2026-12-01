import pytest
from fastapi import HTTPException
from types import SimpleNamespace
import ramia.db as dbmod
import ramia.main as main
import ramia.security as security


def test_request_rate_limit_counts_successful_and_failed_requests(tmp_path,monkeypatch):
    monkeypatch.setattr(dbmod,"settings",SimpleNamespace(database_path=str(tmp_path/"limits.sqlite3")))
    dbmod.initialize()
    monkeypatch.setattr(security,"settings",SimpleNamespace(jwt_secret="test-secret-with-more-than-thirty-two-characters"))
    main.check_request_limit("url_validation","user-1",2,300)
    main.check_request_limit("url_validation","user-1",2,300)
    with pytest.raises(HTTPException) as error:
        main.check_request_limit("url_validation","user-1",2,300)
    assert error.value.status_code==429
