package com.rag.service;

import com.rag.Config;
import com.rag.util.Json;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.*;

/**
 * Robust LLM client connecting to OpenAI-compatible gateway with exponential backoff, health probe, and offline fallback.
 */
public class LlmClient {
    private final HttpClient httpClient;

    public LlmClient() {
        this.httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(15))
            .build();
    }

    public record GenerationResult(
        String answer,
        String model,
        int promptTokens,
        int completionTokens,
        int totalTokens,
        long latencyMs
    ) {}

    public boolean checkGatewayHealth() {
        if (Config.LLM_API_KEY == null || Config.LLM_API_KEY.isBlank()) {
            return true; // Local fallback mode is operational
        }
        try {
            String probeUrl = Config.LLM_BASE_URL.endsWith("/")
                ? Config.LLM_BASE_URL + "models"
                : Config.LLM_BASE_URL + "/models";
            HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(probeUrl))
                .header("Authorization", "Bearer " + Config.LLM_API_KEY)
                .header("X-API-Key", Config.LLM_API_KEY)
                .timeout(Duration.ofMillis(3000))
                .GET()
                .build();
            HttpResponse<Void> resp = httpClient.send(req, HttpResponse.BodyHandlers.discarding());
            return resp.statusCode() < 500;
        } catch (Exception e) {
            return false;
        }
    }

    public GenerationResult generate(String context, String question) {
        long start = System.currentTimeMillis();

        // Fallback if no API key is configured
        if (Config.LLM_API_KEY == null || Config.LLM_API_KEY.isBlank()) {
            String fallbackAnswer = buildLocalFallbackAnswer(context, question);
            long latency = System.currentTimeMillis() - start;
            int promptTok = estimateTokens(context + " " + question);
            int compTok = estimateTokens(fallbackAnswer);
            return new GenerationResult(
                fallbackAnswer,
                Config.LLM_MODEL + " (local-grounded-fallback)",
                promptTok,
                compTok,
                promptTok + compTok,
                latency
            );
        }

        // Construct request payload
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("model", Config.LLM_MODEL);
        payload.put("temperature", Config.LLM_TEMPERATURE);
        payload.put("max_tokens", Config.LLM_MAX_TOKENS);
        payload.put("stream", false);

        List<Map<String, String>> messages = new ArrayList<>();
        messages.add(Map.of(
            "role", "system",
            "content", "You are a factual knowledge base assistant. Answer the user's question clearly and concisely using only the provided context. If the answer cannot be determined from the context, state that clearly."
        ));
        messages.add(Map.of(
            "role", "user",
            "content", "Context:\n" + context + "\n\nQuestion:\n" + question
        ));
        payload.put("messages", messages);

        String jsonBody = Json.stringify(payload);
        String targetUrl = Config.LLM_BASE_URL.endsWith("/")
            ? Config.LLM_BASE_URL + "chat/completions"
            : Config.LLM_BASE_URL + "/chat/completions";

        int attempts = Config.LLM_RETRY_ATTEMPTS;
        int delay = Config.LLM_RETRY_DELAY;

        for (int attempt = 1; attempt <= attempts; attempt++) {
            try {
                HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(targetUrl))
                    .header("Content-Type", "application/json")
                    .header("Authorization", "Bearer " + Config.LLM_API_KEY)
                    .header("X-API-Key", Config.LLM_API_KEY)
                    .timeout(Duration.ofSeconds(Config.LLM_TIMEOUT))
                    .POST(HttpRequest.BodyPublishers.ofString(jsonBody))
                    .build();

                HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
                long latency = System.currentTimeMillis() - start;

                if (response.statusCode() == 200) {
                    return parseGatewayResponse(response.body(), latency);
                } else if (response.statusCode() == 429 || response.statusCode() >= 500) {
                    System.err.println("LLM Gateway attempt " + attempt + " returned HTTP " + response.statusCode());
                    Thread.sleep(delay * 1000L);
                    delay *= 2;
                } else {
                    System.err.println("LLM Gateway returned client error " + response.statusCode() + ": " + response.body());
                    break;
                }
            } catch (Exception e) {
                System.err.println("LLM Gateway attempt " + attempt + " failed: " + e.getMessage());
                try {
                    Thread.sleep(delay * 1000L);
                } catch (InterruptedException ignored) {}
                delay *= 2;
            }
        }

        // Graceful fallback if gateway failed
        long latency = System.currentTimeMillis() - start;
        String fallbackAnswer = buildLocalFallbackAnswer(context, question);
        int promptTok = estimateTokens(context + " " + question);
        int compTok = estimateTokens(fallbackAnswer);
        return new GenerationResult(
            fallbackAnswer,
            Config.LLM_MODEL + " (offline-fallback)",
            promptTok,
            compTok,
            promptTok + compTok,
            latency
        );
    }

    @SuppressWarnings("unchecked")
    private GenerationResult parseGatewayResponse(String body, long latency) {
        try {
            String cleanBody = body != null ? body.trim() : "";
            if (cleanBody.contains("data: [DONE]")) {
                cleanBody = cleanBody.replace("data: [DONE]", "").trim();
            }
            Map<String, Object> root = Json.parseObject(cleanBody);
            String model = (String) root.getOrDefault("model", Config.LLM_MODEL);
            String answer = "";

            List<Object> choices = (List<Object>) root.get("choices");
            if (choices != null && !choices.isEmpty()) {
                Map<String, Object> firstChoice = (Map<String, Object>) choices.get(0);
                Map<String, Object> msg = (Map<String, Object>) firstChoice.get("message");
                if (msg != null) {
                    answer = (String) msg.getOrDefault("content", "");
                }
            }

            int promptTokens = 0, compTokens = 0, totalTokens = 0;
            Map<String, Object> usage = (Map<String, Object>) root.get("usage");
            if (usage != null) {
                promptTokens = ((Number) usage.getOrDefault("prompt_tokens", 0)).intValue();
                compTokens = ((Number) usage.getOrDefault("completion_tokens", 0)).intValue();
                totalTokens = ((Number) usage.getOrDefault("total_tokens", promptTokens + compTokens)).intValue();
            }

            return new GenerationResult(answer, model, promptTokens, compTokens, totalTokens, latency);
        } catch (Exception e) {
            return new GenerationResult(body, Config.LLM_MODEL, 0, 0, 0, latency);
        }
    }

    private String buildLocalFallbackAnswer(String context, String question) {
        if (context == null || context.isBlank()) {
            return "No relevant context found in uploaded documents to answer: \"" + question + "\".";
        }
        return "Based on the retrieved context, here is the relevant excerpt:\n\n" +
            (context.length() > 600 ? context.substring(0, 597) + "..." : context);
    }

    private int estimateTokens(String text) {
        if (text == null || text.isBlank()) return 0;
        return (int) Math.ceil(text.length() / 4.0);
    }
}
