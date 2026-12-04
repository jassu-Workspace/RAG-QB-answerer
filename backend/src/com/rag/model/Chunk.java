package com.rag.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public record Chunk(
    String chunkId,
    String docId,
    String sourceFile,
    int chunkIndex,
    String text,
    float[] embedding
) {
    public Map<String, Object> toMap() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("chunk_id", chunkId);
        map.put("doc_id", docId);
        map.put("source_file", sourceFile);
        map.put("chunk_index", chunkIndex);
        map.put("text", text);
        if (embedding != null) {
            List<Float> embList = new ArrayList<>(embedding.length);
            for (float f : embedding) embList.add(f);
            map.put("embedding", embList);
        }
        return map;
    }

    @SuppressWarnings("unchecked")
    public static Chunk fromMap(Map<String, Object> map) {
        String chunkId = (String) map.get("chunk_id");
        String docId = (String) map.get("doc_id");
        String sourceFile = (String) map.get("source_file");
        int chunkIndex = ((Number) map.get("chunk_index")).intValue();
        String text = (String) map.get("text");
        List<Object> embList = (List<Object>) map.get("embedding");
        float[] emb = null;
        if (embList != null) {
            emb = new float[embList.size()];
            for (int i = 0; i < embList.size(); i++) {
                emb[i] = ((Number) embList.get(i)).floatValue();
            }
        }
        return new Chunk(chunkId, docId, sourceFile, chunkIndex, text, emb);
    }
}
