package com.rag.service;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Thread-safe Prometheus metrics collector for HTTP requests and JVM runtime gauges.
 */
public class MetricsCollector {
    private final Map<String, AtomicLong> requestCounters = new ConcurrentHashMap<>();
    private final AtomicLong totalDurationMs = new AtomicLong(0);
    private final AtomicLong totalRequests = new AtomicLong(0);

    public void recordRequest(String method, String path, int status, long durationMs) {
        String key = String.format("http_requests_total{method=\"%s\",path=\"%s\",status=\"%d\"}", method, path, status);
        requestCounters.computeIfAbsent(key, k -> new AtomicLong(0)).incrementAndGet();
        totalDurationMs.addAndGet(durationMs);
        totalRequests.incrementAndGet();
    }

    public String exportPrometheus(int docCount, int chunkCount) {
        StringBuilder sb = new StringBuilder();

        // 1. HTTP Request Counters
        sb.append("# HELP http_requests_total Total number of HTTP requests processed\n");
        sb.append("# TYPE http_requests_total counter\n");
        for (Map.Entry<String, AtomicLong> entry : requestCounters.entrySet()) {
            sb.append(entry.getKey()).append(" ").append(entry.getValue().get()).append("\n");
        }

        // 2. Average Latency Gauge
        long count = totalRequests.get();
        double avgLatency = count > 0 ? (double) totalDurationMs.get() / count : 0.0;
        sb.append("# HELP rag_request_duration_ms_avg Average HTTP request duration in milliseconds\n");
        sb.append("# TYPE rag_request_duration_ms_avg gauge\n");
        sb.append(String.format("rag_request_duration_ms_avg %.2f\n", avgLatency));

        // 3. JVM Memory Gauges
        Runtime rt = Runtime.getRuntime();
        long usedMem = rt.totalMemory() - rt.freeMemory();
        long maxMem = rt.maxMemory();
        sb.append("# HELP jvm_memory_used_bytes Used JVM heap memory in bytes\n");
        sb.append("# TYPE jvm_memory_used_bytes gauge\n");
        sb.append("jvm_memory_used_bytes ").append(usedMem).append("\n");

        sb.append("# HELP jvm_memory_max_bytes Maximum JVM heap memory in bytes\n");
        sb.append("# TYPE jvm_memory_max_bytes gauge\n");
        sb.append("jvm_memory_max_bytes ").append(maxMem).append("\n");

        // 4. Document & Chunk Gauges
        sb.append("# HELP rag_documents_total Total number of indexed documents\n");
        sb.append("# TYPE rag_documents_total gauge\n");
        sb.append("rag_documents_total ").append(docCount).append("\n");

        sb.append("# HELP rag_chunks_total Total number of indexed chunks in vector store\n");
        sb.append("# TYPE rag_chunks_total gauge\n");
        sb.append("rag_chunks_total ").append(chunkCount).append("\n");

        return sb.toString();
    }
}
