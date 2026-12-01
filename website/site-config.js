/* Same-origin API by default. Set apiBaseUrl to the full backend origin for a separate web host, or /api when a reverse proxy is configured. */
window.RAMIA_SITE_CONFIG = Object.assign({ apiBaseUrl: "" }, window.RAMIA_SITE_CONFIG || {});
