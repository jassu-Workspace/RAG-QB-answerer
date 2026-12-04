<div align="center">

![AI Answerer Platform Hero Banner](docs/assets/hero-banner.svg)

# RAG-QB-answerer — AI Answerer Platform

**Zero-Dependency Java 21 LTS RAG Knowledge Base & Automated Question Bank Synthesis Studio**

[![Java 21 LTS](https://img.shields.io/badge/Java-21%20LTS%20(Virtual%20Threads)-3b82f6?style=for-the-badge&logo=openjdk&logoColor=white)](backend/src/com/rag/Main.java)
[![Zero JARs](https://img.shields.io/badge/External%20Dependencies-0%20JARs-10b981?style=for-the-badge)](backend/build.bat)
[![Tests](https://img.shields.io/badge/Verified%20Tests-68%2F68%20Passing-10b981?style=for-the-badge&logo=pytest&logoColor=white)](tests/test_api.py)
[![License: MIT](https://img.shields.io/badge/License-MIT-f59e0b?style=for-the-badge)](docs/README.md)

**[Explore the Complete Project Atlas (Every Detail) &rarr;](PROJECT_ATLAS.md)**

[Architecture](#-architecture-overview) &bull; [Core Capabilities](#-core-capabilities) &bull; [Quickstart](#-quickstart) &bull; [REST API](#-api-endpoints) &bull; [Docs](docs/README.md)

</div>

---

## 🧭 Architecture Overview

![System Architecture Blueprint](docs/assets/architecture-blueprint.svg)

```mermaid
flowchart LR
    A["Stitch Web Console<br/>(Port 8000 SPA)"] --> B["Java 21 HttpServer<br/>(Virtual Threads)"]
    B --> C["DocumentParser<br/>PDF | DOC | DOCX | PPTX | TXT"]
    C --> D["Chunker + Embedder<br/>(768-dim L2 Vectors)"]
    D --> E["VectorStore<br/>(Cosine Search + Atomic JSON)"]
    B --> F["QuestionBankService<br/>(Marks Calibration + Mermaid)"]
    E --> F
    F --> G["LlmClient<br/>(OpenAI-Compat Gateway / Fallback)"]
    F --> H["ReportGenerator<br/>.DOCX | .DOC | .HTML | .MD"]
```

---

## ⚡ Core Capabilities

- **4-Step Guided Question Bank (QB) Studio:**
  1. **Parse QB:** Upload `.txt`, `.pdf`, `.doc`, `.docx` or paste raw questions — strips `CO`/`L`/`Marks` rubric tags and computes dynamic ETA.
  2. **Index Reference Docs:** Drag-and-drop textbooks, notes, or slides (`<= 50MB`) with magic-byte spoofing protection.
  3. **Calibrated Synthesis + Mermaid Diagrams:** Adjusts depth for `2M` (concise), `3–5M` (structured), and `>=6M`/Essay (exhaustive + mandatory domain-specific Mermaid circuit/architecture diagrams).
  4. **Monochrome Academic Export:** Live 3-tab preview (Print/PDF, simulated A4 Word DOCX, Markdown) and instant downloads as **`.docx`**, **`.doc`**, **`.html`**, and **`.md`**.
- **Interactive Grounded Q&A Chat:** Target a specific document or the entire ledger, tune `Top-K`, and inspect cosine similarity badges + chunk excerpts + token/latency breakdowns.
- **Runs Anywhere (Online or Offline):** Integrates with `google/embeddinggemma-2` (HuggingFace API or [embedding_server.py](backend/embedding_server.py) sidecar) and any OpenAI-compatible LLM gateway — and gracefully falls back locally with zero external dependencies when offline.

---

## 🚀 Quickstart

### 1-Click Windows Launch (Zero Docker)

```powershell
# 1. Verify JDK 21 + Python and compile backend into backend/bin/
.\i.ps1

# 2. Launch Java 21 server on http://localhost:8000 and open Stitch Web Console
.\s.ps1

# 3. Run full Java unit (53) + Pytest API (15) suite
.\t.ps1
```

### Manual / Linux / macOS

```bash
cd backend
chmod +x build.sh run.sh
./build.sh
./run.sh
# Console & API live at http://localhost:8000
```

### Docker Compose

```bash
docker compose up --build
```

---

## 🔌 API Endpoints

| Method | Endpoint | Purpose |
|:---|:---|:---|
| `GET` | `/health` | Probes API, vector store, embeddings, and LLM gateway (`200` healthy / `503` degraded) |
| `GET` | `/metrics` | Prometheus metrics (`http_requests_total`, `jvm_memory_used_bytes`, `rag_documents_total`, `rag_chunks_total`) |
| `POST` | `/upload` | Multipart upload for `.pdf`, `.doc`, `.docx`, `.pptx`, `.txt` |
| `POST` | `/query` | RAG Q&A returning `answer`, `sources[]`, `latency`, and `tokens` |
| `GET` | `/documents` | List all indexed documents |
| `DELETE` | `/documents/{doc_id}` | Delete a document and its chunks |
| `POST` | `/qb/parse` | Parse a Question Bank file or text and estimate synthesis ETA |
| `POST` | `/qb/generate` | Batch-synthesize grounded answers + Mermaid diagrams + exports |
| `POST` | `/qb/export` | Stream synthesis report as `docx`, `doc`, `html`, or `md` |

---

## 📚 Documentation Map

| Document | Contents |
|:---|:---|
| **[PROJECT_ATLAS.md](PROJECT_ATLAS.md)** | **Complete engineering encyclopedia:** every class, record, binary parser, UI view, API contract, env var, and verified test assertion |
| [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) | System design & RAG data flows |
| [docs/API_REFERENCE.md](docs/API_REFERENCE.md) | Request/response payloads & RFC 7807 errors |
| [docs/CONFIGURATION.md](docs/CONFIGURATION.md) | Environment variable reference |
| [docs/DEPLOYMENT.md](docs/DEPLOYMENT.md) | Docker & systemd deployment |
| [docs/CHANGELOG.md](docs/CHANGELOG.md) | Version history (`v1.0.0` &rarr; `v2.0.0`) |
