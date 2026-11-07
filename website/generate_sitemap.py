#!/usr/bin/env python3
"""Create sitemap.xml once the real public site origin is configured."""
import os
from pathlib import Path
from urllib.parse import urlparse

origin = os.environ.get("RAMIA_SITE_ORIGIN", "").strip().rstrip("/")
parsed = urlparse(origin)
if parsed.scheme != "https" or not parsed.netloc:
    raise SystemExit("Set RAMIA_SITE_ORIGIN to the official HTTPS origin before generating sitemap.xml.")
routes = ["/", "/fonctionnalites/", "/telechargements/", "/tarifs/", "/blog/", "/a-propos/", "/documentation/", "/connexion/", "/inscription/", "/conditions/", "/confidentialite/", "/contact/"]
items = "\n".join(f"  <url><loc>{origin}{route}</loc></url>" for route in routes)
Path(__file__).resolve().parent.joinpath("sitemap.xml").write_text(f'<?xml version="1.0" encoding="UTF-8"?>\n<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9">\n{items}\n</urlset>\n', encoding="utf-8")
