package com.rag.service;

import com.rag.Config;
import com.rag.util.Json;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Embedding service with first-class support for Google's EmbeddingGemma 2 (768-dim)
 * and resilient local dense fallback.
 * // ponytail: Native HTTP client for EmbeddingGemma 2 with deterministic L2 fallback; upgrade path: local ONNX runtime.
 */
public class Embedder {
    public static final int DIMENSIONS = Config.EMBEDDING_DIMENSION;
    private static final HttpClient httpClient = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(3))
        .build();

    public static float[] embed(String text) {
        if (text == null || text.isBlank()) {
            return new float[DIMENSIONS];
        }

        // 1. Try remote EmbeddingGemma 2 if configured
        float[] remoteVec = tryRemoteEmbeddingGemma(text);
        if (remoteVec != null) {
            return remoteVec;
        }

        // 2. Resilient local deterministic 768-dim L2-normalized dense embedding
        return embedDenseLocal(text);
    }

    private static float[] tryRemoteEmbeddingGemma(String text) {
        String apiUrl = Config.EMBEDDING_API_URL;
        String hfToken = Config.HF_TOKEN;

        if (apiUrl.isBlank() && hfToken.isBlank()) {
            return null; // Local mode
        }

        String targetUrl = !apiUrl.isBlank()
            ? apiUrl
            : "https://api-inference.huggingface.co/models/google/embeddinggemma-2";

        try {
            String payload = Json.stringify(Map.of("inputs", text.length() > 2000 ? text.substring(0, 2000) : text));
            HttpRequest.Builder reqBuilder = HttpRequest.newBuilder()
                .uri(URI.create(targetUrl))
                .header("Content-Type", "application/json")
                .timeout(Duration.ofSeconds(4))
                .POST(HttpRequest.BodyPublishers.ofString(payload));

            if (!hfToken.isBlank()) {
                reqBuilder.header("Authorization", "Bearer " + hfToken);
            }

            HttpResponse<String> resp = httpClient.send(reqBuilder.build(), HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() == 200) {
                Object parsed = Json.parse(resp.body());
                if (parsed instanceof List<?> list && !list.isEmpty()) {
                    // Check if nested [[...]] or single [...]
                    List<?> values = (list.get(0) instanceof List<?> subList) ? subList : list;
                    float[] vec = new float[DIMENSIONS];
                    int len = Math.min(DIMENSIONS, values.size());
                    for (int i = 0; i < len; i++) {
                        Object num = values.get(i);
                        if (num instanceof Number n) {
                            vec[i] = n.floatValue();
                        }
                    }
                    normalize(vec);
                    return vec;
                }
            }
        } catch (Exception e) {
            // Silently fall back to deterministic dense vector
        }
        return null;
    }

    private static float[] embedDenseLocal(String text) {
        float[] vector = new float[DIMENSIONS];
        String[] tokens = text.toLowerCase(Locale.ROOT).split("\\W+");

        for (String token : tokens) {
            if (token.isEmpty()) continue;
            int h1 = Math.abs(token.hashCode());
            int idx1 = h1 % DIMENSIONS;
            vector[idx1] += 1.0f;

            if (token.length() > 2) {
                for (int i = 0; i < token.length() - 1; i++) {
                    int subHash = Math.abs((token.charAt(i) * 31 + token.charAt(i + 1)));
                    int idx2 = subHash % DIMENSIONS;
                    vector[idx2] += 0.5f;
                }
            }
        }

        normalize(vector);
        return vector;
    }

    private static void normalize(float[] vector) {
        double sumSq = 0.0;
        for (float v : vector) {
            sumSq += v * v;
        }
        if (sumSq > 0.0) {
            float norm = (float) Math.sqrt(sumSq);
            for (int i = 0; i < vector.length; i++) {
                vector[i] /= norm;
            }
        }
    }

    public static double cosineSimilarity(float[] a, float[] b) {
        if (a == null || b == null || a.length != b.length) return 0.0;
        double dot = 0.0;
        for (int i = 0; i < a.length; i++) {
            dot += a[i] * b[i];
        }
        return Math.max(0.0, Math.min(1.0, dot));
    }
}
