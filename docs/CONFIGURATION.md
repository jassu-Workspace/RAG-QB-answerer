# Configuration

All configuration is provided via system environment variables or a `.env` file located in `backend/.env`.

## Environment Variables

### Required (for Live LLM Gateway)

| Variable | Description | Example |
|----------|-------------|---------|
| `LLM_API_KEY` | LLM gateway API key | `sk-your-key-here` |

*(Note: When `LLM_API_KEY` is not provided, the backend automatically provides a grounded fallback response based on retrieved chunks so the app can be developed and tested offline).*

### App & Server Configuration

| Variable | Default | Description |
|----------|---------|-------------|
| `APP_HOST` | `0.0.0.0` | Bind host address |
| `APP_PORT` | `8000` | HTTP port |
| `APP_ENV` | `production` | Environment: `development`, `production` |
| `LOG_LEVEL` | `INFO` | Logging level: `DEBUG`, `INFO`, `ERROR` |

### LLM Configuration

| Variable | Default | Description |
|----------|---------|-------------|
| `LLM_BASE_URL` | `https://our-llm.onrender.com/v1` | Gateway base URL |
| `LLM_MODEL` | `claude-poolside` | Target LLM model name |
| `LLM_MAX_TOKENS` | `512` | Max completion tokens |
| `LLM_TEMPERATURE` | `0.1` | Temperature (0.0 to 1.0) |
| `LLM_TIMEOUT` | `120` | Request timeout in seconds |
| `LLM_RETRY_ATTEMPTS` | `3` | Maximum retry attempts |
| `LLM_RETRY_DELAY` | `2` | Initial retry delay in seconds |

### Chunking & Ingestion

| Variable | Default | Description |
|----------|---------|-------------|
| `CHUNK_SIZE` | `512` | Characters per text chunk |
| `CHUNK_OVERLAP` | `64` | Overlap in characters |
| `MAX_FILE_SIZE_MB` | `50` | Maximum upload size in megabytes |
| `ALLOWED_EXTENSIONS` | `.pdf,.doc,.docx,.pptx,.txt` | Allowed upload formats |
| `VECTOR_STORE_PATH` | `./data/vector_store.json` | Path for vector persistence |

---

## .env.example

```bash
# Required for live LLM inference
LLM_API_KEY=sk-your-key-here

# Server
APP_HOST=0.0.0.0
APP_PORT=8000
APP_ENV=production
LOG_LEVEL=INFO

# LLM Gateway
LLM_BASE_URL=https://our-llm.onrender.com/v1
LLM_MODEL=claude-poolside
LLM_MAX_TOKENS=512
LLM_TEMPERATURE=0.1
LLM_TIMEOUT=120
LLM_RETRY_ATTEMPTS=3
LLM_RETRY_DELAY=2

# Chunking & Storage
CHUNK_SIZE=512
CHUNK_OVERLAP=64
MAX_FILE_SIZE_MB=50
VECTOR_STORE_PATH=./data/vector_store.json
```
