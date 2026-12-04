import pytest
import requests
import io
import time

import os

BASE_URL = os.environ.get("BASE_URL", "http://localhost:8000")

def wait_for_server(timeout=30):
    start = time.time()
    while time.time() - start < timeout:
        try:
            r = requests.get(f"{BASE_URL}/health", timeout=1)
            if r.status_code in [200, 503]:
                return True
        except Exception:
            time.sleep(0.5)
    return False

def test_server_is_healthy():
    assert wait_for_server(), "Backend did not start in time"
    res = requests.get(f"{BASE_URL}/health")
    assert res.status_code in [200, 503]
    data = res.json()
    assert data["status"] in ["healthy", "degraded"]
    assert data["version"] == "1.0.0"
    assert "components" in data
    assert data["components"]["api"] == "up"
    assert data["components"]["embedding_model"] == "up"
    assert data["components"]["vector_store"] == "up"

def test_stitch_frontend_served():
    res = requests.get(f"{BASE_URL}/")
    assert res.status_code == 200
    assert "text/html" in res.headers.get("Content-Type", "")
    assert "AI Answerer Platform" in res.text
    assert "styles.css" in res.text
    assert "app.js" in res.text

def test_rate_limit_headers():
    res = requests.get(f"{BASE_URL}/documents")
    assert res.status_code == 200
    assert "X-RateLimit-Limit" in res.headers
    assert "X-RateLimit-Remaining" in res.headers
    assert "X-RateLimit-Reset" in res.headers

def test_prometheus_metrics():
    res = requests.get(f"{BASE_URL}/metrics")
    assert res.status_code == 200
    assert "text/plain" in res.headers["Content-Type"]
    text = res.text
    assert "http_requests_total" in text
    assert "jvm_memory_used_bytes" in text
    assert "rag_documents_total" in text
    assert "rag_chunks_total" in text

def test_document_lifecycle_and_query():
    # 1. Upload sample text document
    sample_text = (
        "Retrieval-Augmented Generation (RAG) is a technique for enhancing AI models "
        "by retrieving external knowledge from documents before generating answers. "
        "Java 21 introduces Virtual Threads as part of Project Loom to support lightweight concurrency. "
        "EmbeddingGemma 2 is a 768-dimensional embedding model developed by Google."
    )
    files = {"file": ("rag_overview.txt", io.BytesIO(sample_text.encode("utf-8")), "text/plain")}
    data = {"chunk_size": "128", "chunk_overlap": "32"}

    up_res = requests.post(f"{BASE_URL}/upload", files=files, data=data)
    assert up_res.status_code == 200, f"Upload failed: {up_res.text}"
    up_data = up_res.json()
    assert "doc_id" in up_data
    doc_id = up_data["doc_id"]
    assert up_data["filename"] == "rag_overview.txt"
    assert up_data["chunk_count"] > 0

    # 2. List documents and verify presence
    list_res = requests.get(f"{BASE_URL}/documents")
    assert list_res.status_code == 200
    docs = list_res.json().get("documents", [])
    assert any(d["doc_id"] == doc_id for d in docs)

    # 3. Query the document
    q_payload = {
        "question": "What is EmbeddingGemma 2 and how many dimensions does it have?",
        "top_k": 3,
        "doc_id": doc_id
    }
    q_res = requests.post(f"{BASE_URL}/query", json=q_payload)
    assert q_res.status_code == 200, f"Query failed: {q_res.text}"
    q_data = q_res.json()
    assert "answer" in q_data
    assert len(q_data["sources"]) > 0
    assert "latency" in q_data
    assert "embedding_ms" in q_data["latency"]
    assert "total_ms" in q_data["latency"]
    assert "tokens" in q_data

    # 4. Delete the document
    del_res = requests.delete(f"{BASE_URL}/documents/{doc_id}")
    assert del_res.status_code == 200
    assert del_res.json()["deleted"] is True

    # 5. Verify deletion
    list_res_after = requests.get(f"{BASE_URL}/documents")
    docs_after = list_res_after.json().get("documents", [])
    assert not any(d["doc_id"] == doc_id for d in docs_after)

def test_validation_errors():
    # Test invalid short question
    bad_q = requests.post(f"{BASE_URL}/query", json={"question": "hi"})
    assert bad_q.status_code == 400
    assert "Question must be between 3 and 1000 characters" in bad_q.text

    # Test unsupported file extension
    files = {"file": ("test.xyz", io.BytesIO(b"binary"), "application/octet-stream")}
    bad_up = requests.post(f"{BASE_URL}/upload", files=files)
    assert bad_up.status_code == 415

    # Test deleting non-existent doc
    bad_del = requests.delete(f"{BASE_URL}/documents/non-existent-doc-id")
    assert bad_del.status_code == 404

def test_filename_traversal_sanitization():
    # Uploading a document with path traversal characters must be sanitized to base filename
    files = {"file": ("../../sanitized_test.txt", io.BytesIO(b"Path traversal security test content."), "text/plain")}
    res = requests.post(f"{BASE_URL}/upload", files=files)
    assert res.status_code == 200
    data = res.json()
    assert data["filename"] == "sanitized_test.txt"
    # Clean up document
    requests.delete(f"{BASE_URL}/documents/{data['doc_id']}")

def test_query_payload_too_large():
    # Sending query payload > 1MB must be rejected with HTTP 413 Payload Too Large
    huge_payload = {"question": "What is RAG?", "extra_padding": "A" * (1024 * 1024 + 100)}
    res = requests.post(f"{BASE_URL}/query", json=huge_payload)
    assert res.status_code == 413
    assert "Payload Too Large" in res.text

def test_qb_parse_and_eta():
    # Test parsing Question Bank from JSON text
    qb_payload = {
        "text": "1. What is Project Loom and how does it implement Virtual Threads?\n2. How does EmbeddingGemma 2 perform dense vector retrieval?\n3. Why is cosine similarity used in vector spaces?",
        "filename": "sample_qb.txt"
    }
    res = requests.post(f"{BASE_URL}/qb/parse", json=qb_payload)
    assert res.status_code == 200
    data = res.json()
    assert data["count"] == 3
    assert len(data["questions"]) == 3
    assert "Project Loom" in data["questions"][0]["text"]
    assert "estimated_eta_seconds" in data
    assert data["estimated_eta_seconds"] > 0

def test_qb_generate_with_diagrams():
    # 1. Upload a reference document
    ref_text = (
        "Project Loom introduces Virtual Threads in Java 21 to enable high-throughput lightweight concurrency. "
        "EmbeddingGemma 2 produces 768-dimensional normalized dense vectors for semantic text search. "
        "Cosine similarity measures the angle between normalized vectors to rank relevant context."
    )
    files = {"file": ("ref_knowledge.txt", io.BytesIO(ref_text.encode("utf-8")), "text/plain")}
    up = requests.post(f"{BASE_URL}/upload", files=files)
    assert up.status_code == 200
    doc_id = up.json()["doc_id"]

    try:
        # 2. Call /qb/generate
        gen_payload = {
            "questions": [
                {"index": 1, "text": "How does Project Loom enable high-throughput concurrency?"},
                {"index": 2, "text": "What dimensionality does EmbeddingGemma 2 produce?"}
            ],
            "title": "Test Synthesis Report",
            "operator": "Test Operator"
        }
        gen_res = requests.post(f"{BASE_URL}/qb/generate", json=gen_payload)
        assert gen_res.status_code == 200
        gen_data = gen_res.json()
        assert gen_data["question_count"] == 2
        assert len(gen_data["results"]) == 2

        # Check answers and diagram generation
        for r in gen_data["results"]:
            assert "answer" in r and len(r["answer"]) > 0
            assert "diagram_syntax" in r and len(r["diagram_syntax"]) > 0
            assert ("flowchart" in r["diagram_syntax"] or "graph" in r["diagram_syntax"] or "mindmap" in r["diagram_syntax"])
            assert "sources" in r

        assert "markdown_export" in gen_data
        assert "```mermaid" in gen_data["markdown_export"]
        assert "html_export" in gen_data
        assert "class=\"mermaid\"" in gen_data["html_export"]
    finally:
        requests.delete(f"{BASE_URL}/documents/{doc_id}")

def test_qb_export_formats():
    results_payload = [
        {
            "index": 1,
            "question": "What is Project Loom?",
            "answer": "Project Loom introduces Virtual Threads to Java 21.",
            "diagram_type": "flowchart",
            "diagram_syntax": "flowchart TD\n  A[Loom] --> B[Virtual Threads]",
            "sources": []
        }
    ]

    # 1. Export Markdown
    md_res = requests.post(f"{BASE_URL}/qb/export", json={"format": "md", "results": results_payload, "title": "Report"})
    assert md_res.status_code == 200
    assert "text/markdown" in md_res.headers.get("Content-Type", "")
    assert "# Report" in md_res.text
    assert "```mermaid" in md_res.text
    assert "Reference Citations" not in md_res.text

    # 2. Export Monochrome HTML
    html_res = requests.post(f"{BASE_URL}/qb/export", json={"format": "html", "results": results_payload, "title": "Report"})
    assert html_res.status_code == 200
    assert "text/html" in html_res.headers.get("Content-Type", "")
    assert "<!DOCTYPE html>" in html_res.text
    assert "mermaid" in html_res.text
    assert "Reference Citations" not in html_res.text

    # 3. Export Word Doc
    doc_res = requests.post(f"{BASE_URL}/qb/export", json={"format": "doc", "results": results_payload, "title": "Report"})
    assert doc_res.status_code == 200
    assert "application/msword" in doc_res.headers.get("Content-Type", "")
    assert "urn:schemas-microsoft-com:office:word" in doc_res.text
    assert "Print" in doc_res.text
    assert "Reference Citations" not in doc_res.text

    # 4. Export Native Word OpenXML DOCX
    docx_res = requests.post(f"{BASE_URL}/qb/export", json={"format": "docx", "results": results_payload, "title": "Report"})
    assert docx_res.status_code == 200
    assert "application/vnd.openxmlformats-officedocument.wordprocessingml.document" in docx_res.headers.get("Content-Type", "")
    assert len(docx_res.content) > 500
    import zipfile
    with zipfile.ZipFile(io.BytesIO(docx_res.content)) as zf:
        namelist = zf.namelist()
        assert "[Content_Types].xml" in namelist
        assert "word/document.xml" in namelist
        assert "word/styles.xml" in namelist

def test_doc_file_upload_and_query():
    # 1. Upload a Word .doc reference document
    doc_content = (
        "<html xmlns:w='urn:schemas-microsoft-com:office:word'><body>"
        "<h1>Project Loom Architecture</h1>"
        "<p>Project Loom brings lightweight virtual threads to Java 21 to dramatically reduce the cost of concurrent tasks.</p>"
        "<p>EmbeddingGemma 2 produces 768-dimensional normalized dense vectors for semantic document indexing.</p>"
        "</body></html>"
    )
    files = {"file": ("project_loom_overview.doc", io.BytesIO(doc_content.encode("utf-8")), "application/msword")}
    up_res = requests.post(f"{BASE_URL}/upload", files=files, data={"chunk_size": "256", "chunk_overlap": "32"})
    assert up_res.status_code == 200, f"Upload failed: {up_res.text}"
    up_data = up_res.json()
    assert "doc_id" in up_data
    doc_id = up_data["doc_id"]
    assert up_data["filename"] == "project_loom_overview.doc"
    assert up_data["file_type"] == "application/msword"
    assert up_data["chunk_count"] > 0

    try:
        # 2. Query the uploaded .doc document
        q_res = requests.post(f"{BASE_URL}/query", json={
            "question": "What is the dimensionality of EmbeddingGemma 2 vectors?",
            "top_k": 2,
            "doc_id": doc_id
        })
        assert q_res.status_code == 200
        q_data = q_res.json()
        assert "answer" in q_data
        assert len(q_data["sources"]) > 0
        assert q_data["sources"][0]["source_file"] == "project_loom_overview.doc"
    finally:
        # Clean up
        requests.delete(f"{BASE_URL}/documents/{doc_id}")

def test_doc_file_qb_parse():
    # Upload a Word .doc question bank file
    qb_doc = (
        "<html xmlns:w='urn:schemas-microsoft-com:office:word'><body>"
        "<p>1. How do virtual threads improve I/O-bound concurrency?</p>"
        "<p>2. What is cosine similarity in vector search?</p>"
        "</body></html>"
    )
    files = {"file": ("exam_questions.doc", io.BytesIO(qb_doc.encode("utf-8")), "application/msword")}
    res = requests.post(f"{BASE_URL}/qb/parse", files=files)
    assert res.status_code == 200
    data = res.json()
    assert data["count"] == 2
    assert len(data["questions"]) == 2
    assert "virtual threads" in data["questions"][0]["text"].lower()

def test_reupload_exported_doc_report():
    # Export a report as .doc and verify it can be re-uploaded as a reference document
    results_payload = [
        {
            "index": 1,
            "question": "What is Retrieval-Augmented Generation?",
            "answer": "RAG combines external document retrieval with LLMs for accurate, grounded generation.",
            "diagram_type": "flowchart",
            "diagram_syntax": "flowchart LR\n  A[Query] --> B[Retriever] --> C[Generator]",
            "sources": []
        }
    ]
    doc_export = requests.post(f"{BASE_URL}/qb/export", json={"format": "doc", "results": results_payload, "title": "Exported Synthesis"})
    assert doc_export.status_code == 200

    # Re-upload exported .doc
    files = {"file": ("exported_synthesis.doc", io.BytesIO(doc_export.content), "application/msword")}
    up_res = requests.post(f"{BASE_URL}/upload", files=files)
    assert up_res.status_code == 200
    data = up_res.json()
    assert data["filename"] == "exported_synthesis.doc"
    assert data["file_type"] == "application/msword"
    assert data["chunk_count"] > 0
    requests.delete(f"{BASE_URL}/documents/{data['doc_id']}")

def test_rate_limiting_upload_throttle():
    # /upload limit is 10 requests per minute - runs last to avoid starving other upload tests
    files = {"file": ("mini.txt", io.BytesIO(b"Rate limit test document"), "text/plain")}
    throttled = False
    doc_ids_to_clean = []

    for _ in range(12):
        r = requests.post(f"{BASE_URL}/upload", files={"file": ("mini.txt", io.BytesIO(b"Rate limit test document content"), "text/plain")})
        if r.status_code == 200:
            doc_ids_to_clean.append(r.json().get("doc_id"))
        elif r.status_code == 429:
            throttled = True
            assert "Retry-After" in r.headers
            break

    # Clean up any created docs
    for d_id in doc_ids_to_clean:
        if d_id: requests.delete(f"{BASE_URL}/documents/{d_id}")

    assert throttled, "Expected /upload to throttle with HTTP 429 after 10 requests"
