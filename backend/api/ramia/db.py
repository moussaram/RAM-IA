import sqlite3
from contextlib import contextmanager
from .config import settings

SCHEMA = """
PRAGMA foreign_keys=ON;
CREATE TABLE IF NOT EXISTS users(id TEXT PRIMARY KEY, name TEXT NOT NULL, username TEXT NOT NULL UNIQUE COLLATE NOCASE, email TEXT NOT NULL UNIQUE COLLATE NOCASE, password_hash TEXT NOT NULL, account_status TEXT NOT NULL, created_at TEXT NOT NULL);
CREATE TABLE IF NOT EXISTS verifications(id TEXT PRIMARY KEY, user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE, code_hash TEXT NOT NULL, expires_at INTEGER NOT NULL, verified_at INTEGER);
CREATE TABLE IF NOT EXISTS password_resets(id TEXT PRIMARY KEY, user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE, code_hash TEXT NOT NULL, expires_at INTEGER NOT NULL, used_at INTEGER, created_at INTEGER NOT NULL);
CREATE INDEX IF NOT EXISTS idx_password_resets_user ON password_resets(user_id,created_at DESC);
CREATE TABLE IF NOT EXISTS sessions(id TEXT PRIMARY KEY, user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE, refresh_hash TEXT NOT NULL, device_id TEXT, created_at TEXT NOT NULL, expires_at INTEGER NOT NULL, revoked_at INTEGER);
CREATE TABLE IF NOT EXISTS subscriptions(id TEXT PRIMARY KEY, user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE, plan TEXT NOT NULL, status TEXT NOT NULL, started_at TEXT, current_period_end TEXT);
CREATE TABLE IF NOT EXISTS payments(id TEXT PRIMARY KEY, user_id TEXT NOT NULL REFERENCES users(id), subscription_id TEXT REFERENCES subscriptions(id), amount INTEGER NOT NULL, currency TEXT NOT NULL, method TEXT NOT NULL, status TEXT NOT NULL, provider_ref TEXT, checkout_url TEXT, created_at TEXT, updated_at TEXT, country_code TEXT, network TEXT, phone_hash TEXT);
CREATE TABLE IF NOT EXISTS payment_events(id TEXT PRIMARY KEY, payment_id TEXT REFERENCES payments(id), event_type TEXT NOT NULL, payload_raw TEXT NOT NULL, received_at TEXT NOT NULL, processed_at TEXT);
CREATE TABLE IF NOT EXISTS usage_quotas(user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE, period TEXT NOT NULL, messages_used INTEGER NOT NULL DEFAULT 0, messages_limit INTEGER NOT NULL, updated_at TEXT NOT NULL, PRIMARY KEY(user_id,period));
CREATE TABLE IF NOT EXISTS conversations(id TEXT PRIMARY KEY, user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE, title TEXT NOT NULL, created_at TEXT NOT NULL, updated_at TEXT NOT NULL);
CREATE TABLE IF NOT EXISTS messages(id TEXT PRIMARY KEY, conversation_id TEXT NOT NULL REFERENCES conversations(id) ON DELETE CASCADE, role TEXT NOT NULL, content TEXT NOT NULL, created_at TEXT NOT NULL);
CREATE TABLE IF NOT EXISTS memories(id TEXT PRIMARY KEY, user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE, content TEXT NOT NULL, category TEXT NOT NULL, created_at TEXT NOT NULL, updated_at TEXT NOT NULL);
CREATE TABLE IF NOT EXISTS knowledge_documents(id TEXT PRIMARY KEY, title TEXT NOT NULL, content TEXT NOT NULL, category TEXT NOT NULL, updated_at TEXT NOT NULL);
CREATE TABLE IF NOT EXISTS agent_tasks(id TEXT PRIMARY KEY, user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE, intent TEXT NOT NULL, plan_json TEXT NOT NULL, status TEXT NOT NULL, risk_level TEXT NOT NULL, created_at TEXT NOT NULL, completed_at TEXT);
CREATE TABLE IF NOT EXISTS action_logs(id TEXT PRIMARY KEY, agent_task_id TEXT NOT NULL REFERENCES agent_tasks(id) ON DELETE CASCADE, action_type TEXT NOT NULL, mechanism TEXT NOT NULL, status TEXT NOT NULL, detail TEXT, created_at TEXT NOT NULL);
CREATE TABLE IF NOT EXISTS agent_skills(user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE, name TEXT NOT NULL, description TEXT NOT NULL, content TEXT NOT NULL, source TEXT NOT NULL DEFAULT 'user', created_at TEXT NOT NULL, updated_at TEXT NOT NULL, PRIMARY KEY(user_id,name));
CREATE TABLE IF NOT EXISTS automations(id TEXT PRIMARY KEY, user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE, name TEXT NOT NULL, status TEXT NOT NULL, trigger_json TEXT NOT NULL, conditions_json TEXT NOT NULL, actions_json TEXT NOT NULL, requires_confirmation INTEGER NOT NULL DEFAULT 0, failure_policy TEXT NOT NULL DEFAULT 'STOP', created_at TEXT NOT NULL, last_run TEXT, next_run TEXT, last_result TEXT, run_count INTEGER NOT NULL DEFAULT 0, is_running INTEGER NOT NULL DEFAULT 0);
CREATE TABLE IF NOT EXISTS automation_runs(id TEXT PRIMARY KEY, automation_id TEXT NOT NULL REFERENCES automations(id) ON DELETE CASCADE, started_at TEXT NOT NULL, ended_at TEXT, status TEXT NOT NULL, steps_json TEXT NOT NULL, error TEXT, result_summary TEXT);
CREATE TABLE IF NOT EXISTS agent_notifications(id TEXT PRIMARY KEY, user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE, automation_id TEXT REFERENCES automations(id) ON DELETE SET NULL, title TEXT NOT NULL, body TEXT NOT NULL, created_at TEXT NOT NULL, delivered_at TEXT);
CREATE TABLE IF NOT EXISTS telegram_pairings(code_hash TEXT PRIMARY KEY, user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE, expires_at INTEGER NOT NULL);
CREATE TABLE IF NOT EXISTS telegram_links(user_id TEXT PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE, chat_id TEXT NOT NULL UNIQUE, linked_at TEXT NOT NULL);
CREATE TABLE IF NOT EXISTS user_mcp_tools(user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE, tool_name TEXT NOT NULL, enabled_at TEXT NOT NULL, PRIMARY KEY(user_id,tool_name));
CREATE INDEX IF NOT EXISTS idx_agent_notifications_user ON agent_notifications(user_id,delivered_at,created_at DESC);
CREATE TABLE IF NOT EXISTS auth_attempts(id TEXT PRIMARY KEY, subject_hash TEXT NOT NULL, action TEXT NOT NULL, succeeded INTEGER NOT NULL, attempted_at INTEGER NOT NULL);\nCREATE TABLE IF NOT EXISTS oauth_accounts(provider TEXT NOT NULL, provider_subject TEXT NOT NULL, user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE, created_at TEXT NOT NULL, PRIMARY KEY(provider,provider_subject), UNIQUE(provider,user_id));\nCREATE TABLE IF NOT EXISTS oauth_login_codes(code_hash TEXT PRIMARY KEY, user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE, expires_at INTEGER NOT NULL, used_at INTEGER);
CREATE TABLE IF NOT EXISTS newsletter_subscribers(email TEXT PRIMARY KEY COLLATE NOCASE, confirmation_hash TEXT, confirmation_expires_at INTEGER, unsubscribe_hash TEXT, subscribed_at TEXT, verified_at TEXT);
CREATE INDEX IF NOT EXISTS idx_conversations_user ON conversations(user_id, updated_at DESC);
CREATE INDEX IF NOT EXISTS idx_messages_conversation ON messages(conversation_id, created_at);
CREATE INDEX IF NOT EXISTS idx_tasks_user ON agent_tasks(user_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_automations_user ON automations(user_id,created_at DESC);
CREATE INDEX IF NOT EXISTS idx_automations_due ON automations(status,next_run);
CREATE INDEX IF NOT EXISTS idx_automation_runs_recent ON automation_runs(automation_id,started_at DESC);
CREATE UNIQUE INDEX IF NOT EXISTS idx_payment_events_once ON payment_events(payment_id,event_type) WHERE payment_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_auth_attempts_lookup ON auth_attempts(subject_hash, action, attempted_at);
"""

class ClosingConnection(sqlite3.Connection):
    """A sqlite3 context manager that also closes the handle on exit.

    sqlite3.Connection.__exit__ commits/rolls back but does not close the
    connection. API code consistently uses a with-block; closing here
    prevents one leaked file descriptor/connection per request.
    """
    def __exit__(self, exc_type, exc_value, traceback):
        try:
            return super().__exit__(exc_type, exc_value, traceback)
        finally:
            self.close()


def connect():
    db = sqlite3.connect(settings.database_path, timeout=10, isolation_level=None, factory=ClosingConnection)
    db.row_factory = sqlite3.Row
    db.execute("PRAGMA foreign_keys=ON")
    db.execute("PRAGMA journal_mode=WAL")
    return db

def initialize():
    with connect() as db:
        db.executescript(SCHEMA)
        # Optional FTS5 index for cross-session recall. Keep a lexical fallback
        # on SQLite builds compiled without FTS5.
        try:
            has_fts = db.execute("SELECT 1 FROM sqlite_master WHERE type='table' AND name='messages_fts'").fetchone()
            db.execute("CREATE VIRTUAL TABLE IF NOT EXISTS messages_fts USING fts5(content, content='messages', content_rowid='rowid')")
            db.executescript("""
                CREATE TRIGGER IF NOT EXISTS messages_fts_ai AFTER INSERT ON messages BEGIN
                    INSERT INTO messages_fts(rowid, content) VALUES (new.rowid, new.content);
                END;
                CREATE TRIGGER IF NOT EXISTS messages_fts_ad AFTER DELETE ON messages BEGIN
                    INSERT INTO messages_fts(messages_fts, rowid, content) VALUES ('delete', old.rowid, old.content);
                END;
                CREATE TRIGGER IF NOT EXISTS messages_fts_au AFTER UPDATE ON messages BEGIN
                    INSERT INTO messages_fts(messages_fts, rowid, content) VALUES ('delete', old.rowid, old.content);
                    INSERT INTO messages_fts(rowid, content) VALUES (new.rowid, new.content);
                END;
            """)
            if not has_fts:
                db.execute("INSERT INTO messages_fts(messages_fts) VALUES ('rebuild')")
        except sqlite3.OperationalError:
            pass
        # Additive migration for installations created before SasPay checkout support.
        payment_columns = {row["name"] for row in db.execute("PRAGMA table_info(payments)")}
        for name, sql_type in (("checkout_url", "TEXT"), ("created_at", "TEXT"), ("updated_at", "TEXT"), ("country_code", "TEXT"), ("network", "TEXT"), ("phone_hash", "TEXT")):
            if name not in payment_columns:
                db.execute(f"ALTER TABLE payments ADD COLUMN {name} {sql_type}")
        db.execute("CREATE INDEX IF NOT EXISTS idx_payments_user_status ON payments(user_id,status,created_at DESC)")
        from datetime import datetime, timezone
        stamp = datetime.now(timezone.utc).isoformat()
        documents = [
            ("ram-identity", "Identité de RAM IA", "RAM IA est l’assistante personnelle intelligente développée par Moussa Ram. Elle se présente toujours comme RAM IA, une assistante indépendante, et ne se présente jamais comme ChatGPT ou comme un assistant générique d’OpenAI. Son cerveau peut utiliser les modèles et API OpenAI, qui sont des fournisseurs techniques. RAM parle naturellement, répond directement, garde le contexte et distingue les faits connus des suppositions. Elle accomplit les demandes autorisées avec les outils disponibles, explique clairement une limite réelle et demande confirmation avant toute action qui l’exige.", "identity"),
            ("moussa-afrixa", "Moussa Ram et Afrixa", "Moussa Ram est développeur béninois et PDG d’Afrixa. Ce profil a été fourni par le propriétaire du projet RAM IA. Ne pas inventer de détails biographiques ou d’informations sur Afrixa qui ne figurent pas dans la mémoire, les documents ou des sources vérifiées.", "people"),
        ]
        db.executemany("INSERT INTO knowledge_documents(id,title,content,category,updated_at) VALUES(?,?,?,?,?) ON CONFLICT(id) DO UPDATE SET title=excluded.title,content=excluded.content,category=excluded.category,updated_at=excluded.updated_at", [(i, t, c, k, stamp) for i, t, c, k in documents])
