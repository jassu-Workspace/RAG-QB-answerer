package com.rag.model;

import java.util.LinkedHashMap;
import java.util.Map;

public record Source(
    String chunkId,
    String sourceFile,
    int chunkIndex,
    double similarityScore,
    String textPreview
) {
    public Map<String, Object> toMap() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("chunk_id", chunkId);
        map.put("source_file", sourceFile);
        map.put("chunk_index", chunkIndex);
        map.put("similarity_score", Math.round(similarityScore * 1000.0) / 1000.0);
        map.put("text_preview", textPreview);
        return map;
    }
}
