FROM python:3.12-slim

ENV PYTHONDONTWRITEBYTECODE=1 \
    PYTHONUNBUFFERED=1 \
    PORT=8000 \
    RAMIA_DATABASE_PATH=/data/ramia.sqlite3

WORKDIR /app

# Playwright's Node driver requires libatomic at startup.
RUN apt-get update \
    && apt-get install -y --no-install-recommends libatomic1 \
    && rm -rf /var/lib/apt/lists/*
# The Render build context is the repository root.
COPY backend/pyproject.toml backend/README.md ./
COPY backend/api/ramia ./api/ramia
COPY website ./website

ENV PYTHONPATH=/app/api
ENV PLAYWRIGHT_BROWSERS_PATH=/ms-playwright

RUN pip install --no-cache-dir . \
    && playwright install --with-deps chromium \
    && useradd --system --uid 10001 --create-home ramia \
    && mkdir -p /data \
    && chown -R ramia:ramia /app /data /ms-playwright

USER 10001:10001
VOLUME ["/data"]
EXPOSE 8000

CMD ["sh", "-c", "exec uvicorn ramia.main:app --host 0.0.0.0 --port ${PORT:-8000} --workers 1"]
