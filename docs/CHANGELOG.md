# Changelog

All notable changes to this project will be documented in this file.

Format based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).

## [2.0.0] - 2026-10-10

### Changed
- **Elimination of Streamlit**: Completely eliminated Python/Streamlit frontend runtime dependency. The application runtime now requires zero Python processes.
- **Single-Port Unified Execution**: Java 21 `HttpServer` serves both the REST API and the static web console at `http://localhost:8000` via Virtual Threads.
- **Docker Compose Simplified**: Replaced multi-container setup with single-container Java 21 image bundling static frontend assets.

### Added
- **Stitch Web Console**: Responsive single-page application built using Stitch MCP's *Synthetic Intelligence Matrix* design system (`frontend/index.html`, `frontend/styles.css`, `frontend/app.js`).
- **Complete UI-to-Backend Mapping**:
  - Live pulse health beacon polling `/health`.
  - Real-time Prometheus telemetry pills (JVM heap, total chunks, total requests) polling `/metrics`.
  - Document Ingestion Hub with drag-and-drop dropzone, chunk size/overlap sliders, and multipart upload progress.
  - Knowledge Ledger table with active chunk counts, upload timestamps, and deletion triggers (`DELETE /documents/{id}`).
  - Conversational Q&A Assistant with document filtering, Top-K control, latency telemetry badges, and collapsible source cards with similarity scores.
- **Laptop-Native Automation**:
  - `.\i.ps1`: 1-click autonomous dependency verification and compilation.
  - `.\s.ps1`: 1-click launch starting Java backend and opening browser to `http://localhost:8000`.
  - `.\t.ps1`: 1-click automated test runner with 100% test pass rate.

## [1.0.0] - 2026-10-10

### Changed
- **Backend Architecture Re-engineering**: Replaced Python/FastAPI with **Java 21 LTS** backend powered by native `com.sun.net.httpserver.HttpServer` and **Virtual Threads** (`Executors.newVirtualThreadPerTaskExecutor()`).
- **Zero Build-Tool Overhead**: Eliminated Maven/Gradle/pip installation bottlenecks; compiles in ~0.3s directly with `javac`.
- **Vector Storage**: Implemented high-performance, in-memory cosine similarity vector index with JSON file persistence, eliminating heavy C++/Rust-dependent ChromaDB overhead.
- **Frontend Streamlining**: Streamlit frontend consolidated into unified state-preserving tabbed dashboard (`st.tabs`).

### Added
- Native Java document parsing for `.txt`, `.docx`, `.pptx`, and `.pdf`.
- Non-streaming LLM Gateway client with exponential backoff and retry mechanism using `java.net.http.HttpClient`.
- RFC 7807 problem details error handling.
- Full API parity for `/health`, `/upload`, `/query`, `/documents`, and `/documents/{doc_id}`.
- Windows & Linux compilation and run scripts (`build.bat`, `run.bat`, `build.sh`, `run.sh`).
