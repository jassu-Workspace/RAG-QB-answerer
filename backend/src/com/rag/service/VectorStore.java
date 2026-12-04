package com.rag.service;

import com.rag.Config;
import com.rag.model.Chunk;
import com.rag.model.DocumentInfo;
import com.rag.model.Source;
import com.rag.util.Json;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Thread-safe vector store with cosine similarity retrieval, atomic persistence, and shutdown hook.
 * // ponytail: In-memory ConcurrentHashMap + atomic JSON persistence; upgrade path: pgvector / ChromaDB if multi-million chunk scale.
 */
public class VectorStore {
    private final Map<String, DocumentInfo> documents = new ConcurrentHashMap<>();
    private final List<Chunk> chunks = new CopyOnWriteArrayList<>();
    private final Path persistPath;

    public VectorStore() {
        this.persistPath = Path.of(Config.VECTOR_STORE_PATH);
        load();
        // Register shutdown hook for safe flushing on SIGTERM/SIGINT
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            System.out.println("[INFO] Flushing vector store to disk before shutdown...");
            save();
        }));
    }

    public synchronized void addDocument(DocumentInfo doc, List<Chunk> newChunks) {
        documents.put(doc.docId(), doc);
        chunks.addAll(newChunks);
        save();
    }

    public List<DocumentInfo> listDocuments() {
        return new ArrayList<>(documents.values());
    }

    public synchronized int deleteDocument(String docId) {
        if (!documents.containsKey(docId)) {
            return -1;
        }
        documents.remove(docId);
        int before = chunks.size();
        chunks.removeIf(c -> c.docId().equals(docId));
        int removed = before - chunks.size();
        save();
        return removed;
    }

    public List<Source> search(float[] queryVec, int topK, String docIdFilter) {
        List<ScoredChunk> scored = scoreChunks(queryVec, docIdFilter);
        List<Source> results = new ArrayList<>();
        int limit = Math.min(topK, scored.size());
        for (int i = 0; i < limit; i++) {
            ScoredChunk sc = scored.get(i);
            String preview = sc.chunk.text();
            if (preview.length() > 200) {
                preview = preview.substring(0, 197) + "...";
            }
            results.add(new Source(
                sc.chunk.chunkId(),
                sc.chunk.sourceFile(),
                sc.chunk.chunkIndex(),
                sc.score,
                preview
            ));
        }
        return results;
    }

    public List<Chunk> getChunksForQuery(float[] queryVec, int topK, String docIdFilter) {
        List<ScoredChunk> scored = scoreChunks(queryVec, docIdFilter);
        List<Chunk> results = new ArrayList<>();
        int limit = Math.min(topK, scored.size());
        for (int i = 0; i < limit; i++) {
            results.add(scored.get(i).chunk);
        }
        return results;
    }

    private List<ScoredChunk> scoreChunks(float[] queryVec, String docIdFilter) {
        List<ScoredChunk> scored = new ArrayList<>();
        for (Chunk chunk : chunks) {
            if (docIdFilter != null && !docIdFilter.isBlank() && !chunk.docId().equals(docIdFilter)) {
                continue;
            }
            double score = Embedder.cosineSimilarity(queryVec, chunk.embedding());
            scored.add(new ScoredChunk(chunk, score));
        }
        scored.sort((a, b) -> Double.compare(b.score, a.score));
        return scored;
    }

    public int getDocumentCount() {
        return documents.size();
    }

    public int getChunkCount() {
        return chunks.size();
    }

    /**
     * Atomically writes data to a temporary file before renaming, preventing corruption.
     */
    public synchronized void save() {
        try {
            if (persistPath.getParent() != null) {
                Files.createDirectories(persistPath.getParent());
            }

            Map<String, Object> root = new LinkedHashMap<>();
            List<Map<String, Object>> docList = new ArrayList<>();
            for (DocumentInfo d : documents.values()) {
                docList.add(d.toMap());
            }
            root.put("documents", docList);

            List<Map<String, Object>> chunkList = new ArrayList<>();
            for (Chunk c : chunks) {
                chunkList.add(c.toMap());
            }
            root.put("chunks", chunkList);

            Path tempFile = persistPath.resolveSibling(persistPath.getFileName() + ".tmp." + System.currentTimeMillis());
            Files.writeString(tempFile, Json.stringify(root));
            try {
                Files.move(tempFile, persistPath, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (Exception moveEx) {
                Files.move(tempFile, persistPath, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            System.err.println("[ERROR] Failed to persist vector store: " + e.getMessage());
        }
    }

    @SuppressWarnings("unchecked")
    private synchronized void load() {
        if (!Files.exists(persistPath)) return;
        try {
            String content = Files.readString(persistPath);
            Map<String, Object> root = Json.parseObject(content);
            List<Object> docList = (List<Object>) root.get("documents");
            if (docList != null) {
                for (Object item : docList) {
                    Map<String, Object> m = (Map<String, Object>) item;
                    DocumentInfo d = new DocumentInfo(
                        (String) m.get("doc_id"),
                        (String) m.get("filename"),
                        (String) m.get("file_type"),
                        ((Number) m.get("file_size_bytes")).longValue(),
                        ((Number) m.get("chunk_count")).intValue(),
                        (String) m.get("uploaded_at")
                    );
                    documents.put(d.docId(), d);
                }
            }

            List<Object> chunkList = (List<Object>) root.get("chunks");
            if (chunkList != null) {
                for (Object item : chunkList) {
                    Map<String, Object> m = (Map<String, Object>) item;
                    chunks.add(Chunk.fromMap(m));
                }
            }
        } catch (Exception e) {
            System.err.println("[WARN] Failed to load vector store from " + persistPath + ": " + e.getMessage());
        }
    }

    private record ScoredChunk(Chunk chunk, double score) {}
}
