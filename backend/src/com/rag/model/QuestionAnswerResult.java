package com.rag.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Result of synthesizing an answer and visual concept diagram for a question against reference documents.
 */
public record QuestionAnswerResult(
    int index,
    String question,
    String answer,
    String diagramType,
    String diagramSyntax,
    List<Source> sources,
    long latencyMs,
    int promptTokens,
    int completionTokens
) {
    public Map<String, Object> toMap() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("index", index);
        map.put("question", question);
        map.put("answer", answer);
        map.put("diagram_type", diagramType != null ? diagramType : "flowchart");
        map.put("diagram_syntax", diagramSyntax != null ? diagramSyntax : "");
        
        List<Map<String, Object>> srcList = new ArrayList<>();
        if (sources != null) {
            for (Source s : sources) {
                srcList.add(s.toMap());
            }
        }
        map.put("sources", srcList);
        map.put("latency_ms", latencyMs);
        map.put("prompt_tokens", promptTokens);
        map.put("completion_tokens", completionTokens);
        map.put("total_tokens", promptTokens + completionTokens);
        return map;
    }
}
