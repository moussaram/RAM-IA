/* Default: same-origin /api reverse proxy. For a separate API host, set apiBaseUrl to its HTTPS origin. For a backend mounted at the site root, explicitly set apiBaseUrl to "". */
window.RAMIA_SITE_CONFIG = Object.assign({ apiBaseUrl: "/api" }, window.RAMIA_SITE_CONFIG || {});
