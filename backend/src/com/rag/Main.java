package com.rag;

import com.rag.model.*;
import com.rag.service.*;
import com.rag.util.Json;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;

import java.io.*;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.Executors;

/**
 * Enterprise Production Java 21 HTTP Server with Virtual Threads, active rate limiting,
 * dynamic health probes, Prometheus metrics (/metrics), RFC 7807 problem details, and structured logging.
 */
public class Main {
    private static VectorStore vectorStore;
    private static LlmClient llmClient;
    private static RateLimiter rateLimiter;
    private static MetricsCollector metricsCollector;

    public static void main(String[] args) throws IOException {
        vectorStore = new VectorStore();
        llmClient = new LlmClient();
        rateLimiter = new RateLimiter();
        metricsCollector = new MetricsCollector();

        HttpServer server = HttpServer.create(new InetSocketAddress(Config.APP_HOST, Config.APP_PORT), 0);
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());

        server.createContext("/health", new HealthHandler());
        server.createContext("/upload", new UploadHandler());
        server.createContext("/query", new QueryHandler());
        server.createContext("/documents", new DocumentsHandler());
        server.createContext("/qb/parse", new QbParseHandler());
        server.createContext("/qb/generate", new QbGenerateHandler());
        server.createContext("/qb/export", new QbExportHandler());

        if (Config.ENABLE_METRICS) {
            server.createContext(Config.METRICS_PATH, new MetricsHandler());
        }

        server.createContext("/", new StaticFileHandler());

        server.start();
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            System.out.println("[INFO] Draining in-flight HTTP connections and stopping server...");
            server.stop(2);
        }));

        System.out.printf("================================================================%n");
        System.out.printf("  AI Answerer Platform (Java 21 Virtual Threads - Production)%n");
        System.out.printf("  Listening on http://%s:%d%n", Config.APP_HOST, Config.APP_PORT);
        System.out.printf("  Embedding Model: %s (%d-dim)%n", Config.EMBEDDING_MODEL, Config.EMBEDDING_DIMENSION);
        System.out.printf("  Rate Limiting: %s (%d req/min)%n", Config.RATE_LIMIT_ENABLED ? "ENABLED" : "DISABLED", Config.RATE_LIMIT_REQUESTS);
        System.out.printf("  Prometheus Metrics: %s%n", Config.ENABLE_METRICS ? "http://" + Config.APP_HOST + ":" + Config.APP_PORT + Config.METRICS_PATH : "DISABLED");
        System.out.printf("  API Key Auth: %s%n", Config.BACKEND_API_KEY.isBlank() ? "DISABLED (Open Access)" : "ENABLED");
        System.out.printf("  Loaded documents: %d, chunks: %d%n", vectorStore.getDocumentCount(), vectorStore.getChunkCount());
        System.out.printf("================================================================%n");
    }

    private static String getClientIp(HttpExchange ex) {
        String xff = ex.getRequestHeaders().getFirst("X-Forwarded-For");
        if (xff != null && !xff.isBlank()) {
            return xff.split(",")[0].trim();
        }
        InetSocketAddress remote = ex.getRemoteAddress();
        return remote != null ? remote.getAddress().getHostAddress() : "127.0.0.1";
    }

    private static boolean verifyAuth(HttpExchange ex) throws IOException {
        if (Config.BACKEND_API_KEY == null || Config.BACKEND_API_KEY.isBlank()) {
            return true;
        }

        String key = ex.getRequestHeaders().getFirst("X-API-Key");
        if (key == null || key.isBlank()) {
            String authHeader = ex.getRequestHeaders().getFirst("Authorization");
            if (authHeader != null && authHeader.startsWith("Bearer ")) {
                key = authHeader.substring(7).trim();
            }
        }

        if (Config.BACKEND_API_KEY.equals(key)) {
            return true;
        }

        sendError(ex, 401, "Unauthorized", "Invalid or missing X-API-Key header.");
        return false;
    }

    private static boolean applyCorsAndRateLimit(HttpExchange ex) throws IOException {
        String origin = ex.getRequestHeaders().getFirst("Origin");
        if (Config.CORS_ORIGINS.equals("*")) {
            ex.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
        } else if (origin != null && Config.CORS_ORIGINS.contains(origin)) {
            ex.getResponseHeaders().set("Access-Control-Allow-Origin", origin);
        } else {
            ex.getResponseHeaders().set("Access-Control-Allow-Origin", Config.CORS_ORIGINS.split(",")[0].trim());
        }

        ex.getResponseHeaders().set("Access-Control-Allow-Methods", "GET, POST, DELETE, OPTIONS");
        ex.getResponseHeaders().set("Access-Control-Allow-Headers", "Content-Type, X-API-Key, Authorization");

        String ip = getClientIp(ex);
        String path = ex.getRequestURI().getPath();
        RateLimiter.RateLimitResult rl = rateLimiter.check(ip, path);

        ex.getResponseHeaders().set("X-RateLimit-Limit", String.valueOf(rl.limit()));
        ex.getResponseHeaders().set("X-RateLimit-Remaining", String.valueOf(rl.remaining()));
        ex.getResponseHeaders().set("X-RateLimit-Reset", String.valueOf(rl.resetEpochSeconds()));

        if (!rl.allowed()) {
            ex.getResponseHeaders().set("Retry-After", "60");
            sendError(ex, 429, "Too Many Requests", "Rate limit exceeded for endpoint: " + path + ". Limit is " + rl.limit() + " requests/minute.");
            return false;
        }
        return true;
    }

    private static final String LOG_LEVEL = Config.LOG_LEVEL.toUpperCase();

    private static void logRequest(String requestId, String ip, String method, String path, int status, long durationMs) {
        metricsCollector.recordRequest(method, path, status, durationMs);
        if (shouldLog(status >= 500 ? "ERROR" : status >= 400 ? "WARN" : "INFO")) {
            System.out.printf("[%s] %s | req=%s | ip=%s | %s %s -> %d | %dms%n",
                status >= 500 ? "ERROR" : status >= 400 ? "WARN" : "INFO",
                Instant.now(), requestId, ip, method, path, status, durationMs);
        }
    }

    private static boolean shouldLog(String level) {
        return switch (LOG_LEVEL) {
            case "DEBUG" -> true;
            case "INFO" -> !level.equals("DEBUG");
            case "WARN" -> level.equals("WARN") || level.equals("ERROR");
            case "ERROR" -> level.equals("ERROR");
            default -> true;
        };
    }

    private static void sendJson(HttpExchange ex, int status, Object data) throws IOException {
        byte[] bytes = Json.stringify(data).getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        ex.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(bytes);
        }
    }

    private static void sendError(HttpExchange ex, int status, String title, String detail) throws IOException {
        Map<String, Object> err = new LinkedHashMap<>();
        err.put("type", "https://tools.ietf.org/html/rfc9110#section-15.5.1");
        err.put("title", title);
        err.put("status", status);
        err.put("detail", detail);
        err.put("instance", ex.getRequestURI().getPath());
        err.put("timestamp", Instant.now().toString());

        byte[] bytes = Json.stringify(err).getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "application/problem+json; charset=utf-8");
        ex.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(bytes);
        }
    }

    // -------------------------------------------------------------
    // Health Check Handler (Dynamic Gateway Probing)
    // -------------------------------------------------------------
    private static class HealthHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange ex) throws IOException {
            long t0 = System.currentTimeMillis();
            String ip = getClientIp(ex);

            if ("OPTIONS".equalsIgnoreCase(ex.getRequestMethod())) {
                applyCorsAndRateLimit(ex);
                ex.sendResponseHeaders(204, -1);
                return;
            }

            if (!applyCorsAndRateLimit(ex)) return;

            boolean llmUp = llmClient.checkGatewayHealth();
            int statusCode = llmUp ? 200 : 503;
            String overallStatus = llmUp ? "healthy" : "degraded";

            Map<String, Object> res = new LinkedHashMap<>();
            res.put("status", overallStatus);
            res.put("timestamp", Instant.now().toString());
            res.put("components", Map.of(
                "api", "up",
                "embedding_model", "up",
                "vector_store", "up",
                "llm_gateway", llmUp ? "up" : "down"
            ));
            res.put("version", "1.0.0");

            sendJson(ex, statusCode, res);
            logRequest(UUID.randomUUID().toString().substring(0, 8), ip, ex.getRequestMethod(), ex.getRequestURI().getPath(), statusCode, System.currentTimeMillis() - t0);
        }
    }

    // -------------------------------------------------------------
    // Prometheus Metrics Handler
    // -------------------------------------------------------------
    private static class MetricsHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange ex) throws IOException {
            long t0 = System.currentTimeMillis();
            String ip = getClientIp(ex);

            if ("OPTIONS".equalsIgnoreCase(ex.getRequestMethod())) {
                applyCorsAndRateLimit(ex);
                ex.sendResponseHeaders(204, -1);
                return;
            }

            if (!applyCorsAndRateLimit(ex)) return;

            String text = metricsCollector.exportPrometheus(vectorStore.getDocumentCount(), vectorStore.getChunkCount());
            byte[] bytes = text.getBytes(StandardCharsets.UTF_8);

            ex.getResponseHeaders().set("Content-Type", "text/plain; version=0.0.4; charset=utf-8");
            ex.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = ex.getResponseBody()) {
                os.write(bytes);
            }
            logRequest(UUID.randomUUID().toString().substring(0, 8), ip, ex.getRequestMethod(), ex.getRequestURI().getPath(), 200, System.currentTimeMillis() - t0);
        }
    }

    // -------------------------------------------------------------
    // Upload Handler
    // -------------------------------------------------------------
    private static class UploadHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange ex) throws IOException {
            long t0 = System.currentTimeMillis();
            String ip = getClientIp(ex);

            if ("OPTIONS".equalsIgnoreCase(ex.getRequestMethod())) {
                applyCorsAndRateLimit(ex);
                ex.sendResponseHeaders(204, -1);
                return;
            }

            try {
                if (!applyCorsAndRateLimit(ex)) return;
                if (!verifyAuth(ex)) return;

                if (!"POST".equalsIgnoreCase(ex.getRequestMethod())) {
                    sendError(ex, 405, "Method Not Allowed", "Only POST is supported for /upload");
                    logRequest(UUID.randomUUID().toString().substring(0, 8), ip, ex.getRequestMethod(), ex.getRequestURI().getPath(), 405, System.currentTimeMillis() - t0);
                    return;
                }

                String contentType = ex.getRequestHeaders().getFirst("Content-Type");
                if (contentType == null || !contentType.toLowerCase().contains("multipart/form-data")) {
                    sendError(ex, 415, "Unsupported Media Type", "Request must be multipart/form-data");
                    logRequest(UUID.randomUUID().toString().substring(0, 8), ip, ex.getRequestMethod(), ex.getRequestURI().getPath(), 415, System.currentTimeMillis() - t0);
                    return;
                }

                byte[] body = ex.getRequestBody().readAllBytes();
                if (body.length > Config.MAX_FILE_SIZE_MB * 1024L * 1024L) {
                    sendError(ex, 413, "Payload Too Large", "File too large: " + (body.length / (1024.0 * 1024.0)) + "MB. Maximum: " + Config.MAX_FILE_SIZE_MB + "MB");
                    logRequest(UUID.randomUUID().toString().substring(0, 8), ip, ex.getRequestMethod(), ex.getRequestURI().getPath(), 413, System.currentTimeMillis() - t0);
                    return;
                }

                ParsedMultipart mp = parseMultipart(contentType, body);
                if (mp == null || mp.fileBytes == null || mp.filename == null) {
                    sendError(ex, 400, "Bad Request", "Missing file part in multipart payload");
                    logRequest(UUID.randomUUID().toString().substring(0, 8), ip, ex.getRequestMethod(), ex.getRequestURI().getPath(), 400, System.currentTimeMillis() - t0);
                    return;
                }

                // Sanitize filename against path traversal attacks
                String rawName = mp.filename.replace('\\', '/');
                String filename = java.nio.file.Path.of(rawName).getFileName().toString();
                String lower = filename.toLowerCase();
                String[] allowed = Config.ALLOWED_EXTENSIONS.toLowerCase().split(",");
                boolean isAllowed = false;
                for (String ext : allowed) {
                    if (!ext.isBlank() && lower.endsWith(ext.trim())) {
                        isAllowed = true;
                        break;
                    }
                }

                if (!isAllowed) {
                    sendError(ex, 415, "Unsupported Media Type", "Unsupported file type: " + filename + ". Supported: " + Config.ALLOWED_EXTENSIONS);
                    logRequest(UUID.randomUUID().toString().substring(0, 8), ip, ex.getRequestMethod(), ex.getRequestURI().getPath(), 415, System.currentTimeMillis() - t0);
                    return;
                }

                String text;
                try {
                    text = DocumentParser.extractText(filename, mp.fileBytes);
                } catch (Exception e) {
                    sendError(ex, 422, "Unprocessable Entity", "Failed to parse document: " + e.getMessage());
                    logRequest(UUID.randomUUID().toString().substring(0, 8), ip, ex.getRequestMethod(), ex.getRequestURI().getPath(), 422, System.currentTimeMillis() - t0);
                    return;
                }

                if (text == null || text.isBlank()) {
                    sendError(ex, 422, "Unprocessable Entity", "No extractable text found in document");
                    logRequest(UUID.randomUUID().toString().substring(0, 8), ip, ex.getRequestMethod(), ex.getRequestURI().getPath(), 422, System.currentTimeMillis() - t0);
                    return;
                }

                int chunkSize = Math.min(Math.max(mp.chunkSize > 0 ? mp.chunkSize : Config.CHUNK_SIZE, 16), Config.CHUNK_SIZE);
                int chunkOverlap = Math.min(Math.max(mp.chunkOverlap >= 0 ? mp.chunkOverlap : Config.CHUNK_OVERLAP, 0), chunkSize / 2);

                List<String> rawChunks = Chunker.chunkText(text, chunkSize, chunkOverlap);
                String docId = UUID.randomUUID().toString();
                List<Chunk> chunkList = new ArrayList<>();

                for (int i = 0; i < rawChunks.size(); i++) {
                    String cText = rawChunks.get(i);
                    float[] emb = Embedder.embed(cText);
                    chunkList.add(new Chunk(
                        docId + "_" + i,
                        docId,
                        filename,
                        i,
                        cText,
                        emb
                    ));
                }

                DocumentInfo docInfo = new DocumentInfo(
                    docId,
                    filename,
                    detectMime(filename),
                    mp.fileBytes.length,
                    chunkList.size()
                );

                vectorStore.addDocument(docInfo, chunkList);

                double procSeconds = (System.currentTimeMillis() - t0) / 1000.0;
                Map<String, Object> res = new LinkedHashMap<>();
                res.put("doc_id", docId);
                res.put("filename", filename);
                res.put("file_size_bytes", mp.fileBytes.length);
                res.put("file_type", detectMime(filename));
                res.put("text_length_chars", text.length());
                res.put("text_length_words", text.split("\\s+").length);
                res.put("chunk_count", chunkList.size());
                res.put("chunk_size", chunkSize);
                res.put("chunk_overlap", chunkOverlap);
                res.put("processing_time_seconds", Math.round(procSeconds * 100.0) / 100.0);
                res.put("uploaded_at", docInfo.uploadedAt());

                sendJson(ex, 200, res);
                logRequest(UUID.randomUUID().toString().substring(0, 8), ip, ex.getRequestMethod(), ex.getRequestURI().getPath(), 200, System.currentTimeMillis() - t0);
            } catch (Throwable t) {
                System.err.println("[ERROR] Unhandled error in UploadHandler: " + t.getMessage());
                sendError(ex, 500, "Internal Server Error", "An unexpected server error occurred: " + t.getMessage());
                logRequest(UUID.randomUUID().toString().substring(0, 8), ip, ex.getRequestMethod(), ex.getRequestURI().getPath(), 500, System.currentTimeMillis() - t0);
            }
        }

        private String detectMime(String filename) {
            String lower = filename.toLowerCase();
            if (lower.endsWith(".pdf")) return "application/pdf";
            if (lower.endsWith(".docx")) return "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
            if (lower.endsWith(".doc")) return "application/msword";
            if (lower.endsWith(".pptx")) return "application/vnd.openxmlformats-officedocument.presentationml.presentation";
            return "text/plain";
        }
    }

    // -------------------------------------------------------------
    // Query Handler
    // -------------------------------------------------------------
    private static class QueryHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange ex) throws IOException {
            long t0 = System.currentTimeMillis();
            String ip = getClientIp(ex);

            if ("OPTIONS".equalsIgnoreCase(ex.getRequestMethod())) {
                applyCorsAndRateLimit(ex);
                ex.sendResponseHeaders(204, -1);
                return;
            }

            try {
                if (!applyCorsAndRateLimit(ex)) return;
                if (!verifyAuth(ex)) return;

                if (!"POST".equalsIgnoreCase(ex.getRequestMethod())) {
                    sendError(ex, 405, "Method Not Allowed", "Only POST is supported for /query");
                    logRequest(UUID.randomUUID().toString().substring(0, 8), ip, ex.getRequestMethod(), ex.getRequestURI().getPath(), 405, System.currentTimeMillis() - t0);
                    return;
                }

                byte[] bodyBytes = ex.getRequestBody().readAllBytes();
                if (bodyBytes.length > 1024 * 1024) {
                    sendError(ex, 413, "Payload Too Large", "Query payload exceeds maximum allowed size of 1MB.");
                    logRequest(UUID.randomUUID().toString().substring(0, 8), ip, ex.getRequestMethod(), ex.getRequestURI().getPath(), 413, System.currentTimeMillis() - t0);
                    return;
                }

                String body = new String(bodyBytes, StandardCharsets.UTF_8);
                Map<String, Object> req;
                try {
                    req = Json.parseObject(body);
                } catch (Exception e) {
                    sendError(ex, 400, "Bad Request", "Malformed JSON request body");
                    logRequest(UUID.randomUUID().toString().substring(0, 8), ip, ex.getRequestMethod(), ex.getRequestURI().getPath(), 400, System.currentTimeMillis() - t0);
                    return;
                }

                QueryRequest queryReq = QueryRequest.fromMap(req);
                String question = queryReq.question();
                if (question == null || question.trim().length() < 3 || question.length() > 1000) {
                    sendError(ex, 400, "Bad Request", "Question must be between 3 and 1000 characters");
                    logRequest(UUID.randomUUID().toString().substring(0, 8), ip, ex.getRequestMethod(), ex.getRequestURI().getPath(), 400, System.currentTimeMillis() - t0);
                    return;
                }

                long tEmbedStart = System.currentTimeMillis();
                float[] queryVec = Embedder.embed(question);
                long embedMs = System.currentTimeMillis() - tEmbedStart;

                long tRetStart = System.currentTimeMillis();
                List<Chunk> contextChunks = vectorStore.getChunksForQuery(queryVec, queryReq.topK(), queryReq.docId());
                List<Source> sources = vectorStore.search(queryVec, queryReq.topK(), queryReq.docId());
                long retMs = System.currentTimeMillis() - tRetStart;

                StringBuilder contextBuilder = new StringBuilder();
                for (Chunk c : contextChunks) {
                    contextBuilder.append("Source (").append(c.sourceFile()).append(" - Chunk ").append(c.chunkIndex()).append("):\n")
                        .append(c.text()).append("\n\n");
                }

                LlmClient.GenerationResult gen = llmClient.generate(contextBuilder.toString().trim(), question);
                long totalMs = System.currentTimeMillis() - t0;

                Map<String, Object> res = new LinkedHashMap<>();
                res.put("answer", gen.answer());

                List<Map<String, Object>> sourceList = new ArrayList<>();
                for (Source s : sources) {
                    sourceList.add(s.toMap());
                }
                res.put("sources", sourceList);

                res.put("latency", Map.of(
                    "embedding_ms", embedMs,
                    "retrieval_ms", retMs,
                    "llm_ms", gen.latencyMs(),
                    "total_ms", totalMs
                ));

                res.put("tokens", Map.of(
                    "prompt_tokens", gen.promptTokens(),
                    "completion_tokens", gen.completionTokens(),
                    "total_tokens", gen.totalTokens()
                ));

                res.put("model", gen.model());
                res.put("retrieved_chunks", sources.size());
                res.put("question", question);

                sendJson(ex, 200, res);
                logRequest(UUID.randomUUID().toString().substring(0, 8), ip, ex.getRequestMethod(), ex.getRequestURI().getPath(), 200, totalMs);
            } catch (Throwable t) {
                System.err.println("[ERROR] Unhandled error in QueryHandler: " + t.getMessage());
                sendError(ex, 500, "Internal Server Error", "An unexpected server error occurred: " + t.getMessage());
                logRequest(UUID.randomUUID().toString().substring(0, 8), ip, ex.getRequestMethod(), ex.getRequestURI().getPath(), 500, System.currentTimeMillis() - t0);
            }
        }
    }

    // -------------------------------------------------------------
    // Documents List & Delete Handler
    // -------------------------------------------------------------
    private static class DocumentsHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange ex) throws IOException {
            long t0 = System.currentTimeMillis();
            String ip = getClientIp(ex);

            if ("OPTIONS".equalsIgnoreCase(ex.getRequestMethod())) {
                applyCorsAndRateLimit(ex);
                ex.sendResponseHeaders(204, -1);
                return;
            }

            try {
                if (!applyCorsAndRateLimit(ex)) return;
                if (!verifyAuth(ex)) return;

                String path = ex.getRequestURI().getPath();
                String method = ex.getRequestMethod();

                if ("GET".equalsIgnoreCase(method) && ("/documents".equals(path) || "/documents/".equals(path))) {
                    List<DocumentInfo> docs = vectorStore.listDocuments();
                    List<Map<String, Object>> list = new ArrayList<>();
                    for (DocumentInfo d : docs) {
                        list.add(d.toMap());
                    }
                    Map<String, Object> res = new LinkedHashMap<>();
                    res.put("documents", list);
                    res.put("total", docs.size());
                    sendJson(ex, 200, res);
                    logRequest(UUID.randomUUID().toString().substring(0, 8), ip, method, path, 200, System.currentTimeMillis() - t0);
                    return;
                }

                if ("DELETE".equalsIgnoreCase(method) && path.startsWith("/documents/")) {
                    String docId = path.substring("/documents/".length()).trim();
                    int removed = vectorStore.deleteDocument(docId);
                    if (removed < 0) {
                        sendError(ex, 404, "Not Found", "Document not found: " + docId);
                        logRequest(UUID.randomUUID().toString().substring(0, 8), ip, method, path, 404, System.currentTimeMillis() - t0);
                        return;
                    }
                    Map<String, Object> res = new LinkedHashMap<>();
                    res.put("deleted", true);
                    res.put("doc_id", docId);
                    res.put("chunks_removed", removed);
                    sendJson(ex, 200, res);
                    logRequest(UUID.randomUUID().toString().substring(0, 8), ip, method, path, 200, System.currentTimeMillis() - t0);
                    return;
                }

                sendError(ex, 404, "Not Found", "Endpoint not found: " + path);
                logRequest(UUID.randomUUID().toString().substring(0, 8), ip, method, path, 404, System.currentTimeMillis() - t0);
            } catch (Throwable t) {
                System.err.println("[ERROR] Unhandled error in DocumentsHandler: " + t.getMessage());
                sendError(ex, 500, "Internal Server Error", "An unexpected server error occurred: " + t.getMessage());
                logRequest(UUID.randomUUID().toString().substring(0, 8), ip, ex.getRequestMethod(), ex.getRequestURI().getPath(), 500, System.currentTimeMillis() - t0);
            }
        }
    }

    // -------------------------------------------------------------
    // Question Bank Parse Handler
    // -------------------------------------------------------------
    private static class QbParseHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange ex) throws IOException {
            long t0 = System.currentTimeMillis();
            String ip = getClientIp(ex);

            if ("OPTIONS".equalsIgnoreCase(ex.getRequestMethod())) {
                applyCorsAndRateLimit(ex);
                ex.sendResponseHeaders(204, -1);
                return;
            }

            try {
                if (!applyCorsAndRateLimit(ex)) return;
                if (!verifyAuth(ex)) return;

                if (!"POST".equalsIgnoreCase(ex.getRequestMethod())) {
                    sendError(ex, 405, "Method Not Allowed", "Only POST is supported for /qb/parse");
                    logRequest(UUID.randomUUID().toString().substring(0, 8), ip, ex.getRequestMethod(), ex.getRequestURI().getPath(), 405, System.currentTimeMillis() - t0);
                    return;
                }

                String text = "";
                String filename = "question_bank.txt";
                String contentType = ex.getRequestHeaders().getFirst("Content-Type");

                if (contentType != null && contentType.toLowerCase().contains("multipart/form-data")) {
                    byte[] body = ex.getRequestBody().readAllBytes();
                    ParsedMultipart mp = parseMultipart(contentType, body);
                    if (mp == null || mp.fileBytes == null || mp.filename == null) {
                        sendError(ex, 400, "Bad Request", "Missing file in multipart payload");
                        logRequest(UUID.randomUUID().toString().substring(0, 8), ip, ex.getRequestMethod(), ex.getRequestURI().getPath(), 400, System.currentTimeMillis() - t0);
                        return;
                    }
                    filename = mp.filename;
                    text = DocumentParser.extractText(filename, mp.fileBytes);
                } else {
                    byte[] bodyBytes = ex.getRequestBody().readAllBytes();
                    String body = new String(bodyBytes, StandardCharsets.UTF_8);
                    Map<String, Object> json = Json.parseObject(body);
                    text = (String) json.getOrDefault("text", "");
                    if (json.containsKey("filename")) {
                        filename = (String) json.get("filename");
                    }
                }

                if (text == null || text.isBlank()) {
                    sendError(ex, 400, "Bad Request", "No extractable question text found");
                    logRequest(UUID.randomUUID().toString().substring(0, 8), ip, ex.getRequestMethod(), ex.getRequestURI().getPath(), 400, System.currentTimeMillis() - t0);
                    return;
                }

                List<QuestionItem> questions = QuestionBankService.parseQuestions(text);
                double eta = QuestionBankService.estimateEtaSeconds(questions.size(), vectorStore.getChunkCount());

                List<Map<String, Object>> qMaps = new ArrayList<>();
                for (QuestionItem q : questions) {
                    qMaps.add(q.toMap());
                }

                Map<String, Object> resp = new LinkedHashMap<>();
                resp.put("questions", qMaps);
                resp.put("count", questions.size());
                resp.put("filename", filename);
                resp.put("reference_chunks_indexed", vectorStore.getChunkCount());
                resp.put("reference_docs_indexed", vectorStore.getDocumentCount());
                resp.put("estimated_eta_seconds", eta);

                sendJson(ex, 200, resp);
                logRequest(UUID.randomUUID().toString().substring(0, 8), ip, ex.getRequestMethod(), ex.getRequestURI().getPath(), 200, System.currentTimeMillis() - t0);
            } catch (Throwable t) {
                System.err.println("[ERROR] Unhandled error in QbParseHandler: " + t.getMessage());
                sendError(ex, 500, "Internal Server Error", "Failed to parse question bank: " + t.getMessage());
                logRequest(UUID.randomUUID().toString().substring(0, 8), ip, ex.getRequestMethod(), ex.getRequestURI().getPath(), 500, System.currentTimeMillis() - t0);
            }
        }
    }

    // -------------------------------------------------------------
    // Question Bank Batch Generate Handler
    // -------------------------------------------------------------
    private static class QbGenerateHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange ex) throws IOException {
            long t0 = System.currentTimeMillis();
            String ip = getClientIp(ex);

            if ("OPTIONS".equalsIgnoreCase(ex.getRequestMethod())) {
                applyCorsAndRateLimit(ex);
                ex.sendResponseHeaders(204, -1);
                return;
            }

            try {
                if (!applyCorsAndRateLimit(ex)) return;
                if (!verifyAuth(ex)) return;

                if (!"POST".equalsIgnoreCase(ex.getRequestMethod())) {
                    sendError(ex, 405, "Method Not Allowed", "Only POST is supported for /qb/generate");
                    logRequest(UUID.randomUUID().toString().substring(0, 8), ip, ex.getRequestMethod(), ex.getRequestURI().getPath(), 405, System.currentTimeMillis() - t0);
                    return;
                }

                byte[] bodyBytes = ex.getRequestBody().readAllBytes();
                String body = new String(bodyBytes, StandardCharsets.UTF_8);
                Map<String, Object> req = Json.parseObject(body);

                List<QuestionItem> questions = new ArrayList<>();
                Object qObj = req.get("questions");
                if (qObj instanceof List<?> list) {
                    for (int i = 0; i < list.size(); i++) {
                        Object item = list.get(i);
                        if (item instanceof Map<?, ?> map) {
                            @SuppressWarnings("unchecked")
                            Map<String, Object> m = (Map<String, Object>) map;
                            QuestionItem parsedQ = QuestionItem.fromMap(m);
                            if (parsedQ.marks() <= 0) {
                                int ext = QuestionBankService.extractMarks(parsedQ.text());
                                parsedQ = new QuestionItem(parsedQ.index(), parsedQ.id(), parsedQ.text(), parsedQ.category(), QuestionBankService.resolveEffectiveMarks(parsedQ.text(), ext));
                            }
                            questions.add(parsedQ);
                        } else if (item instanceof String str) {
                            int ext = QuestionBankService.extractMarks(str);
                            questions.add(new QuestionItem(i + 1, "q_" + (i + 1), str, "General", QuestionBankService.resolveEffectiveMarks(str, ext)));
                        }
                    }
                }

                if (questions.isEmpty()) {
                    sendError(ex, 400, "Bad Request", "No questions provided in payload");
                    logRequest(UUID.randomUUID().toString().substring(0, 8), ip, ex.getRequestMethod(), ex.getRequestURI().getPath(), 400, System.currentTimeMillis() - t0);
                    return;
                }

                int topK = req.containsKey("top_k") ? ((Number) req.get("top_k")).intValue() : 5;
                String docIdFilter = (String) req.get("doc_id");
                String operator = (String) req.getOrDefault("operator", "Workspace User");
                String title = (String) req.getOrDefault("title", "Question Bank Knowledge Synthesis Report");

                List<QuestionAnswerResult> results = new ArrayList<>();
                int totalPromptTokens = 0;
                int totalCompTokens = 0;

                for (QuestionItem q : questions) {
                    float[] qVec = Embedder.embed(q.text());
                    List<Source> sources = vectorStore.search(qVec, topK, docIdFilter);
                    List<Chunk> chunks = vectorStore.getChunksForQuery(qVec, topK, docIdFilter);
                    QuestionAnswerResult qar = QuestionBankService.synthesizeQuestion(q, chunks, sources, llmClient);
                    results.add(qar);
                    totalPromptTokens += qar.promptTokens();
                    totalCompTokens += qar.completionTokens();
                }

                List<String> refDocs = new ArrayList<>();
                for (DocumentInfo d : vectorStore.listDocuments()) {
                    refDocs.add(d.filename());
                }

                String markdownExport = ReportGenerator.generateMarkdown(title, operator, results, refDocs);
                String htmlExport = ReportGenerator.generateHtmlMonochrome(title, operator, results, refDocs);

                List<Map<String, Object>> resList = new ArrayList<>();
                for (QuestionAnswerResult r : results) {
                    resList.add(r.toMap());
                }

                Map<String, Object> resp = new LinkedHashMap<>();
                resp.put("title", title);
                resp.put("operator", operator);
                resp.put("question_count", questions.size());
                resp.put("results", resList);
                resp.put("markdown_export", markdownExport);
                resp.put("html_export", htmlExport);
                resp.put("reference_documents", refDocs);
                resp.put("total_latency_ms", System.currentTimeMillis() - t0);
                resp.put("total_prompt_tokens", totalPromptTokens);
                resp.put("total_completion_tokens", totalCompTokens);

                sendJson(ex, 200, resp);
                logRequest(UUID.randomUUID().toString().substring(0, 8), ip, ex.getRequestMethod(), ex.getRequestURI().getPath(), 200, System.currentTimeMillis() - t0);
            } catch (Throwable t) {
                System.err.println("[ERROR] Unhandled error in QbGenerateHandler: " + t.getMessage());
                sendError(ex, 500, "Internal Server Error", "Failed to synthesize answers: " + t.getMessage());
                logRequest(UUID.randomUUID().toString().substring(0, 8), ip, ex.getRequestMethod(), ex.getRequestURI().getPath(), 500, System.currentTimeMillis() - t0);
            }
        }
    }

    // -------------------------------------------------------------
    // Question Bank Dedicated Export Handler (Markdown, B&W Print-PDF HTML, Word)
    // -------------------------------------------------------------
    private static class QbExportHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange ex) throws IOException {
            long t0 = System.currentTimeMillis();
            String ip = getClientIp(ex);

            if ("OPTIONS".equalsIgnoreCase(ex.getRequestMethod())) {
                applyCorsAndRateLimit(ex);
                ex.sendResponseHeaders(204, -1);
                return;
            }

            try {
                if (!applyCorsAndRateLimit(ex)) return;
                if (!verifyAuth(ex)) return;

                if (!"POST".equalsIgnoreCase(ex.getRequestMethod())) {
                    sendError(ex, 405, "Method Not Allowed", "Only POST is supported for /qb/export");
                    logRequest(UUID.randomUUID().toString().substring(0, 8), ip, ex.getRequestMethod(), ex.getRequestURI().getPath(), 405, System.currentTimeMillis() - t0);
                    return;
                }

                byte[] bodyBytes = ex.getRequestBody().readAllBytes();
                String body = new String(bodyBytes, StandardCharsets.UTF_8);
                Map<String, Object> req = Json.parseObject(body);

                String format = (String) req.getOrDefault("format", "md");
                String title = (String) req.getOrDefault("title", "Question Bank Synthesis Report");
                String operator = (String) req.getOrDefault("operator", "Workspace User");

                List<QuestionAnswerResult> results = new ArrayList<>();
                Object rObj = req.get("results");
                if (rObj instanceof List<?> list) {
                    for (int i = 0; i < list.size(); i++) {
                        if (list.get(i) instanceof Map<?, ?> m) {
                            @SuppressWarnings("unchecked")
                            Map<String, Object> map = (Map<String, Object>) m;
                            int idx = ((Number) map.getOrDefault("index", i + 1)).intValue();
                            String question = (String) map.getOrDefault("question", "");
                            String answer = (String) map.getOrDefault("answer", "");
                            String diagramType = (String) map.getOrDefault("diagram_type", "flowchart");
                            String diagramSyntax = (String) map.getOrDefault("diagram_syntax", "");

                            List<Source> sources = new ArrayList<>();
                            Object sObj = map.get("sources");
                            if (sObj instanceof List<?> sList) {
                                for (Object so : sList) {
                                    if (so instanceof Map<?, ?> sm) {
                                        @SuppressWarnings("unchecked")
                                        Map<String, Object> smap = (Map<String, Object>) sm;
                                        sources.add(new Source(
                                            (String) smap.getOrDefault("chunk_id", "c_" + sources.size()),
                                            (String) smap.getOrDefault("source_file", ""),
                                            ((Number) smap.getOrDefault("chunk_index", 0)).intValue(),
                                            ((Number) smap.getOrDefault("similarity_score", 0.0)).doubleValue(),
                                            (String) smap.getOrDefault("text_preview", "")
                                        ));
                                    }
                                }
                            }
                            results.add(new QuestionAnswerResult(idx, question, answer, diagramType, diagramSyntax, sources, 0, 0, 0));
                        }
                    }
                }

                @SuppressWarnings("unchecked")
                List<String> refDocs = (List<String>) req.getOrDefault("reference_documents", Collections.emptyList());

                byte[] exportBytes;
                String contentType;
                String filename;

                if ("docx".equalsIgnoreCase(format)) {
                    exportBytes = ReportGenerator.generateDocx(title, operator, results, refDocs);
                    contentType = "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
                    filename = "synthesis_report.docx";
                } else if ("html".equalsIgnoreCase(format)) {
                    String html = ReportGenerator.generateHtmlMonochrome(title, operator, results, refDocs);
                    exportBytes = html.getBytes(StandardCharsets.UTF_8);
                    contentType = "text/html; charset=utf-8";
                    filename = "synthesis_report_bw.html";
                } else if ("doc".equalsIgnoreCase(format)) {
                    String docHtml = ReportGenerator.generateWordDoc(title, operator, results, refDocs);
                    exportBytes = docHtml.getBytes(StandardCharsets.UTF_8);
                    contentType = "application/msword; charset=utf-8";
                    filename = "synthesis_report.doc";
                } else {
                    String md = ReportGenerator.generateMarkdown(title, operator, results, refDocs);
                    exportBytes = md.getBytes(StandardCharsets.UTF_8);
                    contentType = "text/markdown; charset=utf-8";
                    filename = "synthesis_report.md";
                }

                ex.getResponseHeaders().set("Content-Type", contentType);
                ex.getResponseHeaders().set("Content-Disposition", "attachment; filename=\"" + filename + "\"");
                ex.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
                ex.sendResponseHeaders(200, exportBytes.length);

                try (OutputStream os = ex.getResponseBody()) {
                    os.write(exportBytes);
                }
                logRequest(UUID.randomUUID().toString().substring(0, 8), ip, ex.getRequestMethod(), ex.getRequestURI().getPath(), 200, System.currentTimeMillis() - t0);
            } catch (Throwable t) {
                System.err.println("[ERROR] Unhandled error in QbExportHandler: " + t.getMessage());
                sendError(ex, 500, "Internal Server Error", "Failed to export report: " + t.getMessage());
                logRequest(UUID.randomUUID().toString().substring(0, 8), ip, ex.getRequestMethod(), ex.getRequestURI().getPath(), 500, System.currentTimeMillis() - t0);
            }
        }
    }

    // -------------------------------------------------------------
    // Multipart Parser (Zero Dependencies)
    // -------------------------------------------------------------
    private static class ParsedMultipart {
        String filename;
        byte[] fileBytes;
        int chunkSize = -1;
        int chunkOverlap = -1;
    }

    private static ParsedMultipart parseMultipart(String contentType, byte[] body) {
        String boundary = null;
        for (String param : contentType.split(";")) {
            param = param.trim();
            if (param.startsWith("boundary=")) {
                boundary = param.substring("boundary=".length()).trim();
                if (boundary.startsWith("\"") && boundary.endsWith("\"")) {
                    boundary = boundary.substring(1, boundary.length() - 1);
                }
            }
        }
        if (boundary == null) return null;

        byte[] boundaryBytes = ("--" + boundary).getBytes(StandardCharsets.ISO_8859_1);
        List<int[]> parts = splitByteArray(body, boundaryBytes);
        ParsedMultipart result = new ParsedMultipart();

        for (int[] partRange : parts) {
            int start = partRange[0];
            int end = partRange[1];
            if (end <= start) continue;

            int headerEnd = findPattern(body, start, end, "\r\n\r\n".getBytes(StandardCharsets.ISO_8859_1));
            if (headerEnd == -1) continue;

            String headers = new String(body, start, headerEnd - start, StandardCharsets.ISO_8859_1);
            int bodyStart = headerEnd + 4;
            int bodyEnd = end;

            if (bodyEnd >= bodyStart + 2 && body[bodyEnd - 2] == '\r' && body[bodyEnd - 1] == '\n') {
                bodyEnd -= 2;
            }

            if (headers.contains("filename=")) {
                int fnIdx = headers.indexOf("filename=");
                String fnPart = headers.substring(fnIdx + 9);
                int endQuote = fnPart.indexOf('"', 1);
                if (fnPart.startsWith("\"") && endQuote != -1) {
                    result.filename = fnPart.substring(1, endQuote);
                } else {
                    int endSemi = fnPart.indexOf(';');
                    if (endSemi == -1) endSemi = fnPart.indexOf("\r");
                    result.filename = endSemi != -1 ? fnPart.substring(0, endSemi).trim() : fnPart.trim();
                }
                result.fileBytes = Arrays.copyOfRange(body, bodyStart, bodyEnd);
            } else if (headers.contains("name=\"chunk_size\"")) {
                try {
                    String val = new String(body, bodyStart, bodyEnd - bodyStart, StandardCharsets.UTF_8).trim();
                    result.chunkSize = Integer.parseInt(val);
                } catch (Exception ignored) {}
            } else if (headers.contains("name=\"chunk_overlap\"")) {
                try {
                    String val = new String(body, bodyStart, bodyEnd - bodyStart, StandardCharsets.UTF_8).trim();
                    result.chunkOverlap = Integer.parseInt(val);
                } catch (Exception ignored) {}
            }
        }
        return result;
    }

    private static List<int[]> splitByteArray(byte[] src, byte[] delimiter) {
        List<int[]> list = new ArrayList<>();
        int prev = -1;
        int i = 0;
        while (i <= src.length - delimiter.length) {
            boolean match = true;
            for (int d = 0; d < delimiter.length; d++) {
                if (src[i + d] != delimiter[d]) {
                    match = false;
                    break;
                }
            }
            if (match) {
                if (prev != -1) {
                    list.add(new int[]{prev, i});
                }
                prev = i + delimiter.length;
                i = prev;
            } else {
                i++;
            }
        }
        return list;
    }

    private static int findPattern(byte[] src, int start, int end, byte[] pattern) {
        for (int i = start; i <= end - pattern.length; i++) {
            boolean match = true;
            for (int p = 0; p < pattern.length; p++) {
                if (src[i + p] != pattern[p]) {
                    match = false;
                    break;
                }
            }
            if (match) return i;
        }
        return -1;
    }

    // -------------------------------------------------------------
    // Static File Handler (Serves Stitch Frontend from Java 21)
    // -------------------------------------------------------------
    private static Path findFrontendDir() {
        Path p = Path.of("frontend");
        if (Files.exists(p)) return p;
        p = Path.of("../frontend");
        if (Files.exists(p)) return p;
        return Path.of("frontend");
    }

    private static class StaticFileHandler implements HttpHandler {
        private final Path frontendDir = findFrontendDir();

        @Override
        public void handle(HttpExchange ex) throws IOException {
            long t0 = System.currentTimeMillis();
            String ip = getClientIp(ex);
            String path = ex.getRequestURI().getPath();

            if ("OPTIONS".equalsIgnoreCase(ex.getRequestMethod())) {
                applyCorsAndRateLimit(ex);
                ex.sendResponseHeaders(204, -1);
                return;
            }

            if (!"GET".equalsIgnoreCase(ex.getRequestMethod()) && !"HEAD".equalsIgnoreCase(ex.getRequestMethod())) {
                sendError(ex, 405, "Method Not Allowed", "Only GET is supported for static assets");
                logRequest(UUID.randomUUID().toString().substring(0, 8), ip, ex.getRequestMethod(), path, 405, System.currentTimeMillis() - t0);
                return;
            }

            if (path == null || path.equals("/") || path.isBlank()) {
                path = "/index.html";
            }

            // Path traversal defense
            String clean = path.startsWith("/") ? path.substring(1) : path;
            clean = clean.replace('\\', '/');
            if (clean.contains("..")) {
                sendError(ex, 403, "Forbidden", "Invalid path traversal attempt");
                logRequest(UUID.randomUUID().toString().substring(0, 8), ip, ex.getRequestMethod(), path, 403, System.currentTimeMillis() - t0);
                return;
            }

            Path target = frontendDir.resolve(clean).normalize();
            if (!Files.exists(target) || Files.isDirectory(target)) {
                // SPA fallback: default to index.html
                target = frontendDir.resolve("index.html");
                if (!Files.exists(target)) {
                    sendError(ex, 404, "Not Found", "File not found: " + path);
                    logRequest(UUID.randomUUID().toString().substring(0, 8), ip, ex.getRequestMethod(), path, 404, System.currentTimeMillis() - t0);
                    return;
                }
            }

            byte[] bytes = Files.readAllBytes(target);
            String mime = getMimeType(target.getFileName().toString());

            ex.getResponseHeaders().set("Content-Type", mime);
            ex.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
            ex.sendResponseHeaders(200, bytes.length);

            if (!"HEAD".equalsIgnoreCase(ex.getRequestMethod())) {
                try (OutputStream os = ex.getResponseBody()) {
                    os.write(bytes);
                }
            }
            logRequest(UUID.randomUUID().toString().substring(0, 8), ip, ex.getRequestMethod(), path, 200, System.currentTimeMillis() - t0);
        }

        private String getMimeType(String filename) {
            String lower = filename.toLowerCase();
            if (lower.endsWith(".html")) return "text/html; charset=utf-8";
            if (lower.endsWith(".js")) return "application/javascript; charset=utf-8";
            if (lower.endsWith(".css")) return "text/css; charset=utf-8";
            if (lower.endsWith(".json")) return "application/json; charset=utf-8";
            if (lower.endsWith(".svg")) return "image/svg+xml";
            if (lower.endsWith(".png")) return "image/png";
            if (lower.endsWith(".ico")) return "image/x-icon";
            if (lower.endsWith(".woff2")) return "font/woff2";
            if (lower.endsWith(".woff")) return "font/woff";
            if (lower.endsWith(".ttf")) return "font/ttf";
            return "application/octet-stream";
        }
    }
}
