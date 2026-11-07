"""Server-side SasPay pay-in adapter; never import this module in Android."""
import asyncio
import json
import urllib.error
import urllib.request
from .config import settings

class SasPayError(RuntimeError):
    pass

class SasPayClient:
    def _request(self, method: str, path: str, payload: dict | None = None, idempotency_key: str | None = None):
        if not settings.saspay_api_key:
            raise SasPayError("SASPAY_NOT_CONFIGURED")
        if not settings.saspay_api_base_url.startswith("https://"):
            raise SasPayError("SASPAY_HTTPS_REQUIRED")
        body = json.dumps(payload, ensure_ascii=False).encode() if payload is not None else None
        headers = {"Authorization": f"Bearer {settings.saspay_api_key}", "Accept": "application/json"}
        if body is not None:
            headers["Content-Type"] = "application/json"
        if idempotency_key:
            headers["Idempotency-Key"] = idempotency_key
        request = urllib.request.Request(f"{settings.saspay_api_base_url}{path}", data=body, headers=headers, method=method)
        try:
            with urllib.request.urlopen(request, timeout=30) as response:
                result = json.loads(response.read())
        except urllib.error.HTTPError as exc:
            try:
                error = json.loads(exc.read())
                message = error.get("error", {}).get("message") or error.get("message") or "SasPay a refusé la requête"
            except Exception:
                message = "SasPay a refusé la requête"
            raise SasPayError(f"SASPAY_HTTP_{exc.code}: {message}") from exc
        except (urllib.error.URLError, TimeoutError, json.JSONDecodeError) as exc:
            raise SasPayError("SASPAY_UNAVAILABLE") from exc
        # Accept both SasPay's published direct payloads and the success/data envelope
        # documented for this account. A provider-level failure is never treated as paid.
        if isinstance(result, dict) and result.get("success") is False:
            error = result.get("error") or {}
            raise SasPayError(f"SASPAY_REJECTED: {error.get('message', 'requête refusée')}")
        if isinstance(result, dict) and result.get("success") is True:
            data = result.get("data")
            if not isinstance(data, (dict, list)):
                raise SasPayError("SASPAY_INVALID_RESPONSE")
            return data
        if not isinstance(result, (dict, list)):
            raise SasPayError("SASPAY_INVALID_RESPONSE")
        return result

    async def create_payment(self, payload: dict, idempotency_key: str):
        return await asyncio.to_thread(self._request, "POST", "/payments/softpay/", payload, idempotency_key)

    async def verify_payment(self, provider_payment_id: str):
        return await asyncio.to_thread(self._request, "GET", f"/payments/{provider_payment_id}/verify/")

    async def payment_catalog(self):
        countries, rates = await asyncio.gather(
            asyncio.to_thread(self._request, "GET", "/countries/"),
            asyncio.to_thread(self._request, "GET", "/pricing/my-rates/?page=1&page_size=100"),
        )
        rate_rows = rates if isinstance(rates, list) else rates.get("results", [])
        country_rows = countries if isinstance(countries, list) else countries.get("results", [])
        if not isinstance(country_rows, list) or not isinstance(rate_rows, list):
            raise SasPayError("SASPAY_INVALID_RESPONSE")
        # Merchant-specific payin availability is more accurate than a generic active network list.
        country_map = {str(c.get("iso_code", "")).upper(): c for c in country_rows if isinstance(c, dict)}
        grouped = {}
        for rate in rate_rows:
            if not isinstance(rate, dict):
                continue
            payin = rate.get("payin") or {}
            currency = str(rate.get("currency", "")).upper()
            iso = str(rate.get("country_code", "")).upper()
            code = str(rate.get("network_code", ""))
            if not payin.get("available") or not iso or not code or currency != "XOF":
                continue
            country = country_map.get(iso, {})
            grouped.setdefault(iso, {"code": iso, "name": country.get("name") or rate.get("country_name") or iso, "currency": currency, "operators": []})
            grouped[iso]["operators"].append({"code": code, "name": rate.get("network_name") or code})
        return sorted(grouped.values(), key=lambda c: c["name"])

    async def payment_network_available(self, country_code: str, network_code: str):
        return any(c["code"] == country_code and any(o["code"] == network_code for o in c["operators"]) for c in await self.payment_catalog())
