# Architecture

## System Overview

The RAG application follows a standard retrieve-then-generate pattern powered by a high-performance Java 21 backend and a responsive single-page web console created via Stitch MCP:

```
User Query → Embed Query → Vector Search → Retrieve Top-K Chunks → Build Prompt → LLM Gateway → Answer + Sources
```

## Component Diagram

```
┌─────────────────────────────────────────────────────────────────────┐
│              Stitch Web Console (Single-Page App)                   │
│  ┌───────────────────────────┐  ┌────────────────────────────────┐  │
│  │  Knowledge Ingestion Hub  │  │  Grounded Q&A Assistant        │  │
│  │  • Drag & Drop Dropzone   │  │  • Top-K & Chunk Sliders       │  │
│  │  • Knowledge Ledger Table │  │  • Latency & Source Badges     │  │
│  └─────────────┬─────────────┘  └──────────────┬─────────────────┘  │
└────────────────┼───────────────────────────────┼────────────────────┘
                 │ (REST API & Static Assets)    │
                 ▼                               ▼
┌─────────────────────────────────────────────────────────────────────┐
│                 Java 21 Backend (Virtual Threads)                   │
│  ┌──────────────────────────────────────────────────────────────┐   │
│  │  com.sun.net.httpserver.HttpServer (Port 8000)               │   │
│  │  Routes: / (Static SPA)  /upload  /query  /health  /metrics  │   │
│  └──────────────────────────────────────────────────────────────┘   │
│  ┌──────────────────────────────────────────────────────────────┐   │
│  │  RAG Engine                                                  │   │
│  │  ┌──────────┐  ┌──────────┐  ┌──────────┐  ┌──────────┐    │   │
│  │  │ Document │→ │ Chunker  │→ │ Embedder │→ │ Vector   │    │   │
│  │  │ Parser   │  │          │  │          │  │ Store    │    │   │
│  │  └──────────┘  └──────────┘  └──────────┘  └────┬─────┘    │   │
│  │                                                   │          │   │
│  │  ┌──────────┐  ┌──────────┐  ┌──────────────────┐ │          │   │
│  │  │ LLM      │← │ Prompt   │← │ Retriever        │←┘          │   │
│  │  │ Client   │  │ Builder  │  │ (Top-K chunks)   │             │   │
│  │  └──────────┘  └──────────┘  └──────────────────┘             │   │
│  └──────────────────────────────────────────────────────────────┘   │
└────────────────┼───────────────────────────────┼────────────────────┘
                 │                               │
                 ▼                               ▼
┌─────────────────────────────────┐   ┌──────────────────────────────┐
│  Vector Store & Persistence     │   │  OpenAI-Compatible Gateway   │
│  (In-Memory + JSON/Disk)        │   │  poolside/laguna-s-2.1       │
│  768-dim cosine similarity      │   │  https://our-llm.onrender.com│
└─────────────────────────────────┘   └──────────────────────────────┘
```

## Data Flow

### Document Ingestion (POST /upload)

```
1. Client uploads file (multipart/form-data)
2. API validates file type and size (max 50MB)
3. Document Parser extracts text:
   - TXT  → Direct UTF-8 read
   - DOC  → OLE2 CFBF Piece Table / Word-HTML / RTF extraction
   - DOCX → ZipInputStream extract of word/document.xml
   - PPTX → ZipInputStream extract of ppt/slides/*.xml
   - PDF  → Standard stream text extraction
4. Chunker recursively splits text into overlapping chunks
   - Default: 512 chars, 64 char overlap
   - Boundary split on \n\n, \n, . , space
5. Embedder generates 768-dim normalized dense vector
6. Vector Store persists chunks + metadata to in-memory index & disk
7. Response returns doc_id, chunk_count, processing_time
```

### Query (POST /query)

```
1. Client sends {question, top_k?}
2. API validates question (3-1000 chars)
3. Embedder generates query vector
4. Vector Store calculates cosine similarity and retrieves Top-K chunks
5. Prompt Builder constructs prompt with context + question
6. LLM Client sends request via java.net.http.HttpClient to gateway
7. Response returns answer, sources, latency breakdown, token counts
```

## Vector Store Design

- **Structure**: Thread-safe in-memory store (`ConcurrentHashMap`) backed by `./data/vector_store.json`.
- **Similarity Metric**: Cosine similarity via dot product over normalized float vectors:
  $$\text{sim}(u, v) = \frac{u \cdot v}{\|u\| \|v\|}$$
- **Latency**: Sub-millisecond retrieval time for thousands of chunks without external database overhead.

## LLM Gateway Integration

- **Gateway**: `https://our-llm.onrender.com/v1`
- **Auth**: `X-API-Key` header
- **Model**: `claude-poolside` (routes to `poolside/laguna-s-2.1:free`)
- **Protocol**: HTTP/1.1 or HTTP/2 via Java 21 `HttpClient`
- **Retry Logic**: Exponential backoff (3 attempts, 2s delay)
- **Timeout**: 120s per request
- **Temperature**: 0.1
- **Max Tokens**: 512
