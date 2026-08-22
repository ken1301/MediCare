FROM python:3.12-alpine3.24

WORKDIR /app

RUN addgroup -S medicare && adduser -S -D -H -G medicare medicare

COPY requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt

COPY . .

RUN chown -R medicare:medicare /app

USER medicare

EXPOSE 8000

# Keep readiness independent from the authenticated application routes.
HEALTHCHECK --interval=30s --timeout=5s --start-period=10s --retries=3 \
    CMD python -c "import socket; s=socket.create_connection(('127.0.0.1', 8000), 2); s.close()"

CMD ["uvicorn", "main:app", "--host", "0.0.0.0", "--port", "8000"]
