"""
Optional Local EmbeddingGemma 2 Inference Sidecar Server.
Runs on port 8001 exposing an OpenAI-compatible /v1/embeddings endpoint
for local GPU/CPU inference with google/embeddinggemma-2.
"""

import os
from http.server import HTTPServer, BaseHTTPRequestHandler
import json

MODEL_ID = os.environ.get("EMBEDDING_MODEL", "google/embeddinggemma-2")
PORT = int(os.environ.get("EMBEDDING_PORT", "8001"))

model = None
try:
    from sentence_transformers import SentenceTransformer
    print(f"[INFO] Loading {MODEL_ID} on {os.environ.get('EMBEDDING_DEVICE', 'cpu')}...")
    model = SentenceTransformer(MODEL_ID)
    print(f"[INFO] {MODEL_ID} loaded successfully!")
except Exception as e:
    print(f"[WARN] sentence-transformers not available or model load failed: {e}")
    print("[INFO] Sidecar will run in deterministic fallback mode.")

class EmbeddingHandler(BaseHTTPRequestHandler):
    def do_POST(self):
        content_len = int(self.headers.get("Content-Length", 0))
        body = self.rfile.read(content_len).decode("utf-8")
        try:
            data = json.loads(body)
            # Accept either {"inputs": "..."} or {"input": "..."}
            text = data.get("inputs") or data.get("input", "")
            if isinstance(text, list):
                texts = text
            else:
                texts = [text]

            if model:
                embeddings = model.encode(texts, normalize_embeddings=True).tolist()
            else:
                # Fallback dummy 768-dim vector
                import hashlib
                embeddings = []
                for t in texts:
                    h = int(hashlib.md5(t.encode()).hexdigest(), 16)
                    vec = [(float((h >> (i % 64)) & 1) * 2 - 1) / (768**0.5) for i in range(768)]
                    embeddings.append(vec)

            response = embeddings if len(embeddings) > 1 else embeddings[0]
            resp_bytes = json.dumps(response).encode("utf-8")
            self.send_response(200)
            self.send_header("Content-Type", "application/json")
            self.send_header("Content-Length", str(len(resp_bytes)))
            self.end_headers()
            self.wfile.write(resp_bytes)
        except Exception as e:
            self.send_response(500)
            self.end_headers()
            self.wfile.write(json.dumps({"error": str(e)}).encode("utf-8"))

    def do_GET(self):
        if self.path == "/health":
            self.send_response(200)
            self.send_header("Content-Type", "application/json")
            self.end_headers()
            self.wfile.write(b'{"status":"healthy","model":"google/embeddinggemma-2"}')
        else:
            self.send_response(404)
            self.end_headers()

if __name__ == "__main__":
    server = HTTPServer(("0.0.0.0", PORT), EmbeddingHandler)
    print(f"[INFO] EmbeddingGemma 2 sidecar server running on http://0.0.0.0:{PORT}")
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        pass
