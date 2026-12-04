# API Reference

Base URL: `http://localhost:8000`

All endpoints return JSON. Errors follow RFC 7807 problem details format.

---

## Health Check

### GET /health

Returns service health status.

**Response 200:**
```json
{
  "status": "healthy",
  "timestamp": "2026-10-08T12:00:00Z",
  "components": {
    "api": "up",
    "embedding_model": "up",
    "vector_store": "up",
    "llm_gateway": "up"
  },
  "version": "1.0.0"
}
```

**Response 503 (degraded):**
```json
{
  "status": "degraded",
  "timestamp": "2026-10-08T12:00:00Z",
  "components": {
    "api": "up",
    "embedding_model": "up",
    "vector_store": "up",
    "llm_gateway": "down"
  },
  "version": "1.0.0"
}
```

---

## Upload Document

### POST /upload

Upload and process a document for RAG ingestion.

**Content-Type:** `multipart/form-data`

**Parameters:**

| Name | Type | Required | Description |
|------|------|----------|-------------|
| file | File | Yes | Document file (PDF, DOC, DOCX, PPTX, TXT) |
| chunk_size | int | No | Override default chunk size (default: 512) |
| chunk_overlap | int | No | Override default overlap (default: 64) |

**Request:**
```bash
curl -X POST http://localhost:8000/upload \
  -F "file=@question_bank.pdf" \
  -F "chunk_size=512" \
  -F "chunk_overlap=64"
```

**Response 200:**
```json
{
  "doc_id": "550e8400-e29b-41d4-a716-446655440000",
  "filename": "question_bank.pdf",
  "file_size_bytes": 128000,
  "file_type": "application/pdf",
  "text_length_chars": 45000,
  "text_length_words": 7500,
  "chunk_count": 120,
  "chunk_size": 512,
  "chunk_overlap": 64,
  "processing_time_seconds": 3.42,
  "uploaded_at": "2026-10-08T12:00:00Z"
}
```

**Error 415 (unsupported type):**
```json
{
  "detail": "Unsupported file type: .csv. Supported: .pdf, .doc, .docx, .pptx, .txt"
}
```

**Error 413 (file too large):**
```json
{
  "detail": "File too large: 75.5MB. Maximum: 50MB"
}
```

**Error 422 (empty document):**
```json
{
  "detail": "No extractable text found in document"
}
```

---

## Query (RAG)

### POST /query

Ask a question and get an answer grounded in uploaded documents.

**Content-Type:** `application/json`

**Request Body:**

| Field | Type | Required | Default | Description |
|-------|------|----------|---------|-------------|
| question | string | Yes | - | Question (3-1000 chars) |
| top_k | int | No | 5 | Number of chunks to retrieve (1-20) |
| doc_id | string | No | null | Restrict search to specific document |

**Request:**
```bash
curl -X POST http://localhost:8000/query \
  -H "Content-Type: application/json" \
  -d '{
    "question": "What is the time complexity of quicksort?",
    "top_k": 5
  }'
```

**Response 200:**
```json
{
  "answer": "Quicksort has an average-case time complexity of O(n log n) and a worst-case complexity of O(n²). The worst case occurs when the pivot selection consistently picks the smallest or largest element, leading to unbalanced partitions.",
  "sources": [
    {
      "chunk_id": "550e8400-e29b-41d4-a716-446655440000_42",
      "source_file": "question_bank.pdf",
      "chunk_index": 42,
      "similarity_score": 0.87,
      "text_preview": "What is the time complexity of quicksort in the average and worst case? Quicksort has an average-case..."
    },
    {
      "chunk_id": "550e8400-e29b-41d4-a716-446655440000_43",
      "source_file": "question_bank.pdf",
      "chunk_index": 43,
      "similarity_score": 0.82,
      "text_preview": "Explain the merge sort algorithm and its complexity. Merge sort is a divide-and-conquer algorithm..."
    }
  ],
  "latency": {
    "embedding_ms": 45,
    "retrieval_ms": 8,
    "llm_ms": 2340,
    "total_ms": 2393
  },
  "tokens": {
    "prompt_tokens": 2755,
    "completion_tokens": 128,
    "total_tokens": 2883
  },
  "model": "poolside/laguna-s-2.1:free",
  "retrieved_chunks": 5,
  "question": "What is the time complexity of quicksort?"
}
```

**Error 400 (invalid question):**
```json
{
  "detail": "Question must be between 3 and 1000 characters"
}
```

**Error 504 (LLM timeout):**
```json
{
  "detail": "LLM gateway timeout after 120s"
}
```

---

## List Documents

### GET /documents

List all uploaded documents with metadata.

**Response 200:**
```json
{
  "documents": [
    {
      "doc_id": "550e8400-e29b-41d4-a716-446655440000",
      "filename": "question_bank.pdf",
      "file_type": "application/pdf",
      "file_size_bytes": 128000,
      "chunk_count": 120,
      "uploaded_at": "2026-10-08T12:00:00Z"
    },
    {
      "doc_id": "660e8400-e29b-41d4-a716-446655440001",
      "filename": "reference_notes.docx",
      "file_type": "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
      "file_size_bytes": 45000,
      "chunk_count": 38,
      "uploaded_at": "2026-10-08T12:05:00Z"
    }
  ],
  "total": 2
}
```

---

## Delete Document

### DELETE /documents/{doc_id}

Delete a document and all its chunks from the vector store.

**Response 200:**
```json
{
  "deleted": true,
  "doc_id": "550e8400-e29b-41d4-a716-446655440000",
  "chunks_removed": 120
}
```

**Error 404:**
```json
{
  "detail": "Document not found: 550e8400-e29b-41d4-a716-446655440000"
}
```

---

## Question Bank (QB) Workflows

### POST /qb/parse

Parse Question Bank documents or raw text, extracting individual numbered/structured questions and calculating dynamic ETA.

**Content-Type:** `multipart/form-data` or `application/json`

**JSON Body (Optional):**
```json
{
  "text": "1. What is quantum entanglement?\n2. How do qubits store superposition?",
  "filename": "quantum_qb.txt"
}
```

**Response 200:**
```json
{
  "questions": [
    {
      "index": 1,
      "id": "q_1",
      "text": "What is quantum entanglement?",
      "category": "Definition"
    },
    {
      "index": 2,
      "id": "q_2",
      "text": "How do qubits store superposition?",
      "category": "Process"
    }
  ],
  "count": 2,
  "filename": "quantum_qb.txt",
  "reference_chunks_indexed": 15,
  "reference_docs_indexed": 2,
  "estimated_eta_seconds": 6.0
}
```

---

### POST /qb/generate

Synthesizes comprehensive grounded answers and visual Mermaid concept diagrams for all questions in the QB against uploaded reference documents.

**Content-Type:** `application/json`

**Request Body:**
```json
{
  "questions": [
    { "index": 1, "text": "What is quantum entanglement?" }
  ],
  "title": "Quantum Computing Synthesis Report",
  "operator": "Alex Rivera",
  "top_k": 5
}
```

**Response 200:**
```json
{
  "title": "Quantum Computing Synthesis Report",
  "operator": "Alex Rivera",
  "question_count": 1,
  "results": [
    {
      "index": 1,
      "question": "What is quantum entanglement?",
      "answer": "Quantum entanglement is a physical phenomenon...",
      "diagram_type": "flowchart",
      "diagram_syntax": "flowchart TD\n  Q[\"Entanglement\"] --> A[\"Correlated States\"]\n  Q --> B[\"EPR Paradox\"]",
      "sources": [
        {
          "chunk_id": "c_0",
          "source_file": "quantum_physics.pdf",
          "chunk_index": 3,
          "similarity_score": 0.884,
          "text_preview": "Entanglement occurs when a group of particles..."
        }
      ],
      "latency_ms": 1420,
      "prompt_tokens": 512,
      "completion_tokens": 180,
      "total_tokens": 692
    }
  ],
  "markdown_export": "# Quantum Computing Synthesis Report...",
  "html_export": "<!DOCTYPE html>...",
  "reference_documents": ["quantum_physics.pdf"],
  "total_latency_ms": 1450,
  "total_prompt_tokens": 512,
  "total_completion_tokens": 180
}
```

---

### POST /qb/export

Generates and streams the dedicated minimalist black-and-white synthesis document.

**Content-Type:** `application/json`

**Parameters:**
- `format`: `"md"` (Markdown), `"html"` (Monochrome Print-Ready HTML/PDF), or `"doc"` (Microsoft Word HTML)
- `title`: Document title
- `operator`: Session operator name
- `results`: List of synthesized question results
- `reference_documents`: List of source filenames

**Response 200:** File stream with appropriate `Content-Disposition: attachment` header.

---

## Error Response Format

All errors follow RFC 7807:

```json
{
  "type": "https://tools.ietf.org/html/rfc9110#section-15.5.1",
  "title": "Internal Server Error",
  "status": 500,
  "detail": "LLM gateway returned 503",
  "instance": "/query",
  "timestamp": "2026-10-08T12:00:00Z"
}
```

---

## Rate Limits

| Endpoint | Limit |
|----------|-------|
| /upload | 10 requests/minute |
| /query | 60 requests/minute |
| /qb/parse | 60 requests/minute |
| /qb/generate | 20 requests/minute |
| /qb/export | 60 requests/minute |
| /documents | 120 requests/minute |
| /health | Unlimited |

Rate limit headers included in all responses:
```
X-RateLimit-Limit: 60
X-RateLimit-Remaining: 58
X-RateLimit-Reset: 1701234567
```
