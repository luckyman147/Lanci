# Build from the ai-service folder:  docker build -t lanci/ai-service:dev ai-service
FROM python:3.13-slim
ENV PYTHONUNBUFFERED=1 PYTHONDONTWRITEBYTECODE=1 PORT=8084
RUN groupadd --system lanci && useradd --system --gid lanci --no-create-home lanci
WORKDIR /srv
COPY requirements.txt ./
RUN pip install --no-cache-dir -r requirements.txt
COPY app app
# conversations live in a volume mounted here
RUN mkdir -p /data && chown lanci:lanci /data
USER lanci
ENV AI_DB_PATH=/data/ai.sqlite3
EXPOSE 8084
HEALTHCHECK --interval=30s --timeout=3s --start-period=10s --retries=3 \
  CMD ["python", "-c", "import urllib.request,os;urllib.request.urlopen('http://127.0.0.1:'+os.environ['PORT']+'/healthz')"]
CMD ["sh", "-c", "exec uvicorn app.main:app --host 0.0.0.0 --port ${PORT}"]
