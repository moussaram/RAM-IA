"""SQLite-backed memory retrieval with FTS5 cross-session recall and safe fallback."""
import re
import unicodedata
import sqlite3
from .db import connect

_STOP = {"avec", "dans", "pour", "quoi", "comment", "quand", "quel", "quelle", "sont", "être", "avoir", "this", "that", "what", "when", "where", "from", "your", "about"}


def _tokens(value: str) -> set[str]:
    plain = unicodedata.normalize("NFKD", value.lower())
    plain = "".join(ch for ch in plain if not unicodedata.combining(ch))
    return {w for w in re.findall(r"[a-z0-9]{2,}", plain) if w not in _STOP}


def _fts_prior(db, user_id: str, conversation_id: str | None, terms: set[str]) -> list:
    """Search only the authenticated user's earlier conversations using FTS5."""
    if not terms:
        return []
    query = " OR ".join('"' + term.replace('"', '""') + '"' for term in sorted(terms)[:12])
    try:
        return list(db.execute(
            """SELECT m.conversation_id,m.content,
                      (SELECT a.content FROM messages a
                       WHERE a.conversation_id=m.conversation_id AND a.role='assistant'
                         AND a.rowid>m.rowid ORDER BY a.rowid LIMIT 1) AS answer,
                      bm25(messages_fts) AS relevance
               FROM messages_fts
               JOIN messages m ON m.rowid=messages_fts.rowid
               JOIN conversations c ON c.id=m.conversation_id
               WHERE messages_fts MATCH ? AND c.user_id=? AND m.role='user'
                 AND (? IS NULL OR m.conversation_id<>?)
               ORDER BY relevance LIMIT 12""",
            (query, user_id, conversation_id, conversation_id),
        ))
    except sqlite3.OperationalError:
        # FTS5 may be disabled in custom SQLite builds or the index may be
        # unavailable during an upgrade; the bounded lexical path remains safe.
        return []


def retrieve_context(user_id: str, query: str, conversation_id: str | None = None, limit: int = 8, max_chars: int = 5000) -> str:
    """Retrieve curated knowledge, explicit user memories, and prior sessions."""
    terms = _tokens(query)
    with connect() as db:
        docs = list(db.execute("SELECT title,content,category FROM knowledge_documents"))
        memories = list(db.execute(
            "SELECT content,category FROM memories WHERE user_id=? ORDER BY updated_at DESC LIMIT 200",
            (user_id,),
        ))
        prior = _fts_prior(db, user_id, conversation_id, terms)
        if not prior and terms:
            # Bounded fallback for SQLite installations without FTS5.
            prior = list(db.execute(
                """SELECT m.conversation_id,m.content,
                          (SELECT a.content FROM messages a WHERE a.conversation_id=m.conversation_id
                           AND a.role='assistant' AND a.rowid>m.rowid ORDER BY a.rowid LIMIT 1) AS answer,
                          0 AS relevance
                   FROM messages m JOIN conversations c ON c.id=m.conversation_id
                   WHERE c.user_id=? AND m.role='user'
                     AND (? IS NULL OR m.conversation_id<>?)
                   ORDER BY m.rowid DESC LIMIT 300""",
                (user_id, conversation_id, conversation_id),
            ))

    scored = []
    for row in docs + memories:
        content = row["content"]
        title = row["title"] if "title" in row.keys() else row["category"]
        overlap = len(terms & _tokens(title + " " + content)) if terms else 0
        if row["category"] == "identity":
            overlap += 1
        if overlap:
            scored.append((float(overlap), title, content))

    for row in prior:
        question = row["content"] or ""
        answer = row["answer"] or ""
        overlap = len(terms & _tokens(question)) if terms else 0
        if not overlap and row["relevance"] == 0:
            continue
        # FTS5's BM25 score is lower for stronger matches; convert it to a
        # positive ranking score while retaining lexical scoring as fallback.
        relevance = row["relevance"]
        score = float(overlap) if relevance == 0 else 100.0 / (1.0 + abs(float(relevance)))
        scored.append((score, "Conversation antérieure",
                       f"Question: {question[:900]}\nRéponse RAM: {answer[:1200]}"))

    scored.sort(key=lambda item: item[0], reverse=True)
    chunks = []
    used = 0
    for _, title, content in scored[:limit]:
        chunk = f"[{title}] {content.strip()}"
        if used + len(chunk) > max_chars:
            continue
        chunks.append(chunk)
        used += len(chunk)
    return "\n".join(chunks)
