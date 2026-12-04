package com.rag.model;

import java.util.Map;

public record QueryRequest(
    String question,
    int topK,
    String docId
) {
    public static QueryRequest fromMap(Map<String, Object> map) {
        String question = (String) map.get("question");
        int topK = map.containsKey("top_k") && map.get("top_k") != null ? ((Number) map.get("top_k")).intValue() : 5;
        String docId = (String) map.get("doc_id");
        return new QueryRequest(question, topK, docId);
    }
}
