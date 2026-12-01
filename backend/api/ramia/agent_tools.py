"""Central, account-scoped registry for safe server-side RAM IA tools.

Only tools explicitly registered here can execute on the API server. Device
capabilities remain proposals for the authenticated client to confirm.
"""
from __future__ import annotations

import json
import re
from typing import Any
from .agent_runtime import list_workspace, read_workspace_file, retrieve_skills_context, save_skill

MAX_TOOL_OUTPUT = 20_000
_SECRET_PATTERNS = (
    re.compile(r"\bsk-[A-Za-z0-9]{20,}\b"),
    re.compile(r"\bgh[pousr]_[A-Za-z0-9]{20,}\b"),
    re.compile(r"\bAKIA[0-9A-Z]{16}\b"),
    re.compile(r"-----BEGIN [A-Z ]*PRIVATE KEY-----"),
    re.compile(r"\beyJ[A-Za-z0-9_-]{20,}\.[A-Za-z0-9_-]{10,}\."),
)


def skill_write_requested(text: str) -> bool:
    """Allow persistent Skill creation only when the current user explicitly asks for it."""
    value = (text or "").strip().lower()
    if not value or re.match(r"^(comment|pourquoi|how|what|qu'est-ce|qu’est-ce)", value):
        return False
    action = r"\b(sauvegarde|sauver|enregistre|enregistrer|mémorise|memorise|crée|cree|save|remember|create)\b"
    target = r"\b(skill|skills|compétence|compétences|procédure|procedure|workflow|méthode|method)\b"
    return bool(re.search(action + r".{0,100}" + target, value) or re.search(target + r".{0,100}" + action, value))


def definitions(allow_skill_write: bool = False) -> list[dict]:
    """Return strict Responses API function schemas for server-side tools."""
    tools = [
        {
            "type": "function", "name": "workspace_list",
            "description": "Lister les fichiers et dossiers de l'espace de travail privé de l'utilisateur.",
            "strict": True,
            "parameters": {"type": "object", "properties": {
                "path": {"type": "string"}
            }, "required": ["path"], "additionalProperties": False},
        },
        {
            "type": "function", "name": "workspace_read",
            "description": "Lire un fichier texte de l'espace de travail privé, sans sortir de cet espace.",
            "strict": True,
            "parameters": {"type": "object", "properties": {
                "path": {"type": "string"}
            }, "required": ["path"], "additionalProperties": False},
        },
        {
            "type": "function", "name": "skills_search",
            "description": "Rechercher les procédures Skills sauvegardées par cet utilisateur pour la tâche actuelle.",
            "strict": True,
            "parameters": {"type": "object", "properties": {
                "query": {"type": "string"}
            }, "required": ["query"], "additionalProperties": False},
        },
    ]
    if allow_skill_write:
        tools.append({
            "type": "function", "name": "skills_save",
            "description": "Créer une compétence procédurale réutilisable uniquement parce que l'utilisateur vient explicitement de demander de sauvegarder/créer une Skill.",
            "strict": True,
            "parameters": {"type": "object", "properties": {
                "name": {"type": "string"},
                "description": {"type": "string"},
                "content": {"type": "string"}
            }, "required": ["name", "description", "content"], "additionalProperties": False},
        })
    return tools


def execute(name: str, arguments: Any, user_id: str, allow_skill_write: bool = False) -> dict:
    """Validate and execute one registered tool with account-scoped access."""
    if not isinstance(arguments, dict):
        return {"ok": False, "error": "Arguments d'outil invalides."}
    try:
        if name == "workspace_list":
            if set(arguments) != {"path"} or not isinstance(arguments["path"], str) or len(arguments["path"]) > 500:
                raise ValueError("Paramètres invalides.")
            result = {"entries": list_workspace(user_id, arguments["path"] or ".")}
        elif name == "workspace_read":
            if set(arguments) != {"path"} or not isinstance(arguments["path"], str) or not arguments["path"] or len(arguments["path"]) > 500:
                raise ValueError("Paramètres invalides.")
            result = {"content": read_workspace_file(user_id, arguments["path"])}
        elif name == "skills_search":
            if set(arguments) != {"query"} or not isinstance(arguments["query"], str) or not arguments["query"].strip() or len(arguments["query"]) > 2000:
                raise ValueError("Paramètres invalides.")
            result = {"skills": retrieve_skills_context(user_id, arguments["query"], max_chars=8000)}
        elif name == "skills_save":
            if not allow_skill_write:
                return {"ok": False, "error": "Création de Skill non autorisée sans demande explicite de l'utilisateur."}
            if set(arguments) != {"name", "description", "content"} or not all(isinstance(arguments[key], str) for key in arguments):
                raise ValueError("Paramètres invalides.")
            if any(pattern.search(arguments["content"]) for pattern in _SECRET_PATTERNS):
                raise ValueError("La compétence semble contenir un secret ou jeton ; retire-le avant de sauvegarder.")
            result = save_skill(user_id, arguments["name"], arguments["description"], arguments["content"], source="agent")
        else:
            return {"ok": False, "error": "Outil serveur inconnu ou non autorisé."}
        # Keep tool outputs bounded before they are sent back to the model.
        encoded = json.dumps(result, ensure_ascii=False)
        if len(encoded) > MAX_TOOL_OUTPUT:
            return {"ok": False, "error": "Résultat trop volumineux ; affinez la recherche."}
        return {"ok": True, "result": result}
    except (ValueError, FileNotFoundError, UnicodeDecodeError) as exc:
        return {"ok": False, "error": str(exc)[:500]}
