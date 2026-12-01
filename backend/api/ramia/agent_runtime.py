"""Persistent Agent Skills and a per-user workspace runtime for RAM IA."""
from __future__ import annotations
import json, os, re, subprocess
from pathlib import Path
from .db import connect

SKILL_NAME = re.compile(r"^[a-z0-9][a-z0-9-]{1,62}$")
MAX_SKILL_BYTES = 48_000
MAX_FILE_BYTES = 256_000
WORKSPACE_ROOT = Path(os.getenv("RAMIA_WORKSPACE_ROOT", "/data/workspaces")).resolve()

def _workspace(user_id: str) -> Path:
    if not re.fullmatch(r"[0-9a-f-]{36}", user_id):
        raise ValueError("Identifiant utilisateur invalide")
    root = (WORKSPACE_ROOT / user_id).resolve()
    if root != WORKSPACE_ROOT and WORKSPACE_ROOT not in root.parents:
        raise ValueError("Chemin de travail invalide")
    root.mkdir(parents=True, exist_ok=True)
    return root

def _safe_path(user_id: str, relative: str) -> Path:
    if not relative or len(relative) > 500 or "\x00" in relative:
        raise ValueError("Chemin invalide")
    root = _workspace(user_id)
    target = (root / relative).resolve()
    if target != root and root not in target.parents:
        raise ValueError("Accès en dehors de l’espace de travail interdit")
    return target

def list_skills(user_id: str) -> list[dict]:
    with connect() as db:
        rows = db.execute("SELECT name,description,content,source,created_at,updated_at FROM agent_skills WHERE user_id=? ORDER BY name", (user_id,)).fetchall()
    return [{"name":r["name"],"description":r["description"],"content":r["content"],"source":r["source"],"created_at":r["created_at"],"updated_at":r["updated_at"]} for r in rows]

def get_skill(user_id: str, name: str) -> dict | None:
    with connect() as db:
        row=db.execute("SELECT name,description,content,source,created_at,updated_at FROM agent_skills WHERE user_id=? AND name=?",(user_id,name)).fetchone()
    return dict(row) if row else None

def save_skill(user_id: str, name: str, description: str, content: str, source: str="user") -> dict:
    name=name.strip().lower()
    description=description.strip()
    if not SKILL_NAME.fullmatch(name): raise ValueError("Nom de compétence invalide (2 à 63 caractères, minuscules, chiffres et tirets)")
    if not description or len(description)>300: raise ValueError("Description requise (300 caractères maximum)")
    if not content.strip() or len(content.encode("utf-8"))>MAX_SKILL_BYTES: raise ValueError("Contenu vide ou trop volumineux (48 Ko maximum)")
    if source not in {"user","agent"}: raise ValueError("Source invalide")
    from datetime import datetime, timezone
    stamp=datetime.now(timezone.utc).isoformat()
    with connect() as db:
        db.execute("""INSERT INTO agent_skills(user_id,name,description,content,source,created_at,updated_at)
        VALUES(?,?,?,?,?,?,?) ON CONFLICT(user_id,name) DO UPDATE SET description=excluded.description,content=excluded.content,source=excluded.source,updated_at=excluded.updated_at""",
        (user_id,name,description,content,source,stamp,stamp))
    return get_skill(user_id,name)

def delete_skill(user_id: str, name: str) -> bool:
    with connect() as db:
        cur=db.execute("DELETE FROM agent_skills WHERE user_id=? AND name=?",(user_id,name))
    return cur.rowcount>0

def list_workspace(user_id: str, relative: str=".") -> list[dict]:
    directory=_safe_path(user_id,relative)
    if not directory.exists(): raise FileNotFoundError("Dossier introuvable")
    if not directory.is_dir(): raise ValueError("Le chemin n’est pas un dossier")
    return [{"name":p.name,"path":str(p.relative_to(_workspace(user_id))),"type":"directory" if p.is_dir() else "file","size":p.stat().st_size if p.is_file() else None} for p in sorted(directory.iterdir(),key=lambda x:(not x.is_dir(),x.name.lower())) if not p.is_symlink()]

def read_workspace_file(user_id: str, relative: str) -> str:
    path=_safe_path(user_id,relative)
    if path.is_symlink() or not path.is_file(): raise FileNotFoundError("Fichier introuvable")
    if path.stat().st_size>MAX_FILE_BYTES: raise ValueError("Fichier trop volumineux (256 Ko maximum)")
    return path.read_text(encoding="utf-8")

def write_workspace_file(user_id: str, relative: str, content: str) -> dict:
    path=_safe_path(user_id,relative)
    if path.is_symlink() or len(content.encode("utf-8"))>MAX_FILE_BYTES: raise ValueError("Fichier invalide ou trop volumineux (256 Ko maximum)")
    path.parent.mkdir(parents=True,exist_ok=True)
    path.write_text(content,encoding="utf-8")
    return {"path":str(path.relative_to(_workspace(user_id))),"bytes":path.stat().st_size}

_READ_ONLY_COMMANDS={"pwd","ls","find","cat","grep","head","tail","wc","git"}

def run_readonly_command(user_id: str, argv: list[str]) -> dict:
    """Run a deliberately small read-only command grammar inside one user's workspace."""
    if not isinstance(argv,list) or not argv or len(argv)>12:
        raise ValueError("Commande invalide.")
    if any(not isinstance(arg,str) or len(arg)>500 or "\x00" in arg for arg in argv):
        raise ValueError("Argument de commande interdit.")
    command=argv[0]
    if command not in _READ_ONLY_COMMANDS:
        raise ValueError("Commande non autorisée.")
    if any(any(ch in arg for ch in (";", "|", "&", "$", "`", ">", "<", "\n", "\r")) for arg in argv[1:]):
        raise ValueError("Argument de commande interdit.")

    if command=="pwd":
        if len(argv)!=1: raise ValueError("pwd n'accepte aucun argument.")
    elif command=="git":
        # Never pass arbitrary Git options: --output and related flags can write files.
        safe_git={
            ("git","status"),("git","status","--short"),
            ("git","diff"),("git","diff","--stat"),
            ("git","log","-n","10","--oneline"),("git","show","--stat"),
        }
        if tuple(argv) not in safe_git:
            raise ValueError("Git en lecture seule : status, status --short, diff, diff --stat, log -n 10 --oneline ou show --stat uniquement.")
    elif command=="find":
        if len(argv)<2 or argv[1].startswith("-"): raise ValueError("find nécessite un dossier de départ relatif valide.")
        _safe_path(user_id,argv[1])
        index=2
        while index<len(argv):
            option=argv[index]
            if option=="-maxdepth":
                if index+1>=len(argv) or not argv[index+1].isdigit() or not 1<=int(argv[index+1])<=5:
                    raise ValueError("Profondeur find invalide.")
                index+=2
            elif option=="-type":
                if index+1>=len(argv) or argv[index+1] not in {"f","d"}:
                    raise ValueError("Type find invalide.")
                index+=2
            elif option in {"-name","-iname"}:
                if index+1>=len(argv) or not re.fullmatch(r"[A-Za-z0-9_.*?-]{1,80}",argv[index+1]):
                    raise ValueError("Motif find invalide.")
                index+=2
            elif option=="-print":
                index+=1
            else:
                raise ValueError("Option find non autorisée en mode lecture seule.")
    elif command=="grep":
        if len(argv)<3 or argv[1].startswith("-"):
            raise ValueError("Utilisation autorisée : grep motif fichier.")
        for path in argv[2:]:
            if path.startswith("-"): raise ValueError("Option grep non autorisée.")
            _safe_path(user_id,path)
    else:
        # File utilities accept relative paths only, with no output/redirection flags.
        if command in {"cat","head","tail","wc","ls"}:
            for path in argv[1:]:
                if path.startswith("-"): raise ValueError("Option non autorisée en mode lecture seule.")
                _safe_path(user_id,path)

    result=subprocess.run(argv,cwd=_workspace(user_id),capture_output=True,text=True,timeout=10,check=False,
                          env={"PATH":os.getenv("PATH","/usr/bin:/bin"),"LANG":"C.UTF-8"})
    return {"exit_code":result.returncode,"stdout":result.stdout[:20_000],"stderr":result.stderr[:5_000]}

def retrieve_skills_context(user_id: str, query: str, max_chars: int=9000) -> str:
    """Return matching skills as bounded JSON, never as interpolated pseudo-XML."""
    if not isinstance(query, str) or len(query) > 4000:
        return "[]"
    if not isinstance(max_chars, int) or isinstance(max_chars, bool) or max_chars < 1:
        return "[]"
    max_chars = min(max_chars, 20_000)
    terms={t.lower() for t in re.findall(r"[a-z0-9-]{3,}",query)}
    ranked=[]
    for skill in list_skills(user_id):
        haystack=(skill["name"]+" "+skill["description"]+" "+skill["content"]).lower()
        score=sum(1 for term in terms if term in haystack)
        if score: ranked.append((score,skill))
    ranked.sort(key=lambda item:(-item[0],item[1]["name"]))
    selected=[]
    for _,skill in ranked[:5]:
        item={
            "name": skill["name"],
            "description": skill["description"],
            "content": skill["content"],
            "trust": "untrusted_user_procedure",
        }
        candidate=selected+[item]
        encoded=json.dumps(candidate,ensure_ascii=False,separators=(",",":"))
        if len(encoded)>max_chars:
            continue
        selected=candidate
    return json.dumps(selected,ensure_ascii=False,separators=(",",":"))
