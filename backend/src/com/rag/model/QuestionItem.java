package com.rag.model;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Immutable representation of an individual question extracted from a Question Bank.
 */
public record QuestionItem(
    int index,
    String id,
    String text,
    String category,
    int marks
) {
    public QuestionItem(int index, String id, String text, String category) {
        this(index, id, text, category, 0);
    }

    public Map<String, Object> toMap() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("index", index);
        map.put("id", id);
        map.put("text", text);
        map.put("category", category);
        map.put("marks", marks);
        return map;
    }

    public static QuestionItem fromMap(Map<String, Object> map) {
        int index = ((Number) map.getOrDefault("index", 1)).intValue();
        String id = (String) map.getOrDefault("id", "q_" + index);
        String text = (String) map.getOrDefault("text", "");
        String category = (String) map.getOrDefault("category", "General");
        int marks = map.containsKey("marks") && map.get("marks") instanceof Number ? ((Number) map.get("marks")).intValue() : 0;
        return new QuestionItem(index, id, text, category, marks);
    }
}
