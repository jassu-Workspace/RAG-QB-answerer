# Deployment

## Docker Deployment

### Dockerfile (Unified Backend & Stitch Console)
```dockerfile
FROM eclipse-temurin:21-jdk-alpine AS builder
WORKDIR /build
COPY backend/src ./src
RUN mkdir -p bin && javac -encoding UTF-8 -d bin $(find src -name "*.java")

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
COPY --from=builder /build/bin ./bin
COPY frontend ./frontend
EXPOSE 8000
CMD ["java", "-cp", "bin", "com.rag.Main"]
```

### docker-compose.yml
```yaml
version: "3.9"

services:
  app:
    build:
      context: .
      dockerfile: backend/Dockerfile
    ports:
      - "8000:8000"
    environment:
      - LLM_API_KEY=${LLM_API_KEY}
      - APP_PORT=8000
      - APP_HOST=0.0.0.0
      - APP_ENV=production
      - RATE_LIMIT_ENABLED=true
      - RATE_LIMIT_REQUESTS=60
      - EMBEDDING_MODEL=google/embeddinggemma-2
    volumes:
      - ./data:/app/data
    restart: unless-stopped
    healthcheck:
      test: ["CMD", "curl", "-f", "http://localhost:8000/health"]
      interval: 30s
      timeout: 5s
      retries: 3

volumes:
  data:
```

---

## Bare Metal / Systemd (Linux)

```ini
[Unit]
Description=AI Answerer Platform Java Backend
After=network.target

[Service]
Type=simple
User=rag-user
WorkingDirectory=/opt/rag-app/backend
ExecStart=/usr/bin/java -cp bin com.rag.Main
Restart=always
RestartSec=3
LimitNOFILE=65536

[Install]
WantedBy=multi-user.target
```
