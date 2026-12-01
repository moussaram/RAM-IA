FROM python:3.12-slim
ENV PYTHONDONTWRITEBYTECODE=1 PYTHONUNBUFFERED=1
WORKDIR /runner
COPY requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt && useradd --system --uid 10002 runner
COPY runner.py .
USER 10002:10002
EXPOSE 8090
CMD ["uvicorn","runner:app","--host","0.0.0.0","--port","8090","--workers","1"]
