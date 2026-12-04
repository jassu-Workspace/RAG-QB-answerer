package com.rag;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

/**
 * Configuration manager reading from system environment variables and optional .env file.
 */
public class Config {
    private static final Map<String, String> dotEnv = new HashMap<>();

    static {
        loadDotEnv(".env");
        loadDotEnv("../.env");
        loadDotEnv("backend/.env");
    }

    private static void loadDotEnv(String path) {
        File file = new File(path);
        if (!file.exists()) return;
        try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
            String line;
            while ((line = reader.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty() || line.startsWith("#")) continue;
                int eq = line.indexOf('=');
                if (eq > 0) {
                    String k = line.substring(0, eq).trim();
                    String v = line.substring(eq + 1).trim();
                    if ((v.startsWith("\"") && v.endsWith("\"")) || (v.startsWith("'") && v.endsWith("'"))) {
                        v = v.substring(1, v.length() - 1);
                    }
                    dotEnv.putIfAbsent(k, v);
                }
            }
        } catch (IOException ignored) {}
    }

    public static String get(String key, String def) {
        String dotVal = dotEnv.get(key);
        if (dotVal != null && !dotVal.isBlank() && !dotVal.contains("your-") && !dotVal.contains("placeholder")) {
            return dotVal;
        }
        String env = System.getenv(key);
        if (env != null && !env.isBlank() && !env.contains("your-") && !env.contains("placeholder")) {
            return env;
        }
        if (dotVal != null && !dotVal.isBlank()) {
            return dotVal;
        }
        return def;
    }

    public static int getInt(String key, int def) {
        try {
            return Integer.parseInt(get(key, String.valueOf(def)));
        } catch (NumberFormatException e) {
            return def;
        }
    }

    public static double getDouble(String key, double def) {
        try {
            return Double.parseDouble(get(key, String.valueOf(def)));
        } catch (NumberFormatException e) {
            return def;
        }
    }

    public static boolean getBoolean(String key, boolean def) {
        String val = get(key, String.valueOf(def));
        return "true".equalsIgnoreCase(val) || "1".equals(val);
    }

    // App Server Settings
    public static final String APP_HOST = get("APP_HOST", "0.0.0.0");
    public static final int APP_PORT = getInt("APP_PORT", 8000);
    public static final String APP_ENV = get("APP_ENV", "production");
    public static final String LOG_LEVEL = get("LOG_LEVEL", "INFO");
    public static final String CORS_ORIGINS = get("CORS_ORIGINS", "*");
    public static final String BACKEND_API_KEY = get("BACKEND_API_KEY", "");

    // Rate Limiting
    public static final boolean RATE_LIMIT_ENABLED = getBoolean("RATE_LIMIT_ENABLED", true);
    public static final int RATE_LIMIT_REQUESTS = getInt("RATE_LIMIT_REQUESTS", 60);

    // Observability & Metrics
    public static final boolean ENABLE_METRICS = getBoolean("ENABLE_METRICS", true);
    public static final String METRICS_PATH = get("METRICS_PATH", "/metrics");

    // LLM Gateway
    public static final String LLM_API_KEY = get("LLM_API_KEY", "");
    public static final String LLM_BASE_URL = get("LLM_BASE_URL", "https://our-llm.onrender.com/v1");
    public static final String LLM_MODEL = get("LLM_MODEL", "claude-poolside");
    public static final int LLM_MAX_TOKENS = getInt("LLM_MAX_TOKENS", 512);
    public static final double LLM_TEMPERATURE = getDouble("LLM_TEMPERATURE", 0.1);
    public static final int LLM_TIMEOUT = getInt("LLM_TIMEOUT", 120);
    public static final int LLM_RETRY_ATTEMPTS = getInt("LLM_RETRY_ATTEMPTS", 3);
    public static final int LLM_RETRY_DELAY = getInt("LLM_RETRY_DELAY", 2);

    // Embedding (EmbeddingGemma 2 - 768 dimensions)
    public static final String EMBEDDING_MODEL = get("EMBEDDING_MODEL", "google/embeddinggemma-2");
    public static final String EMBEDDING_API_URL = get("EMBEDDING_API_URL", "");
    public static final String HF_TOKEN = get("HF_TOKEN", "");
    public static final int EMBEDDING_DIMENSION = getInt("EMBEDDING_DIMENSION", 768);

    // Document Ingestion & Storage
    public static final int CHUNK_SIZE = getInt("CHUNK_SIZE", 512);
    public static final int CHUNK_OVERLAP = getInt("CHUNK_OVERLAP", 64);
    public static final int MAX_FILE_SIZE_MB = getInt("MAX_FILE_SIZE_MB", 50);
    public static final String ALLOWED_EXTENSIONS = get("ALLOWED_EXTENSIONS", ".pdf,.doc,.docx,.pptx,.txt");
    public static final String VECTOR_STORE_PATH = get("VECTOR_STORE_PATH", "./data/vector_store.json");
}
