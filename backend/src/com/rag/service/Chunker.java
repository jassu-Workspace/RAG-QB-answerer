package com.rag.service;

import java.util.ArrayList;
import java.util.List;

/**
 * Recursive character text splitter with configurable size and overlap.
 */
public class Chunker {

    public static List<String> chunkText(String text, int chunkSize, int chunkOverlap) {
        List<String> chunks = new ArrayList<>();
        if (text == null || text.isBlank()) return chunks;

        text = text.trim();
        if (text.length() <= chunkSize) {
            chunks.add(text);
            return chunks;
        }

        int step = Math.max(1, chunkSize - chunkOverlap);
        int pos = 0;

        while (pos < text.length()) {
            int end = Math.min(pos + chunkSize, text.length());

            // If not at end of text, find a clean separator boundary near the end
            if (end < text.length()) {
                int boundary = findBoundary(text, pos, end);
                if (boundary > pos + (chunkSize / 2)) {
                    end = boundary;
                }
            }

            String chunk = text.substring(pos, end).trim();
            if (!chunk.isEmpty()) {
                chunks.add(chunk);
            }

            if (end >= text.length()) break;
            pos += step;
            if (pos >= text.length()) break;
        }

        return chunks;
    }

    private static int findBoundary(String text, int start, int end) {
        String window = text.substring(start, end);
        int idx = window.lastIndexOf("\n\n");
        if (idx != -1) return start + idx + 2;

        idx = window.lastIndexOf("\n");
        if (idx != -1) return start + idx + 1;

        idx = window.lastIndexOf(". ");
        if (idx != -1) return start + idx + 2;

        idx = window.lastIndexOf(" ");
        if (idx != -1) return start + idx + 1;

        return end;
    }
}
