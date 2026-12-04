package com.rag.model;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

public record DocumentInfo(
    String docId,
    String filename,
    String fileType,
    long fileSizeBytes,
    int chunkCount,
    String uploadedAt
) {
    public DocumentInfo(String docId, String filename, String fileType, long fileSizeBytes, int chunkCount) {
        this(docId, filename, fileType, fileSizeBytes, chunkCount, Instant.now().toString());
    }

    public Map<String, Object> toMap() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("doc_id", docId);
        map.put("filename", filename);
        map.put("file_type", fileType);
        map.put("file_size_bytes", fileSizeBytes);
        map.put("chunk_count", chunkCount);
        map.put("uploaded_at", uploadedAt);
        return map;
    }
}
