package com.rag;

import com.rag.service.Chunker;
import com.rag.service.DocumentParser;
import com.rag.service.QuestionBankService;
import com.rag.service.RateLimiter;
import com.rag.service.Embedder;
import com.rag.service.ReportGenerator;
import com.rag.util.Json;
import com.rag.model.QuestionItem;
import com.rag.model.QuestionAnswerResult;
import com.rag.model.Source;

import java.io.ByteArrayInputStream;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

public class TestRunner {
    private static int passed = 0, failed = 0;

    public static void main(String[] args) {
        testChunker();
        testJson();
        testEmbedder();
        testRateLimiter();
        testQuestionBank();
        testReportExports();
        testDocumentParser();
        System.out.printf("%n=== %d passed, %d failed ===%n", passed, failed);
        if (failed > 0) System.exit(1);
    }

    static void eq(Object exp, Object act, String msg) {
        if (Objects.equals(exp, act)) { passed++; System.out.println("  PASS " + msg); }
        else { failed++; System.out.printf("  FAIL %s%n    expected=%s%n    actual  =%s%n", msg, exp, act); }
    }
    static void ok(boolean cond, String msg) {
        if (cond) { passed++; System.out.println("  PASS " + msg); }
        else { failed++; System.out.println("  FAIL " + msg); }
    }

    static void testChunker() {
        System.out.println("[Chunker]");
        List<String> c = Chunker.chunkText("word ".repeat(100).trim(), 50, 10);
        ok(c.size() >= 2, "splits long text into multiple chunks");
        ok(c.stream().allMatch(s -> s.length() <= 55), "chunks respect size bound");

        List<String> single = Chunker.chunkText("short text", 512, 64);
        eq(1, single.size(), "short text produces single chunk");
        eq("short text", single.get(0), "short text unchanged");

        List<String> empty = Chunker.chunkText("", 100, 10);
        eq(0, empty.size(), "empty text produces no chunks");
    }

    static void testJson() {
        System.out.println("[Json]");
        String s = "{\"name\":\"test\",\"count\":42,\"active\":true,\"nested\":{\"a\":1},\"arr\":[1,2,3]}";
        Map<String, Object> m = Json.parseObject(s);
        eq("test", m.get("name"), "parses string value");
        eq(42, m.get("count"), "parses integer value");
        eq(true, m.get("active"), "parses boolean value");
        ok(m.get("nested") instanceof Map, "parses nested object");
        ok(m.get("arr") instanceof List, "parses array");

        String round = Json.stringify(m);
        ok(round.contains("\"name\":\"test\""), "stringify produces valid JSON");
        ok(round.contains("\"count\":42"), "stringify preserves values");

        Map<String, Object> special = new LinkedHashMap<>();
        special.put("key", "value\nwith\ttabs and \"quotes\"");
        String escaped = Json.stringify(special);
        char bs = (char) 92;
        ok(escaped.contains(bs + "n") && escaped.contains(bs + "t") && escaped.contains(bs + "\""), "escapes special chars");
    }

    static void testEmbedder() {
        System.out.println("[Embedder]");
        float[] v1 = Embedder.embed("hello world");
        float[] v2 = Embedder.embed("hello world");
        float[] v3 = Embedder.embed("completely different text");

        eq(Embedder.DIMENSIONS, v1.length, "embedding has correct dimension");
        double sim = Embedder.cosineSimilarity(v1, v2);
        ok(sim > 0.99, "identical text has similarity ~1.0 (got " + String.format("%.4f", sim) + ")");
        double diff = Embedder.cosineSimilarity(v1, v3);
        ok(diff < 0.99, "different text has lower similarity (got " + String.format("%.4f", diff) + ")");

        double norm = 0;
        for (float f : v1) norm += f * f;
        ok(Math.abs(norm - 1.0) < 0.01, "embedding is L2-normalized");
    }

    static void testRateLimiter() {
        System.out.println("[RateLimiter]");
        RateLimiter rl = new RateLimiter();
        String ip = "10.0.0.1";
        int allowed = 0;
        for (int i = 0; i < 5; i++) {
            if (rl.check(ip, "/query").allowed()) allowed++;
        }
        eq(5, allowed, "allows 5 requests under limit");

        RateLimiter rl2 = new RateLimiter();
        for (int i = 0; i < 10; i++) rl2.check(ip, "/upload");
        ok(!rl2.check(ip, "/upload").allowed(), "denies 11th upload request");
        ok(rl2.check("10.0.0.2", "/upload").allowed(), "different IP not throttled");
    }

    static void testQuestionBank() {
        System.out.println("[QuestionBankService]");
        String text = "1. What is RAG?\n2. How does embedding work?\n3. Why use cosine similarity?\n";
        List<QuestionItem> qs = QuestionBankService.parseQuestions(text);
        eq(3, qs.size(), "parses 3 numbered questions");
        ok(qs.get(0).text().contains("RAG"), "first question contains 'RAG'");

        String rubric = "1. Explain virtual threads. CO2 L3 (5M)";
        List<QuestionItem> cleaned = QuestionBankService.parseQuestions(rubric);
        ok(cleaned.get(0).text().contains("virtual threads"), "strips CO/L/marks from question");
        ok(!cleaned.get(0).text().contains("CO2"), "removes CO2 tag");
        ok(!cleaned.get(0).text().contains("L3"), "removes L3 tag");
        ok(!cleaned.get(0).text().contains("5M"), "removes marks");
        eq(5, cleaned.get(0).marks(), "parses 5 marks correctly");

        eq(2, QuestionBankService.extractMarks("Define Ohm's law. (2M)"), "extracts 2M marks");
        eq(6, QuestionBankService.extractMarks("Explain Bridge Rectifier with circuit diagram. [6 Marks]"), "extracts [6 Marks]");
        eq(10, QuestionBankService.extractMarks("Essay: Discuss 8086 microprocessor internal architecture"), "extracts 10 marks for Essay");

        // Verify domain-specific circuit diagram generation for 6M electronics question
        String diag = QuestionBankService.generateDeterministicDiagram("Explain Bridge Rectifier with circuit diagram", Collections.emptyList(), 6);
        ok(diag != null && (diag.contains("Transformer") || diag.contains("Rectification") || diag.contains("Diode")), "generates domain-specific rectifier circuit diagram");

        double eta = QuestionBankService.estimateEtaSeconds(10, 100);
        ok(eta > 22.0, "ETA scales with question count (got " + eta + ")");
    }

    static void testReportExports() {
        System.out.println("[ReportGenerator]");
        List<Source> dummySources = List.of(
            new Source("c_1", "textbook.pdf", 3, 0.89, "Relevant passage text")
        );
        QuestionAnswerResult qar = new QuestionAnswerResult(
            1,
            "Explain Bridge Rectifier (6M)",
            "A bridge rectifier converts AC to DC using four diodes in bridge configuration.",
            "flowchart",
            "graph LR\n  AC --> Bridge --> Load",
            dummySources,
            120,
            50,
            60
        );
        List<QuestionAnswerResult> results = List.of(qar);
        List<String> docs = List.of("textbook.pdf");

        // 1. HTML Monochrome
        String html = ReportGenerator.generateHtmlMonochrome("Synthesis Report", "User", results, docs);
        ok(!html.contains("Reference Citations"), "HTML export does NOT contain Reference Citations");
        ok(!html.contains("sources-table"), "HTML export does NOT contain citations table");
        ok(html.contains("Bridge Rectifier"), "HTML export contains question");

        // 2. Markdown
        String md = ReportGenerator.generateMarkdown("Synthesis Report", "User", results, docs);
        ok(!md.contains("Reference Citations"), "Markdown export does NOT contain Reference Citations");
        ok(!md.contains("| Source File |"), "Markdown export does NOT contain citations table");
        ok(md.contains("Bridge Rectifier"), "Markdown export contains question");

        // 3. Word .doc
        String doc = ReportGenerator.generateWordDoc("Synthesis Report", "User", results, docs);
        ok(!doc.contains("Reference Citations"), "Word .doc export does NOT contain Reference Citations");
        ok(doc.contains("<w:View>Print</w:View>"), "Word .doc export includes Word Print View directive");

        // 4. Word .docx native zip package
        try {
            byte[] docx = ReportGenerator.generateDocx("Synthesis Report", "User", results, docs);
            ok(docx != null && docx.length > 500, "Word .docx generates non-empty byte package");

            // Verify it is a valid ZIP archive containing Word OpenXML files
            Set<String> entries = new HashSet<>();
            try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(docx))) {
                ZipEntry entry;
                while ((entry = zis.getNextEntry()) != null) {
                    entries.add(entry.getName());
                }
            }
            ok(entries.contains("[Content_Types].xml"), "DOCX contains [Content_Types].xml");
            ok(entries.contains("word/document.xml"), "DOCX contains word/document.xml");
            ok(entries.contains("word/styles.xml"), "DOCX contains word/styles.xml");
        } catch (Exception e) {
            failed++;
            System.out.println("  FAIL generateDocx threw: " + e.getMessage());
        }
    }

    static void testDocumentParser() {
        System.out.println("[DocumentParser]");
        try {
            String txt = DocumentParser.extractText("test.txt", "Hello World".getBytes());
            eq("Hello World", txt, "extracts plain text");
        } catch (Exception e) {
            failed++; System.out.println("  FAIL txt extraction threw: " + e.getMessage());
        }

        try {
            DocumentParser.extractText("fake.pdf", "not a pdf".getBytes());
            failed++; System.out.println("  FAIL should reject invalid PDF header");
        } catch (Exception e) {
            ok(e.getMessage().contains("%PDF-"), "rejects invalid PDF header");
        }

        try {
            DocumentParser.extractText("fake.docx", new byte[0]);
        } catch (Exception e) {
            ok(true, "empty docx throws (expected)");
        }

        // Test .doc extractions
        try {
            String htmlDoc = "<html xmlns:w='urn:schemas-microsoft-com:office:word'><body>"
                + "<h1>Architecture Report</h1><p>Retrieval-Augmented Generation with Java 21.</p></body></html>";
            String extractedHtml = DocumentParser.extractText("report.doc", htmlDoc.getBytes());
            ok(extractedHtml.contains("Architecture Report"), "extracts HTML Word .doc heading");
            ok(extractedHtml.contains("Retrieval-Augmented Generation"), "extracts HTML Word .doc paragraph");
        } catch (Exception e) {
            failed++; System.out.println("  FAIL HTML .doc extraction threw: " + e.getMessage());
        }

        try {
            String rtfDoc = "{\\rtf1\\ansi{\\fonttbl\\f0\\fswiss Helvetica;} Welcome to the RAG knowledge platform.\\par Next section text.}";
            String extractedRtf = DocumentParser.extractText("document.doc", rtfDoc.getBytes());
            ok(extractedRtf.contains("Welcome to the RAG knowledge platform"), "extracts RTF .doc text");
            ok(extractedRtf.contains("Next section text"), "extracts RTF .doc paragraph");
        } catch (Exception e) {
            failed++; System.out.println("  FAIL RTF .doc extraction threw: " + e.getMessage());
        }

        try {
            byte[] binaryDoc = createSampleCfbfDoc("Binary Word 97 document text extraction.");
            String extractedBin = DocumentParser.extractText("notes.doc", binaryDoc);
            eq("Binary Word 97 document text extraction.", extractedBin, "extracts binary CFBF Word .doc text via Piece Table");
        } catch (Exception e) {
            failed++; System.out.println("  FAIL binary CFBF .doc extraction threw: " + e.getMessage());
        }

        try {
            DocumentParser.extractText("spoofed.doc", new byte[] {0, 0, 0, 0, 0, 0, 0, 0});
            failed++; System.out.println("  FAIL should reject spoofed null-byte .doc");
        } catch (Exception e) {
            ok(e.getMessage().contains("Spoofed"), "rejects spoofed binary null-byte .doc");
        }
    }

    private static byte[] createSampleCfbfDoc(String text) {
        byte[] textBytes = text.getBytes(java.nio.charset.StandardCharsets.ISO_8859_1);
        byte[] doc = new byte[2560];
        byte[] magic = new byte[]{(byte) 0xD0, (byte) 0xCF, 0x11, (byte) 0xE0, (byte) 0xA1, (byte) 0xB1, 0x1A, (byte) 0xE1};
        System.arraycopy(magic, 0, doc, 0, 8);
        putShortLe(doc, 30, 9);
        putShortLe(doc, 32, 6);
        putIntLe(doc, 44, 1);
        putIntLe(doc, 48, 1);
        putIntLe(doc, 56, 4096);
        putIntLe(doc, 60, 0xFFFFFFFE);
        putIntLe(doc, 68, 0xFFFFFFFE);
        putIntLe(doc, 76, 0);
        for (int i = 1; i < 109; i++) putIntLe(doc, 76 + i * 4, 0xFFFFFFFF);

        int fatBase = 512;
        putIntLe(doc, fatBase, 0xFFFFFFFD);
        putIntLe(doc, fatBase + 4, 0xFFFFFFFE);
        putIntLe(doc, fatBase + 8, 0xFFFFFFFE);
        putIntLe(doc, fatBase + 12, 0xFFFFFFFE);
        for (int i = 4; i < 128; i++) putIntLe(doc, fatBase + i * 4, 0xFFFFFFFF);

        int dirBase = 1024;
        byte[] rootName = "Root Entry\0".getBytes(java.nio.charset.StandardCharsets.UTF_16LE);
        System.arraycopy(rootName, 0, doc, dirBase, rootName.length);
        putShortLe(doc, dirBase + 64, rootName.length);
        doc[dirBase + 66] = 5;
        putIntLe(doc, dirBase + 68, 1);
        putIntLe(doc, dirBase + 72, 2);
        putIntLe(doc, dirBase + 76, 1);
        putIntLe(doc, dirBase + 116, 0xFFFFFFFE);
        putIntLe(doc, dirBase + 120, 0);

        int ent1 = dirBase + 128;
        byte[] wdName = "WordDocument\0".getBytes(java.nio.charset.StandardCharsets.UTF_16LE);
        System.arraycopy(wdName, 0, doc, ent1, wdName.length);
        putShortLe(doc, ent1 + 64, wdName.length);
        doc[ent1 + 66] = 2;
        putIntLe(doc, ent1 + 68, 0xFFFFFFFF);
        putIntLe(doc, ent1 + 72, 2);
        putIntLe(doc, ent1 + 76, 0xFFFFFFFF);
        putIntLe(doc, ent1 + 116, 2);
        putIntLe(doc, ent1 + 120, 512);

        int ent2 = dirBase + 256;
        byte[] tblName = "1Table\0".getBytes(java.nio.charset.StandardCharsets.UTF_16LE);
        System.arraycopy(tblName, 0, doc, ent2, tblName.length);
        putShortLe(doc, ent2 + 64, tblName.length);
        doc[ent2 + 66] = 2;
        putIntLe(doc, ent2 + 68, 0xFFFFFFFF);
        putIntLe(doc, ent2 + 72, 0xFFFFFFFF);
        putIntLe(doc, ent2 + 76, 0xFFFFFFFF);
        putIntLe(doc, ent2 + 116, 3);
        putIntLe(doc, ent2 + 120, 512);

        int wdBase = 1536;
        putShortLe(doc, wdBase, 0xA5EC);
        putShortLe(doc, wdBase + 2, 0x00C1);
        putShortLe(doc, wdBase + 10, 0x0200);
        putShortLe(doc, wdBase + 32, 14);
        putShortLe(doc, wdBase + 62, 22);
        putShortLe(doc, wdBase + 152, 68);
        putIntLe(doc, wdBase + 418, 0);
        putIntLe(doc, wdBase + 422, 21);

        int textOffsetInWd = 450;
        System.arraycopy(textBytes, 0, doc, wdBase + textOffsetInWd, textBytes.length);

        int tblBase = 2048;
        doc[tblBase] = 0x02;
        putIntLe(doc, tblBase + 1, 16);
        putIntLe(doc, tblBase + 5, 0);
        putIntLe(doc, tblBase + 9, textBytes.length);
        putShortLe(doc, tblBase + 13, 0);
        int fcVal = 0x40000000 | (textOffsetInWd * 2);
        putIntLe(doc, tblBase + 15, fcVal);
        putShortLe(doc, tblBase + 19, 0);

        return doc;
    }

    private static void putShortLe(byte[] b, int off, int val) {
        b[off] = (byte) (val & 0xFF);
        b[off + 1] = (byte) ((val >> 8) & 0xFF);
    }

    private static void putIntLe(byte[] b, int off, int val) {
        b[off] = (byte) (val & 0xFF);
        b[off + 1] = (byte) ((val >> 8) & 0xFF);
        b[off + 2] = (byte) ((val >> 16) & 0xFF);
        b[off + 3] = (byte) ((val >> 24) & 0xFF);
    }
}
