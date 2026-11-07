/* Set apiBaseUrl at deployment to the backend origin, or keep /api when the
   web host reverse-proxies /api/* to FastAPI on the same origin. */
window.RAMIA_SITE_CONFIG = Object.assign({ apiBaseUrl: "/api" }, window.RAMIA_SITE_CONFIG || {});
