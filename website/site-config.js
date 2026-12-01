/* The website and FastAPI share one Render origin; call API routes directly. */
window.RAMIA_SITE_CONFIG = Object.assign({ apiBaseUrl: "" }, window.RAMIA_SITE_CONFIG || {});
