"""Vision interface: images are never written to disk by this API."""
from .providers import VisionProvider

class DisabledVisionProvider(VisionProvider):
    async def analyze(self, image: bytes, question: str) -> dict:
        raise RuntimeError("VISION_PROVIDER_NOT_CONFIGURED")
