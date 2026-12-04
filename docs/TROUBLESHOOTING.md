# Troubleshooting

## Common Issues

### 1. Embedding model fails to load

**Symptom:**
```
OSError: Can't load tokenizer for 'google/embeddinggemma-2'
```

**Fix:**
```bash
# Check internet connection
curl -s https://huggingface.co

# Clear cache and retry
rm -rf ~/.cache/huggingface/hub/models--google--embeddinggemma-2

# Set HF mirror if behind firewall
export HF_ENDPOINT=https://hf-mirror.com
```

### 2. LLM gateway returns 403

**Symptom:**
```json
{"error": "please check the api-key you provided"}
```

**Fix:**
```bash
# Verify key works via curl
curl -s -X POST "https://our-llm.onrender.com/v1/chat/completions" \
  -H "X-API-Key: $LLM_API_KEY" \
  -H "Content-Type: application/json" \
  -d '{"model":"claude-poolside","messages":[{"role":"user","content":"hi"}],"max_tokens":10,"stream":false}'
```

If 403: key expired or revoked. Get new key from dashboard.
If 401: wrong auth header. Use `X-API-Key` not `Authorization: Bearer`.

### 3. ChromaDB permission denied

**Symptom:**
```
PermissionError: [Errno 13] Permission denied: './data/chromadb'
```

**Fix:**
```bash
mkdir -p ./data/chromadb
chmod 755 ./data/chromadb
# Or set custom path
VECTOR_DB_PATH=/mnt/disk3/chromadb
```

### 4. OCR fails on scanned PDF

**Symptom:**
```
No extractable text found in document
```

**Fix:**
```bash
# Install Tesseract
sudo apt install tesseract-ocr tesseract-ocr-eng

# Verify
tesseract --version

# If non-English PDF
sudo apt install tesseract-ocr-hin  # Hindi
export OCR_LANGUAGE=hin
```

### 5. Streamlit connection refused

**Symptom:**
```
ConnectionRefusedError: [Errno 111] Connection refused
```

**Fix:**
```bash
# Check backend is running
curl http://localhost:8000/health

# Set correct backend URL in config.yaml
backend:
  base_url: http://localhost:8000

# Or via env var
BACKEND_URL=http://localhost:8000
```

### 6. Memory usage too high

**Symptom:**
```
OOMKilled: process exited due to memory limit
```

**Fix:**
```bash
# Reduce embedding batch size
EMBEDDING_BATCH_SIZE=8

# Reduce chunk size
CHUNK_SIZE=256

# Check memory usage
ps aux | grep uvicorn
ps aux | grep streamlit

# Limit ChromaDB cache
export CHROMA_CACHE_SIZE=1000
```

### 7. Upload fails silently

**Symptom:**
Upload returns 200 but no chunks created.

**Fix:**
```python
# Test document parsing directly
from app.services.document_parser import extract_text
text = extract_text('your_file.pdf')
print(f"Extracted: {len(text)} chars")
print(f"Preview: {text[:500]}")
```

If empty: file is scanned image, needs OCR or is encrypted PDF.

### 8. LLM returns empty answer

**Symptom:**
```json
{"answer": "", "sources": [...]}
```

**Fix:**
```python
# Test LLM directly
from app.services.llm_client import LLMClient
client = LLMClient()
result = client.generate("What is 2+2?")
print(result)
```

If empty: gateway issue. Check status page or try different model.

### 9. Slow first query

**Symptom:**
First query takes 30+ seconds, subsequent are fast.

**Fix:** Expected behavior. Embedding model loads on first use. Pre-warm:

```bash
# Pre-load model
curl http://localhost:8000/health

# Or in Python
python -c "from app.services.embedder import Embedder; Embedder()"
```

### 10. Docker build fails

**Symptom:**
```
ERROR: Could not find a version that satisfies the requirement torch==2.5.1
```

**Fix:**
```dockerfile
# In Dockerfile, use CPU-only torch to reduce size
RUN pip install torch==2.5.1 --index-url https://download.pytorch.org/whl/cpu
```

## Debug Mode

```bash
# Enable all debug output
export DEBUG=true
export LOG_LEVEL=DEBUG
uvicorn app.main:app --reload
```

## Getting Help

1. Check logs: `docker-compose logs -f backend` or `journalctl -u rag-backend`
2. Test API directly: `curl http://localhost:8000/health`
3. Verify LLM key: `echo $LLM_API_KEY | head -c 10`
4. Check disk space: `df -h /mnt/disk3`
5. Check RAM: `free -h`
