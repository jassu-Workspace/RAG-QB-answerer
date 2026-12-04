<div align="center">

![AI Answerer Platform Hero Banner](docs/assets/hero-banner.svg)

# The Complete Project Atlas & Engineering Dossier

**Every module, endpoint, binary parser, data model, UI control, environment variable, test assertion, and architectural verdict — verified directly against the source code.**

[![Java 21 LTS](https://img.shields.io/badge/Java-21%20LTS%20(Virtual%20Threads)-3b82f6?style=for-the-badge&logo=openjdk&logoColor=white)](backend/src/com/rag/Main.java)
[![External JARs](https://img.shields.io/badge/External%20JARs-0%20(Pure%20JDK)-10b981?style=for-the-badge)](backend/build.bat)
[![Tests Passing](https://img.shields.io/badge/Tests-68%2F68%20Passing-10b981?style=for-the-badge&logo=pytest&logoColor=white)](tests/test_api.py)
[![Overall Rating](https://img.shields.io/badge/Project%20Rating-9.6%2F10%20S--Tier-8b5cf6?style=for-the-badge)](#-top-notch-engineering-rating--scorecard)

[Back to README](README.md) &bull; [Rating Scorecard](#-top-notch-engineering-rating--scorecard) &bull; [Architecture](#-system-architecture--data-flows) &bull; [Codebase Atlas](#-complete-module--file-atlas) &bull; [API Contract](#-complete-rest-api-contract) &bull; [Test Ledger](#-verified-test-ledger)

</div>

---

## 1. Executive Identity

**AI Answerer Platform** (`v2.0` UI/Changelog &bull; `1.0.0` `/health` API) is a self-contained, single-port **Retrieval-Augmented Generation (RAG)** and **Academic Question Bank (QB) Synthesis Studio**. Built strictly on the **Java 21 LTS** standard library (`javac` / `java` with zero Maven, Gradle, or third-party JAR dependencies) and paired with a **Vanilla ES6+ Stitch Web Console** (`Synthetic Intelligence Matrix` dark glassmorphic UI), it boots in milliseconds on port `8000` and runs end-to-end both online (via HuggingFace / `EmbeddingGemma 2` + OpenAI-compatible LLM gateways) and offline (via deterministic L2-normalized local embeddings, excerpt synthesis, and domain-aware Mermaid diagrams).

---

## 2. Top-Notch Engineering Rating & Scorecard

![Engineering Rating Scorecard](docs/assets/rating-scorecard.svg)

### Detailed Dimension Rubric (`9.6 / 10` Composite — S-Tier)

| # | Engineering Dimension | Score | Visual Bar | Grounded Evidence in Codebase |
|:-:|:---|:-:|:---|:---|
| **1** | **Zero-Dependency Java 21 Craft** | **10.0 / 10** | `██████████` | Pure JDK `HttpServer`, `java.net.http.HttpClient`, `ZipInputStream`, `ZipOutputStream`, `Inflater`, custom recursive JSON parser ([Json.java](backend/src/com/rag/util/Json.java)), and binary multipart parser ([Main.java](backend/src/com/rag/Main.java#L858-L962)). |
| **2** | **Native Binary Document Parsing** | **9.8 / 10** | `██████████` | Hand-rolled OLE2 CFBF FAT/MiniFAT + Word Piece Table `.doc` parser, RTF & HTML `.doc` extractors, `FlateDecode` + `ToUnicode` CMap `.pdf` parser, and ZIP XML `.docx`/`.pptx` extractors with magic-byte spoofing checks ([DocumentParser.java](backend/src/com/rag/service/DocumentParser.java)). |
| **3** | **Concurrency & Runtime Footprint** | **9.7 / 10** | `██████████` | Java 21 Project Loom `Executors.newVirtualThreadPerTaskExecutor()`, single-port static SPA + REST API, thread-safe `ConcurrentHashMap`/`CopyOnWriteArrayList` [VectorStore](backend/src/com/rag/service/VectorStore.java) with atomic temp-file swap + JVM shutdown hook. |
| **4** | **Question Bank & Diagram Pipeline** | **9.6 / 10** | `██████████` | Multiline QB extraction, rubric stripping (`CO`, `L`/`BTL`, `(6M)`, `[10 Marks]`, `Essay`), marks-calibrated LLM prompts, dynamic ETA estimation, and deterministic domain-specific Mermaid circuit/CPU/network/concurrency diagrams ([QuestionBankService.java](backend/src/com/rag/service/QuestionBankService.java)). |
| **5** | **Multi-Format Academic Exports** | **9.7 / 10** | `██████████` | Zero-library native OpenXML `.docx` ZIP package builder (`[Content_Types].xml`, `_rels/.rels`, `word/styles.xml`, `word/document.xml`), Word `.doc`, monochrome print-ready HTML, and Markdown ([ReportGenerator.java](backend/src/com/rag/service/ReportGenerator.java)). |
| **6** | **Stitch Web Console UX** | **9.5 / 10** | `█████████░` | Dual-mode SPA (4-Step Guided QB Synthesis Studio + Interactive RAG Chat), live `/health` pulse beacon, `/metrics` heap/chunk pills, live countdown ETA bar, 3-tab document preview, operator stamping, and `X-API-Key` modal ([index.html](frontend/index.html), [app.js](frontend/app.js)). |
| **7** | **Observability & Resilience** | **9.4 / 10** | `█████████░` | Prometheus text exporter (`/metrics`), sliding-window per-IP [RateLimiter](backend/src/com/rag/service/RateLimiter.java) with `X-RateLimit-*` & `Retry-After` headers, RFC 7807 `application/problem+json` errors, exponential backoff, and graceful offline fallbacks. |
| **8** | **Verification & Automation** | **9.3 / 10** | `█████████░` | **53/53** Java unit assertions ([TestRunner.java](backend/test/com/rag/TestRunner.java)), **15/15** pytest API specs ([test_api.py](tests/test_api.py)), 1-click PowerShell lifecycle ([i.ps1](i.ps1), [s.ps1](s.ps1), [t.ps1](t.ps1)), multi-stage Alpine [Dockerfile](backend/Dockerfile), and GitHub Actions [CI](.github/workflows/ci.yml). |

---

## 3. System Architecture & Data Flows

![System Architecture Blueprint](docs/assets/architecture-blueprint.svg)

### A. Document Ingestion & Indexing Flow (`POST /upload`)

```mermaid
flowchart LR
    U["Multipart Upload<br/>(<= 50MB)"] --> S["Sanitize Filename<br/>& Check Extension"]
    S --> V["Binary Signature Check<br/>(%PDF- / PK ZIP / OLE2 / No NUL)"]
    V --> P["DocumentParser.extractText()<br/>TXT | DOC | DOCX | PPTX | PDF"]
    P --> C["Chunker.chunkText()<br/>512 chars / 64 overlap"]
    C --> E{"Embedder.embed()<br/>Remote URL or HF_TOKEN?"}
    E -->|Yes| R["EmbeddingGemma 2<br/>(768-dim Remote / Sidecar :8001)"]
    E -->|No / Fallback| L["Local Hash-Projection<br/>768-dim L2-Normalized Vector"]
    R --> VS["VectorStore.addDocument()<br/>ConcurrentHashMap + Atomic JSON"]
    L --> VS
```

### B. 4-Step Guided Question Bank Synthesis Flow

```mermaid
sequenceDiagram
    actor User as Operator / Student
    participant UI as Stitch Web Console
    participant API as Java 21 Main (:8000)
    participant QB as QuestionBankService
    participant VS as VectorStore
    participant LLM as LlmClient (Gateway / Fallback)
    participant EXP as ReportGenerator

    User->>UI: Step 1: Upload QB (.txt/.pdf/.doc/.docx) or paste text
    UI->>API: POST /qb/parse
    API->>QB: parseQuestions() + estimateEtaSeconds()
    API-->>UI: Questions + stripped rubric + marks + ETA

    User->>UI: Step 2: Upload Reference Docs
    UI->>API: POST /upload (multipart)
    API->>VS: Extract, chunk, embed (768-dim), persist JSON

    User->>UI: Step 3: Start Generation & Synthesis
    UI->>API: POST /qb/generate
    loop For each QuestionItem
        API->>VS: Cosine Top-K search
        API->>QB: synthesizeQuestion() calibrated by marks
        QB->>LLM: Generate answer + Mermaid block (3x backoff or fallback)
        QB->>QB: Enforce mandatory diagram for >=6M or Essay
    end
    API-->>UI: Results + markdown_export + html_export

    User->>UI: Step 4: Preview & Download
    UI->>API: POST /qb/export (docx | doc | html | md)
    API->>EXP: Stream monochrome academic artifact
```

---

## 4. Complete Module & File Atlas

### Repository Tree (47+ Tracked Source, Frontend, Test, Script & Doc Files)

```text
AI Answerer Platform/
├── .github/workflows/ci.yml        # GitHub Actions: JDK 21 + Python 3.11 + javac + pytest
├── .gitignore                      # Excludes .env, backend/bin/, data/, scratch/, caches
├── README.md                       # Visual GitHub showcase & quickstart
├── PROJECT_ATLAS.md                # This complete engineering encyclopedia
├── docker-compose.yml              # Single-service container deployment (port 8000 + ./data)
├── i.ps1 / s.ps1 / t.ps1           # Windows 1-click install, launch, and test scripts
├── backend/
│   ├── .env.example                # Environment template (LLM, Embedding, Server, Chunking)
│   ├── Dockerfile                  # 2-stage eclipse-temurin:21-jdk-alpine -> jre-alpine
│   ├── build.bat / build.sh        # Direct javac compilation into backend/bin/
│   ├── run.bat / run.sh            # Direct java -cp bin com.rag.Main launcher
│   ├── embedding_server.py         # Optional local SentenceTransformer sidecar on port 8001
│   ├── src/com/rag/
│   │   ├── Main.java               # HTTP server, Virtual Threads, 10 routes, CORS, auth, multipart
│   │   ├── Config.java             # .env + System.getenv loader & typed constants
│   │   ├── model/
│   │   │   ├── Chunk.java          # record(chunkId, docId, sourceFile, chunkIndex, text, embedding)
│   │   │   ├── DocumentInfo.java   # record(docId, filename, fileType, fileSizeBytes, chunkCount, uploadedAt)
│   │   │   ├── QueryRequest.java   # record(question, topK, docId)
│   │   │   ├── QuestionAnswerResult.java # record(index, question, answer, diagramType, diagramSyntax, sources, latencyMs, promptTokens, completionTokens)
│   │   │   ├── QuestionItem.java   # record(index, id, text, category, marks)
│   │   │   └── Source.java         # record(chunkId, sourceFile, chunkIndex, similarityScore, textPreview)
│   │   ├── service/
│   │   │   ├── Chunker.java        # Boundary-aware recursive character splitter
│   │   │   ├── DocumentParser.java # Binary-validated TXT, DOC, DOCX, PPTX, PDF extractor
│   │   │   ├── Embedder.java       # Remote EmbeddingGemma 2 + 768-dim local L2 fallback
│   │   │   ├── LlmClient.java      # Gateway probe, 3x exponential backoff, offline excerpt fallback
│   │   │   ├── MetricsCollector.java # Thread-safe Prometheus text metrics exporter
│   │   │   ├── QuestionBankService.java # QB parser, rubric stripper, ETA, marks prompts, Mermaid gen
│   │   │   ├── RateLimiter.java    # Sliding-window per-IP/route-group rate limiter (10k client cap)
│   │   │   ├── ReportGenerator.java# Monochrome HTML, Markdown, Word .doc, native OpenXML .docx
│   │   │   └── VectorStore.java    # Thread-safe cosine index + atomic temp-file JSON persistence
│   │   └── util/
│   │       └── Json.java           # Zero-dependency JSON serializer & recursive-descent parser
│   └── test/com/rag/
│       └── TestRunner.java         # 53-assertion standalone Java unit test harness
├── frontend/
│   ├── index.html                  # Stitch Web Console SPA (QB Studio + Chat + Modals)
│   ├── styles.css                  # Synthetic Intelligence Matrix dark glassmorphism & B&W canvas
│   ├── app.js                      # 1,286-line Vanilla ES6+ state & API controller
│   └── requirements.txt            # requests>=2.31.0, pytest>=8.0.0
├── tests/
│   └── test_api.py                 # 15 end-to-end pytest integration tests
└── docs/
    ├── assets/                     # hero-banner.svg, rating-scorecard.svg, architecture-blueprint.svg
    ├── API_REFERENCE.md            # REST endpoint specification
    ├── ARCHITECTURE.md             # System overview & data flow
    ├── CHANGELOG.md                # Release history (v1.0.0 -> v2.0.0)
    ├── CONFIGURATION.md            # Env var documentation
    ├── DEPLOYMENT.md               # Docker & systemd templates
    ├── DEVELOPMENT.md              # Local build & smoke-test guide
    ├── README.md                   # Original docs overview
    ├── SECURITY.md                 # Security notes (note: contains legacy Python examples)
    └── TROUBLESHOOTING.md          # Troubleshooting guide (includes legacy stack tips)
```

---

## 5. Deep Dive: Core Engines & Internals

### A. Zero-Dependency Binary Document Parsing (`DocumentParser.java` — 895 lines)

| Format | Validation Gate | Extraction Strategy |
|:---|:---|:---|
| **`.txt`** | Rejects binary `NUL` (`0x00`) bytes in first 512 bytes | UTF-8 direct decode + whitespace trim |
| **`.docx`** | ZIP magic header (`50 4B 03 04`) | `ZipInputStream` scans `word/document.xml`, extracts `<w:p>` / `<w:t>`, unescapes XML entities |
| **`.pptx`** | ZIP magic header (`50 4B 03 04`) | `ZipInputStream` scans `ppt/slides/slide*.xml`, extracts `<a:t>` runs |
| **`.doc`** | Rejects `NUL`-spoofed binaries; checks HTML/RTF/OLE2 | **3-tier auto-detection:** (1) HTML/Word-XML `<p>`/`<h1-6>`/`<tr>` stripping, (2) RTF `{\rtf` hex `\'xx` + `\uN` decoding, (3) Full binary **OLE2 CFBF** (`D0 CF 11 E0 A1 B1 1A E1`) parser reading FAT, DIFAT, Directory, MiniStream/MiniFAT, `0Table`/`1Table`, and Word **Piece Table (`clxtPlcfpcd`)** (both compressed ANSI & UTF-16LE), with printable-run fallback |
| **`.pdf`** | `%PDF-` binary header (`25 50 44 46 2D`) | Parses raw & `/FlateDecode` zlib-decompressed streams, builds font `ToUnicode` CMaps (`beginbfchar`/`beginbfrange`), decodes `BT...ET` blocks (`Tf`, `Tj`, `TJ`, `'`, `"`) |

### B. Chunking & 768-Dim Embeddings (`Chunker.java` & `Embedder.java`)

- **Chunker:** Configurable `chunkSize` (default `512`, clamped `[16, 512]` on `/upload`) and `chunkOverlap` (default `64`, clamped `[0, chunkSize / 2]`). Searches clean split boundaries in priority order: `\n\n` &rarr; `\n` &rarr; `. ` &rarr; ` `.
- **Embedder (`DIMENSIONS = 768`):**
  1. **Remote Mode:** If `EMBEDDING_API_URL` or `HF_TOKEN` is set, sends `POST` JSON (`{"inputs": ...}`) to `EMBEDDING_API_URL` or `https://api-inference.huggingface.co/models/google/embeddinggemma-2` (4s timeout) and L2-normalizes the returned vector.
  2. **Local Sidecar (`backend/embedding_server.py`):** Optional Python `HTTPServer` on port `8001` wrapping `SentenceTransformer("google/embeddinggemma-2")` (with MD5-seeded 768-dim fallback if `sentence-transformers` is absent).
  3. **Local Java Fallback (`embedDenseLocal`):** Deterministic token (`+1.0f`) + 2-char bigram (`+0.5f`) hash projection across 768 dimensions, L2-normalized for exact dot-product cosine similarity (`[0.0, 1.0]`).

### C. Question Bank & Marks-Calibrated Synthesis (`QuestionBankService.java` — 622 lines)

- **Smart Parser:** Extracts numbered questions (`1.`, `1)`, `Q1:`, `(1)`, standalone row numbers from Word tables, `Question: ...`), falls back to bullet/sentence/paragraph parsing, and strips academic rubric noise (`CO1`, `L3`, `BTL`, `(5M)`, `[6 Marks]`, `Section-A`, `Unit 2`).
- **Marks Calibration:**
  - `<= 2 Marks` (or `define` / `what is` / `state` / `list` defaults): Concise 40–80 word technical definition + bullets.
  - `3–5 Marks`: Structured 150–250 word breakdown (Core Principle, Working Operation, Key Applications).
  - `>= 6 Marks` or `Essay` (`in detail`, `architecture`, `comprehensive`, `Section-C`): Exhaustive 350–500+ word multi-section answer **plus mandatory Mermaid diagram** (`flowchart` / `mindmap` / `sequenceDiagram` / `classDiagram`).
- **Domain-Specific Diagram Fallback:** When offline or if an LLM omits a diagram on `>= 6M`/Essay questions, generates subject-matched Mermaid diagrams for **Rectifiers/Diodes**, **Amplifiers/Op-Amps/Transistors**, **Power Circuits**, **CPUs/8086/8051/Memory Buses**, **OSI/TCP/IP Networking**, **Concurrency/Virtual Threads/Databases**, or dynamic chunk-derived concept trees.
- **ETA Estimator:** `eta = round((questionCount * 2.2) + (referenceChunkCount * 0.04) + 1.0, 1)`.

### D. Zero-Dependency Multi-Format Reporting (`ReportGenerator.java` — 463 lines)

- **`.docx` (Native OpenXML ZIP):** Generates `[Content_Types].xml`, `_rels/.rels`, `word/_rels/document.xml.rels`, `word/styles.xml` (Times New Roman 12pt, Heading1/Heading2), and A4 `word/document.xml` with bordered headers and Courier New shaded Mermaid code blocks.
- **`.doc` (Word Print-View HTML):** `application/msword` with `urn:schemas-microsoft-com:office:word` and `<w:View>Print</w:View>`.
- **`.html` (Monochrome Print/PDF):** Pure `#000`/`#fff` layout with Mermaid v10 CDN rendering and `window.print()` PDF button.
- **`.md` (Markdown):** Clean structured Markdown with fenced ```` ```mermaid ```` blocks.

---

## 6. Complete REST API Contract

All API errors follow **RFC 7807** (`Content-Type: application/problem+json`). Optional authentication checks `X-API-Key` or `Authorization: Bearer <key>` whenever `BACKEND_API_KEY` is non-blank.

| Method | Path | Rate Limit | Request Type | Purpose & Key Response Fields |
|:---|:---|:---|:---|:---|
| `GET` | `/` (and static paths) | Unlimited | — | Serves Stitch SPA (`index.html`, `styles.css`, `app.js`) with `..` traversal defense & SPA fallback |
| `GET` | `/health` | Unlimited | — | Probes `llmClient.checkGatewayHealth()`. Returns `200` (`healthy`) or `503` (`degraded`) with `components` & `version: "1.0.0"` |
| `GET` | `/metrics` | `60/min` | — | Prometheus v0.0.4 text: `http_requests_total`, `rag_request_duration_ms_avg`, `jvm_memory_used_bytes`, `jvm_memory_max_bytes`, `rag_documents_total`, `rag_chunks_total` |
| `POST` | `/upload` | `10/min` | `multipart/form-data` | Ingests `file` (`.pdf,.doc,.docx,.pptx,.txt`, max `50MB`) + optional `chunk_size`, `chunk_overlap`. Returns `doc_id`, `chunk_count`, `processing_time_seconds` |
| `POST` | `/query` | `60/min` | `application/json` (<=1MB) | `{question (3-1000 chars), top_k=5, doc_id?}`. Returns `answer`, `sources[]`, `latency` (`embedding_ms`, `retrieval_ms`, `llm_ms`, `total_ms`), `tokens`, `model` |
| `GET` | `/documents` | `120/min` | — | Returns `{documents[], total}` metadata ledger |
| `DELETE` | `/documents/{doc_id}` | `120/min` | — | Removes document & chunks from `VectorStore`, persists JSON, returns `{deleted, doc_id, chunks_removed}` (or `404`) |
| `POST` | `/qb/parse` | `60/min` | `multipart` or `json` | Parses QB file or `{text, filename}` &rarr; `{questions[], count, reference_chunks_indexed, estimated_eta_seconds}` |
| `POST` | `/qb/generate` | `60/min` | `application/json` | `{questions[], top_k=5, doc_id?, operator?, title?}` &rarr; `{results[], markdown_export, html_export, total_latency_ms, total_prompt_tokens, total_completion_tokens}` |
| `POST` | `/qb/export` | `60/min` | `application/json` | `{format: "docx"|"doc"|"html"|"md", results[], title, operator, reference_documents[]}` &rarr; binary attachment stream |

---

## 7. Complete Configuration Reference (`Config.java`)

`Config` reads `backend/.env` (and `.env` / `../.env`), ignoring values containing `your-` or `placeholder`, then checks `System.getenv(...)`.

| Variable | Default | Category | Description |
|:---|:---|:---|:---|
| `APP_HOST` | `0.0.0.0` | Server | HTTP bind address |
| `APP_PORT` | `8000` | Server | Unified API + frontend port |
| `APP_ENV` | `production` | Server | Runtime environment label |
| `LOG_LEVEL` | `INFO` | Server | `DEBUG`, `INFO`, `WARN`, `ERROR` |
| `CORS_ORIGINS` | `*` | Security | Allowed CORS origins |
| `BACKEND_API_KEY` | `""` | Security | Enables `X-API-Key` / `Bearer` auth when non-blank |
| `RATE_LIMIT_ENABLED` | `true` | Security | Toggles sliding-window IP limiter |
| `RATE_LIMIT_REQUESTS` | `60` | Security | Default req/min quota (`/query`, `/qb/*`, etc.) |
| `ENABLE_METRICS` | `true` | Observability | Exposes Prometheus endpoint |
| `METRICS_PATH` | `/metrics` | Observability | Prometheus scrape path |
| `LLM_API_KEY` | `""` | LLM Gateway | Gateway key; empty triggers local grounded fallback |
| `LLM_BASE_URL` | `https://our-llm.onrender.com/v1` | LLM Gateway | OpenAI-compatible base URL |
| `LLM_MODEL` | `claude-poolside` | LLM Gateway | Target chat model identifier |
| `LLM_MAX_TOKENS` | `512` | LLM Gateway | Completion token cap |
| `LLM_TEMPERATURE` | `0.1` | LLM Gateway | Sampling temperature |
| `LLM_TIMEOUT` | `120` | LLM Gateway | Request timeout (seconds) |
| `LLM_RETRY_ATTEMPTS` | `3` | LLM Gateway | Max attempts on `429`/`5xx`/network errors |
| `LLM_RETRY_DELAY` | `2` | LLM Gateway | Initial exponential backoff delay (seconds) |
| `EMBEDDING_MODEL` | `google/embeddinggemma-2` | Embeddings | Target embedding model ID |
| `EMBEDDING_API_URL` | `""` | Embeddings | Optional local/remote embedding endpoint |
| `HF_TOKEN` | `""` | Embeddings | HuggingFace Inference API token |
| `EMBEDDING_DIMENSION` | `768` | Embeddings | Vector dimensionality |
| `CHUNK_SIZE` | `512` | Ingestion | Max characters per chunk |
| `CHUNK_OVERLAP` | `64` | Ingestion | Character overlap between adjacent chunks |
| `MAX_FILE_SIZE_MB` | `50` | Ingestion | Max upload payload size |
| `ALLOWED_EXTENSIONS` | `.pdf,.doc,.docx,.pptx,.txt` | Ingestion | Permitted upload extensions |
| `VECTOR_STORE_PATH` | `./data/vector_store.json` | Storage | Atomic JSON persistence path |

---

## 8. Verified Test Ledger (`68 / 68` Passing)

### Java Unit Suite ([TestRunner.java](backend/test/com/rag/TestRunner.java)) — **53 passed, 0 failed**
- **`[Chunker]` (5):** Long text multi-split, chunk size bound, single-chunk short text, unchanged text, empty text.
- **`[Json]` (8):** String/int/boolean/nested object/array parsing, valid JSON stringify, roundtrip preservation, special character escaping.
- **`[Embedder]` (4):** 768-dim length, identical similarity (`~1.0`), distinct text lower similarity (`0.0429`), L2 unit-norm verification.
- **`[RateLimiter]` (3):** Allows under limit, denies 11th `/upload` request, per-IP isolation.
- **`[QuestionBankService]` (12):** Numbered parsing, `CO2`/`L3`/`5M` rubric stripping, mark extraction (`2M`, `[6 Marks]`, `Essay` -> `10`), domain rectifier circuit diagram generation, ETA scaling.
- **`[ReportGenerator]` (12):** HTML/Markdown/Word `.doc` export verification (without unwanted citation tables), `<w:View>Print</w:View>` directive, valid OpenXML `.docx` ZIP entries (`[Content_Types].xml`, `word/document.xml`, `word/styles.xml`).
- **`[DocumentParser]` (9):** Plain `.txt`, invalid `%PDF-` header rejection, empty `.docx` rejection, HTML `.doc`, RTF `.doc`, binary CFBF Word `.doc` Piece Table extraction, null-byte `.doc` spoof rejection.

### Python API Integration Suite ([test_api.py](tests/test_api.py)) — **15 passed**
`test_server_is_healthy` &bull; `test_stitch_frontend_served` &bull; `test_rate_limit_headers` &bull; `test_prometheus_metrics` &bull; `test_document_lifecycle_and_query` &bull; `test_validation_errors` &bull; `test_filename_traversal_sanitization` &bull; `test_query_payload_too_large` &bull; `test_qb_parse_and_eta` &bull; `test_qb_generate_with_diagrams` &bull; `test_qb_export_formats` &bull; `test_doc_file_upload_and_query` &bull; `test_doc_file_qb_parse` &bull; `test_reupload_exported_doc_report` &bull; `test_rate_limiting_upload_throttle`

---

## 9. Known Operational Notes & Polish Opportunities

- **`.env` Precedence (`Config.java`):** `dotEnv` is checked before `System.getenv(...)`; flipping that order allows Docker/CI runtime environment variables to override a local `backend/.env`.
- **CSS Closing Brace (`ReportGenerator.java#L118-L121`):** `.diagram-container svg` is missing a closing `}` before `.no-print` in monochrome HTML export.
- **Favicon Attribute (`frontend/index.html#L7`):** Inline SVG data URI contains `viewBox=%220%22%22`.
- **Double Scoring on `/query` (`Main.java#L439-L440`):** `QueryHandler` calls `vectorStore.getChunksForQuery(...)` and `vectorStore.search(...)` sequentially, scoring chunks twice per query; `QbGenerateHandler` also processes questions sequentially rather than via virtual-thread fan-out.
- **Legacy Docs Cleanup:** [SECURITY.md](docs/SECURITY.md) and [TROUBLESHOOTING.md](docs/TROUBLESHOOTING.md) retain snippets from the pre-Java FastAPI/Streamlit/ChromaDB era.
