# Security

## API Key Management

- **Never** commit API keys to git
- Store in `.env` file (gitignored)
- Use secrets manager in production (AWS Secrets Manager, GCP Secret Manager)
- Rotate keys every 90 days
- Use separate keys for dev/staging/production

## Authentication

The LLM gateway uses a static API key. For production, add API key auth to the FastAPI app:

```python
from fastapi.security import APIKeyHeader

api_key_header = APIKeyHeader(name="X-API-Key", auto_error=False)

async def verify_api_key(api_key: str = Depends(api_key_header)):
    if api_key != settings.api_key:
        raise HTTPException(status_code=401, detail="Invalid API key")
```

## CORS

Restrict origins in production:

```bash
# .env
CORS_ORIGINS=["https://rag.example.com"]
```

Never use `["*"]` in production.

## Rate Limiting

Built-in rate limiting via `slowapi`:

```python
from slowapi import Limiter
from slowapi.util import get_remote_address

limiter = Limiter(key_func=get_remote_address)
app.state.limiter = limiter
```

Default: 60 requests/minute per IP. Adjust via `RATE_LIMIT_REQUESTS`.

## Input Validation

- File upload: validate MIME type, not just extension
- File size: enforce 50MB limit
- Question: 3-1000 chars, sanitize HTML
- doc_id: validate UUID format

## SQL Injection

ChromaDB uses parameterized queries. No raw SQL in the application. If adding a relational DB later, use ORM (SQLAlchemy) with parameterized queries.

## Path Traversal

Document parser only reads files from the upload directory. Never accept file paths from users.

## SSRF

LLM gateway URL is configured server-side. Users cannot control which URL the app calls.

## Secrets in Logs

structlog redacts sensitive fields:

```python
structlog.processors.TimeStamper(fmt="iso"),
structlog.processors.add_log_level,
structlog.processors.StackInfoRenderer(),
structlog.processors.format_exc_info,
structlog.processors.UnicodeDecoder(),
structlog.processors.JSONRenderer()
```

Never log: API keys, user questions (in production), document content.

## HTTPS

Always use HTTPS in production. Terminate TLS at nginx or load balancer.

```bash
sudo certbot --nginx -d rag.example.com
```

## Container Security

```dockerfile
# Run as non-root user
RUN useradd -m -u 1001 raguser
USER raguser

# Read-only filesystem where possible
READONLY=true
```

## Dependency Scanning

```bash
pip install safety
safety check -r requirements.txt

# Or use pip-audit
pip install pip-audit
pip-audit -r requirements.txt
```

## Network Security

- Bind backend to `0.0.0.0` only behind reverse proxy
- Use internal Docker network between services
- Firewall: only expose 80/443 via nginx

```bash
sudo ufw allow 80/tcp
sudo ufw allow 443/tcp
sudo ufw deny 8000/tcp
sudo ufw deny 8501/tcp
sudo ufw enable
```

## Data Retention

- Uploaded files: deleted after processing (only chunks stored)
- ChromaDB: persists chunks + embeddings
- Logs: rotate daily, retain 30 days

## Compliance

- No PII stored in vector DB (chunks are document text only)
- User questions logged only in debug mode
- Document content not returned in API responses (only chunk previews)
