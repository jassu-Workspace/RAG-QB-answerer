# RAG Knowledge Base Application

High-performance Retrieval-Augmented Generation system for question answering over uploaded documents, built with Java 21 LTS and a modern **Stitch MCP** web application console.

## Features

- **Document Upload**: PDF, DOC, DOCX, PPTX, TXT via REST API and drag-and-drop web console
- **Chunking**: Recursive character splitting with configurable size and overlap
- **Vector Search**: Embedded cosine similarity search with persistent local storage
- **Embedding Model**: Google's EmbeddingGemma 2 (768-dim) dense vector embeddings
- **LLM Generation**: OpenAI-compatible gateway (`poolside/laguna-s-2.1`)
- **Virtual Threads**: Ultra-fast concurrent request handling via Java 21 Virtual Threads
- **Observability**: Prometheus text exporter (`/metrics`), structured logging, dynamic health checks
- **Stitch Web Console**: Single-port deployment (`http://localhost:8000`) with zero external frontend runtime dependencies

## Tech Stack

| Layer | Technology |
|---|---|
| Backend & Server | Java 21 (JDK 21 LTS) + Virtual Threads (`com.sun.net.httpserver`) |
| Frontend Console | Stitch MCP Web Application (Tailwind CSS, Inter, Material Symbols) |
| Vector Store | In-memory + File-backed Vector Store with Cosine Similarity |
| LLM Gateway | OpenAI-compatible gateway (`poolside/laguna-s-2.1`) |
| Embedding Engine | EmbeddingGemma 2 (768-dimensional normalized dense vectors) |
| Config | System Environment Variables & `.env` |
| Client | `java.net.http.HttpClient` with exponential backoff |

## Project Structure

```
rag-app/
├── backend/
│   ├── src/
│   │   └── com/
│   │       └── rag/
│   │           ├── Main.java              # Java 21 HTTP Server, routes, CORS, RFC 7807
│   │           ├── Config.java            # Environment configuration
│   │           ├── model/
│   │           │   ├── DocumentInfo.java  # Document metadata
│   │           │   ├── Chunk.java         # Text chunk with embedding vector
│   │           │   ├── QueryRequest.java  # RAG query request schema
│   │           │   ├── QueryResponse.java # RAG query response schema
│   │           │   └── HealthResponse.java# System health status
│   │           ├── service/
│   │           │   ├── DocumentParser.java# TXT/DOC/DOCX/PPTX/PDF extraction
│   │           │   ├── Chunker.java       # Recursive text splitter
│   │           │   ├── VectorStore.java   # Vector store & cosine similarity
│   │           │   ├── Embedder.java      # Dense vector embedder
│   │           │   └── LlmClient.java     # Gateway HTTP client
│   │           └── util/
│   │               └── Json.java          # Zero-dependency JSON serializer/deserializer
│   ├── build.bat                          # Windows build script (javac)
│   ├── run.bat                            # Windows run script (java)
│   ├── build.sh                           # Unix build script
│   ├── run.sh                             # Unix run script
│   ├── Dockerfile
├── frontend/
│   ├── index.html                         # Stitch Web Console single-page interface
│   ├── styles.css                         # Dark glassmorphic design system styles
│   ├── app.js                             # Vanilla ES6+ reactive controller
│   └── requirements.txt                   # Test runner dependencies (pytest, requests)
└── docs/
    ├── README.md                          # This file
    ├── ARCHITECTURE.md                    # System design & data flow
    ├── API_REFERENCE.md                   # Full API spec
    ├── CONFIGURATION.md                   # All env vars
    ├── DEPLOYMENT.md                      # Docker, bare metal, systemd
    ├── DEVELOPMENT.md                     # Local dev setup
    ├── TROUBLESHOOTING.md                 # Common issues & fixes
    ├── SECURITY.md                        # Security considerations
    └── CHANGELOG.md                       # Version history
```

## Quickstart

### Prerequisites

- Java 21+ (JDK 21 LTS)
- Python 3.10+ (optional, only for running pytest automated tests)

### 1-Click Autonomous Setup & Launch (Windows)

```powershell
# 1. Install & compile backend (zero prompts)
.\i.ps1

# 2. Launch platform & open Stitch web console automatically in browser
.\s.ps1

# 3. Run automated test suite
.\t.ps1
```

The web console is accessible at `http://localhost:8000` directly served by the Java 21 backend.

---

### Manual Setup

```bash
# Windows
cd backend
build.bat
run.bat

# Linux / macOS
cd backend
chmod +x build.sh run.sh
./build.sh
./run.sh
```

The server starts in ~40ms on `http://localhost:8000`, serving both the REST API and the Stitch web console.

## API Endpoints

| Method | Endpoint | Description |
|--------|----------|-------------|
| GET | `/health` | Service health check |
| GET | `/metrics` | Prometheus metrics scrape endpoint |
| POST | `/upload` | Upload and process a document (PDF, DOC, DOCX, PPTX, TXT) |
| POST | `/query` | Ask a question, get RAG answer + sources + latency |
| GET | `/documents` | List all indexed documents |
| DELETE | `/documents/{doc_id}` | Delete a document and its chunks |

See [API_REFERENCE.md](API_REFERENCE.md) for full spec.

## License

MIT
