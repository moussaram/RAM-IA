import os, tempfile, unittest
from pathlib import Path
from types import SimpleNamespace
import ramia.security as security
import ramia.db as db

class CoreTests(unittest.TestCase):
    def test_scrypt_password_hash(self):
        encoded=security.hash_password('correct horse battery staple')
        self.assertTrue(security.verify_password('correct horse battery staple',encoded))
        self.assertFalse(security.verify_password('incorrect',encoded))
        self.assertNotEqual(encoded,security.hash_password('correct horse battery staple'))
    def test_signed_access_token(self):
        old=security.settings
        security.settings=SimpleNamespace(jwt_secret='k'*48,access_minutes=30)
        try:
            token=security.issue_access('user','session')
            self.assertEqual(security.decode_access(token)['sub'],'user')
            header,body,_=token.split('.')
            with self.assertRaises(ValueError): security.decode_access(header+'.'+body+'.invalid')
        finally: security.settings=old
    def test_schema_creates_required_tables(self):
        old=db.settings
        with tempfile.TemporaryDirectory() as folder:
            db.settings=SimpleNamespace(database_path=str(Path(folder)/'ram.sqlite3'))
            try:
                db.initialize()
                with db.connect() as conn:
                    tables={x['name'] for x in conn.execute("SELECT name FROM sqlite_master WHERE type='table'")}
                self.assertTrue({'users','sessions','subscriptions','payments','payment_events','usage_quotas','conversations','messages','memories','agent_tasks','action_logs','auth_attempts'} <= tables)
            finally: db.settings=old

if __name__=='__main__': unittest.main()
