"""Central, account-scoped registry for safe server-side RAM IA tools.

Only tools explicitly registered here can execute on the API server. Device
capabilities remain proposals for the authenticated client to confirm.
"""
from __future__ import annotations

from typing import Any
from .agent_runtime import list_workspace, read_workspace_file, retrieve_skills_context

MAX_TOOL_OUTPUT = 20_000


def definitions() -> list[dict]:
    """Return strict Responses API function schemas for server-side tools."""
    return [
        {
            "type": "function", "name": "workspace_list",
            "description": "Lister les fichiers et dossiers de l'espace de travail privé de l'utilisateur.",
            "strict": True,
            "parameters": {"type": "object", "properties": {
                "path": {"type": "string", "maxLength": 500}
            }, "required": ["path"], "additionalProperties": False},
        },
        {
            "type": "function", "name": "workspace_read",
            "description": "Lire un fichier texte de l'espace de travail privé, sans sortir de cet espace.",
            "strict": True,
            "parameters": {"type": "object", "properties": {
                "path": {"type": "string", "minLength": 1, "maxLength": 500}
            }, "required": ["path"], "additionalProperties": False},
        },
        {
            "type": "function", "name": "skills_search",
            "description": "Rechercher les procédures Skills sauvegardées par cet utilisateur pour la tâche actuelle.",
            "strict": True,
            "parameters": {"type": "object", "properties": {
                "query": {"type": "string", "minLength": 1, "maxLength": 2000}
            }, "required": ["query"], "additionalProperties": False},
        },
    ]


def execute(name: str, arguments: Any, user_id: str) -> dict:
    """Validate and execute one registered, read-only server tool."""
    if not isinstance(arguments, dict):
        return {"ok": False, "error": "Arguments d'outil invalides."}
    try:
        if name == "workspace_list":
            if set(arguments) != {"path"} or not isinstance(arguments["path"], str):
                raise ValueError("Paramètres invalides.")
            result = {"entries": list_workspace(user_id, arguments["path"] or ".")}
        elif name == "workspace_read":
            if set(arguments) != {"path"} or not isinstance(arguments["path"], str):
                raise ValueError("Paramètres invalides.")
            result = {"content": read_workspace_file(user_id, arguments["path"])}
        elif name == "skills_search":
            if set(arguments) != {"query"} or not isinstance(arguments["query"], str):
                raise ValueError("Paramètres invalides.")
            result = {"skills": retrieve_skills_context(user_id, arguments["query"], max_chars=8000)}
        else:
            return {"ok": False, "error": "Outil serveur inconnu ou non autorisé."}
        # Keep tool outputs bounded before they are sent back to the model.
        encoded = __import__("json").dumps(result, ensure_ascii=False)
        if len(encoded) > MAX_TOOL_OUTPUT:
            return {"ok": False, "error": "Résultat trop volumineux ; affinez la recherche."}
        return {"ok": True, "result": result}
    except (ValueError, FileNotFoundError, UnicodeDecodeError) as exc:
        return {"ok": False, "error": str(exc)[:500]}
