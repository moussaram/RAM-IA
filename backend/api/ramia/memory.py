"""Small SQLite-backed retrieval for RAM identity, curated knowledge, and user memories."""
import re
import unicodedata
from .db import connect

_STOP = {"avec", "dans", "pour", "quoi", "comment", "quand", "quel", "quelle", "sont", "être", "avoir", "this", "that", "what", "when", "where", "from", "your", "about"}
def _tokens(value: str) -> set[str]:
    plain = unicodedata.normalize("NFKD", value.lower())
    plain = "".join(ch for ch in plain if not unicodedata.combining(ch))
    return {w for w in re.findall(r"[a-z0-9]{2,}", plain) if w not in _STOP}
def retrieve_context(user_id: str, query: str, conversation_id: str | None = None, limit: int = 8, max_chars: int = 5000) -> str:
    """Retrieve relevant curated knowledge and only this account's explicitly saved memories."""
    terms = _tokens(query)
    with connect() as db:
        docs = list(db.execute("SELECT title,content,category FROM knowledge_documents"))
        memories = list(db.execute("SELECT content,category FROM memories WHERE user_id=? ORDER BY updated_at DESC LIMIT 200", (user_id,)))
        prior = list(db.execute("SELECT m.conversation_id,m.content,(SELECT a.content FROM messages a WHERE a.conversation_id=m.conversation_id AND a.role='assistant' AND a.rowid>m.rowid ORDER BY a.rowid LIMIT 1) AS answer FROM messages m JOIN conversations c ON c.id=m.conversation_id WHERE c.user_id=? AND m.role='user' AND (? IS NULL OR m.conversation_id<>?) ORDER BY m.rowid DESC LIMIT 300", (user_id, conversation_id, conversation_id)))
    scored = []
    for row in docs + memories:
        content = row["content"]
        overlap = len(terms & _tokens((row["title"] if "title" in row.keys() else "") + " " + content)) if terms else 0
        if row["category"] == "identity":
            overlap += 1
        if overlap:
            scored.append((overlap, row["title"] if "title" in row.keys() else row["category"], content))
    for row in prior:
        question = row["content"] or ""
        answer = row["answer"] or ""
        overlap = len(terms & _tokens(question)) if terms else 0
        if overlap:
            scored.append((overlap, "Conversation antérieure", f"Question: {question[:900]}\nRéponse RAM: {answer[:1200]}"))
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
