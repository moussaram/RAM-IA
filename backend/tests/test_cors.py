import ramia.main as main


def test_configured_cors_supports_client_crud_methods():
    cors = next(m for m in main.app.user_middleware if m.cls.__name__ == "CORSMiddleware")
    methods = set(cors.options["allow_methods"])
    assert {"GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"} <= methods
