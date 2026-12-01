from html.parser import HTMLParser
from pathlib import Path
from urllib.parse import urlsplit

ROOT = Path(__file__).resolve().parents[1]
ROUTES = ["/", "/fonctionnalites/", "/telechargements/", "/tarifs/", "/blog/", "/a-propos/", "/documentation/", "/connexion/", "/inscription/", "/conditions/", "/confidentialite/", "/contact/"]


class Links(HTMLParser):
    def __init__(self):
        super().__init__(); self.links=[]; self.ids=set(); self.has_viewport=False
    def handle_starttag(self, tag, attrs):
        values=dict(attrs)
        if tag == "a" and values.get("href") is not None: self.links.append(values["href"])
        if values.get("id"): self.ids.add(values["id"])
        if tag == "meta" and values.get("name") == "viewport": self.has_viewport=True


def route_file(route):
    if route == "/": return ROOT / "index.html"
    if route.endswith(".html"): return ROOT / route.lstrip("/")
    return ROOT / route.strip("/") / "index.html"


def test_all_public_routes_have_real_pages():
    for route in ROUTES:
        assert route_file(route).is_file(), route
    assert (ROOT / "404.html").is_file()


def test_site_links_resolve_and_local_anchors_exist():
    for html in ROOT.rglob("*.html"):
        parser=Links(); parser.feed(html.read_text(encoding="utf-8"))
        assert parser.has_viewport, f"missing viewport in {html}"
        for link in parser.links:
            target=urlsplit(link)
            if target.scheme or target.netloc: continue
            # /api/* paths are backend routes, not static files inside website/.
            if target.path.startswith("/api/"): continue
            if target.path:
                destination=(ROOT / target.path.lstrip("/")) if target.path.startswith("/") else (html.parent / target.path).resolve()
                assert destination.exists() or ((destination / "index.html").exists()), f"broken link {link} in {html}"
            if target.fragment:
                destination=html if not target.path else ((ROOT / target.path.lstrip("/")) if target.path.startswith("/") else (html.parent / target.path).resolve())
                if destination.is_dir(): destination=destination / "index.html"
                if destination.is_file():
                    target_parser=Links(); target_parser.feed(destination.read_text(encoding="utf-8"))
                    assert target.fragment in target_parser.ids, f"broken anchor {link} in {html}"


def test_mobile_breakpoints_and_real_form_actions_exist():
    css=(ROOT / "landing/styles.css").read_text(encoding="utf-8") + (ROOT / "pages.css").read_text(encoding="utf-8")
    assert "@media(max-width:760px)" in css
    assert "@media(max-width:390px)" in css
    assert 'id="newsletter"' in (ROOT / "index.html").read_text(encoding="utf-8")
    assert 'id="register-form"' in (ROOT / "inscription/index.html").read_text(encoding="utf-8")
    assert 'id="login-form"' in (ROOT / "connexion/index.html").read_text(encoding="utf-8")
    assert "fetch(`${apiBase}/newsletter/subscribe`" in (ROOT / "landing/script.js").read_text(encoding="utf-8")

def test_feature_page_covers_major_capabilities_and_discloses_status():
    page=(ROOT / "fonctionnalites/index.html").read_text(encoding="utf-8")
    for heading in (
        "Assistant intelligent",
        "Interaction vocale",
        "Recherche Web intelligente",
        "Mémoire personnelle",
        "Historique des conversations",
        "Analyse d’images et vision",
        "Agent navigateur",
        "Contrôle des appareils",
        "Tâches multi-étapes",
        "Automatisations et rappels",
        "Compte et protection",
        "Abonnements et paiements",
        "Un même compte, plusieurs plateformes",
        "Confidentialité et contrôle utilisateur",
    ):
        assert heading in page, heading
    assert page.count('<article>') == 14
    assert "En développement" in page
    assert "configuration serveur" in page
