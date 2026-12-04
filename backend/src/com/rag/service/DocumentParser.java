package com.rag.service;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.Inflater;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * High-performance, zero-dependency document text extractor with binary signature verification
 * and native FlateDecode PDF decompression. Supports TXT, DOC, DOCX, PPTX, and PDF.
 * // ponytail: Standard library extraction handles txt, doc, docx, pptx and FlateDecode pdfs; upgrade path: Apache PDFBox for complex layout OCR.
 */
public class DocumentParser {

    private static final Pattern PDF_BT_ET_PATTERN = Pattern.compile("BT\\s+(.*?)\\s+ET", Pattern.DOTALL);
    private static final Pattern PDF_OPERATOR_PATTERN = Pattern.compile(
        "/(F\\d+)\\s+[\\d\\.]+\\s+Tf|\\[(.*?)\\]\\s*TJ|(?:<([0-9a-fA-F]+)>|\\(([^()\\\\]*(?:\\\\.[^()\\\\]*)*)\\))\\s*(?:Tj|['\"])",
        Pattern.DOTALL
    );
    private static final Pattern PDF_TJ_TOKEN_PATTERN = Pattern.compile(
        "<([0-9a-fA-F]+)>|\\(([^()\\\\]*(?:\\\\.[^()\\\\]*)*)\\)",
        Pattern.DOTALL
    );

    public static String extractText(String filename, byte[] bytes) throws IOException {
        if (bytes == null || bytes.length == 0) {
            throw new IllegalArgumentException("Document is empty.");
        }

        String lower = filename.toLowerCase();

        if (lower.endsWith(".txt")) {
            // Verify TXT doesn't contain binary null bytes
            int checkLen = Math.min(bytes.length, 512);
            for (int i = 0; i < checkLen; i++) {
                if (bytes[i] == 0) {
                    throw new IllegalArgumentException("Spoofed file: TXT document contains binary null bytes.");
                }
            }
            return new String(bytes, StandardCharsets.UTF_8).trim();
        } else if (lower.endsWith(".docx")) {
            validateZipHeader(bytes, "DOCX");
            return extractDocx(bytes);
        } else if (lower.endsWith(".doc")) {
            return extractDoc(bytes);
        } else if (lower.endsWith(".pptx")) {
            validateZipHeader(bytes, "PPTX");
            return extractPptx(bytes);
        } else if (lower.endsWith(".pdf")) {
            validatePdfHeader(bytes);
            return extractPdf(bytes);
        } else {
            throw new IllegalArgumentException("Unsupported file type: " + filename);
        }
    }

    private static void validateZipHeader(byte[] bytes, String format) {
        if (bytes.length < 4 || bytes[0] != 0x50 || bytes[1] != 0x4B || bytes[2] != 0x03 || bytes[3] != 0x04) {
            throw new IllegalArgumentException("Spoofed file: " + format + " file lacks valid ZIP binary signature.");
        }
    }

    private static void validatePdfHeader(byte[] bytes) {
        if (bytes.length < 5 || bytes[0] != 0x25 || bytes[1] != 0x50 || bytes[2] != 0x44 || bytes[3] != 0x46 || bytes[4] != 0x2D) {
            throw new IllegalArgumentException("Spoofed file: PDF file lacks valid %PDF- binary header.");
        }
    }

    private static String extractDocx(byte[] bytes) throws IOException {
        StringBuilder sb = new StringBuilder();
        Pattern pPattern = Pattern.compile("<w:p\\b[^>]*>(.*?)</w:p>", Pattern.DOTALL);
        Pattern tPattern = Pattern.compile("<w:t\\b[^>]*>(.*?)</w:t>", Pattern.DOTALL);

        try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(bytes))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                if ("word/document.xml".equals(entry.getName())) {
                    String content = new String(zis.readAllBytes(), StandardCharsets.UTF_8);
                    Matcher pMatcher = pPattern.matcher(content);
                    while (pMatcher.find()) {
                        String pContent = pMatcher.group(1);
                        Matcher tMatcher = tPattern.matcher(pContent);
                        StringBuilder pText = new StringBuilder();
                        while (tMatcher.find()) {
                            pText.append(unescapeXml(tMatcher.group(1)));
                        }
                        String line = pText.toString().trim();
                        if (!line.isEmpty()) {
                            sb.append(line).append("\n");
                        }
                    }
                    break;
                }
            }
        }
        return sb.toString().trim();
    }

    private static String extractPptx(byte[] bytes) throws IOException {
        StringBuilder sb = new StringBuilder();
        Pattern textPattern = Pattern.compile("<a:t\\b[^>]*>(.*?)</a:t>", Pattern.DOTALL);
        try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(bytes))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                if (entry.getName().startsWith("ppt/slides/slide") && entry.getName().endsWith(".xml")) {
                    String content = new String(zis.readAllBytes(), StandardCharsets.UTF_8);
                    Matcher m = textPattern.matcher(content);
                    while (m.find()) {
                        sb.append(unescapeXml(m.group(1))).append(" ");
                    }
                    sb.append("\n");
                }
            }
        }
        return sb.toString().trim();
    }

    private static String unescapeXml(String text) {
        if (text == null) return "";
        return text
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'");
    }

    private static String extractPdf(byte[] bytes) {
        String raw = new String(bytes, StandardCharsets.ISO_8859_1);

        // 1. Gather all streams (uncompressed and decompressed)
        List<String> streams = new ArrayList<>();
        extractAllStreams(bytes, raw, streams);

        // 2. Discover Font objects -> ToUnicode mappings
        Map<String, Map<String, String>> fontCmaps = new HashMap<>();
        Map<String, String> fallbackCmap = new HashMap<>();
        discoverFontCmaps(raw, streams, fontCmaps, fallbackCmap);

        // 3. Extract text from BT...ET blocks across all streams
        StringBuilder sb = new StringBuilder();
        for (String streamContent : streams) {
            Matcher btMatcher = PDF_BT_ET_PATTERN.matcher(streamContent);
            while (btMatcher.find()) {
                parseTextFromBtEt(btMatcher.group(1), sb, fontCmaps, fallbackCmap);
            }
        }

        // Also search raw byte stream if no streams produced text
        if (sb.length() == 0) {
            Matcher btMatcher = PDF_BT_ET_PATTERN.matcher(raw);
            while (btMatcher.find()) {
                parseTextFromBtEt(btMatcher.group(1), sb, fontCmaps, fallbackCmap);
            }
        }

        String result = sb.toString().trim();
        if (result.isEmpty()) {
            throw new IllegalArgumentException("Spoofed or image-only file: PDF document contains no extractable text.");
        }
        return result;
    }

    private static void extractAllStreams(byte[] bytes, String raw, List<String> streams) {
        int streamIdx = 0;
        while ((streamIdx = raw.indexOf("stream", streamIdx)) != -1) {
            int dictStart = Math.max(0, streamIdx - 400);
            String dict = raw.substring(dictStart, streamIdx);

            int dataStart = streamIdx + 6;
            if (dataStart < bytes.length && bytes[dataStart] == '\r') dataStart++;
            if (dataStart < bytes.length && bytes[dataStart] == '\n') dataStart++;

            int endStreamIdx = raw.indexOf("endstream", dataStart);
            if (endStreamIdx == -1) break;

            int len = endStreamIdx - dataStart;
            if (len > 0 && len <= bytes.length - dataStart) {
                byte[] streamBytes = new byte[len];
                System.arraycopy(bytes, dataStart, streamBytes, 0, len);

                // Add uncompressed stream representation
                String uncompressed = new String(streamBytes, StandardCharsets.ISO_8859_1);
                streams.add(uncompressed);

                if (dict.contains("/FlateDecode")) {
                    try {
                        byte[] decompressed = decompressZlib(streamBytes);
                        streams.add(new String(decompressed, StandardCharsets.ISO_8859_1));
                    } catch (Exception ignored) {}
                }
            }

            streamIdx = endStreamIdx + 9;
        }
    }

    private static void discoverFontCmaps(
        String raw,
        List<String> streams,
        Map<String, Map<String, String>> fontCmaps,
        Map<String, String> fallbackCmap
    ) {
        // Find font references: /(F\d+)\s+(\d+)\s+0\s+R
        Map<String, Integer> fontObjMap = new HashMap<>();
        Matcher fontRefMatcher = Pattern.compile("/(F\\d+)\\s+(\\d+)\\s+0\\s+R").matcher(raw);
        while (fontRefMatcher.find()) {
            fontObjMap.put(fontRefMatcher.group(1), Integer.parseInt(fontRefMatcher.group(2)));
        }

        for (Map.Entry<String, Integer> entry : fontObjMap.entrySet()) {
            String fontName = entry.getKey();
            int fontObjNum = entry.getValue();

            Matcher objMatcher = Pattern.compile(fontObjNum + "\\s+0\\s+obj\\s*(.*?)endobj", Pattern.DOTALL).matcher(raw);
            if (objMatcher.find()) {
                String objContent = objMatcher.group(1);
                Matcher toUnicodeMatcher = Pattern.compile("/ToUnicode\\s+(\\d+)\\s+0\\s+R").matcher(objContent);
                if (toUnicodeMatcher.find()) {
                    int cmapObjNum = Integer.parseInt(toUnicodeMatcher.group(1));
                    Matcher cmapStreamMatcher = Pattern.compile(cmapObjNum + "\\s+0\\s+obj\\s*<<.*?>>\\s*stream\\r?\\n(.*?)\\r?\\nendstream", Pattern.DOTALL).matcher(raw);
                    if (cmapStreamMatcher.find()) {
                        Map<String, String> cmap = parseCmap(cmapStreamMatcher.group(1));
                        fontCmaps.put(fontName, cmap);
                        fallbackCmap.putAll(cmap);
                    }
                }
            }
        }

        // Also parse any CMap blocks occurring anywhere in streams to populate fallbackCmap
        for (String stream : streams) {
            if (stream.contains("beginbfchar") || stream.contains("beginbfrange")) {
                Map<String, String> cmap = parseCmap(stream);
                fallbackCmap.putAll(cmap);
            }
        }
    }

    private static Map<String, String> parseCmap(String content) {
        Map<String, String> map = new HashMap<>();

        // beginbfchar
        Matcher bfMatcher = Pattern.compile("beginbfchar\\s*(.*?)\\s*endbfchar", Pattern.DOTALL).matcher(content);
        while (bfMatcher.find()) {
            Matcher pairMatcher = Pattern.compile("<([0-9a-fA-F]+)>\\s*<([0-9a-fA-F]+)>").matcher(bfMatcher.group(1));
            while (pairMatcher.find()) {
                String src = pairMatcher.group(1);
                String dst = pairMatcher.group(2);
                String key = normalizeHexKey(src);
                String value = decodeHexUnicode(dst);
                map.put(key, value);
            }
        }

        // beginbfrange
        Matcher rangeMatcher = Pattern.compile("beginbfrange\\s*(.*?)\\s*endbfrange", Pattern.DOTALL).matcher(content);
        while (rangeMatcher.find()) {
            Matcher tripletMatcher = Pattern.compile("<([0-9a-fA-F]+)>\\s*<([0-9a-fA-F]+)>\\s*<([0-9a-fA-F]+)>").matcher(rangeMatcher.group(1));
            while (tripletMatcher.find()) {
                try {
                    int sVal = Integer.parseInt(tripletMatcher.group(1), 16);
                    int eVal = Integer.parseInt(tripletMatcher.group(2), 16);
                    int dVal = Integer.parseInt(tripletMatcher.group(3), 16);
                    for (int c = sVal; c <= eVal; c++) {
                        String key = String.format("%04X", c);
                        char ch = (char) (dVal + (c - sVal));
                        map.put(key, String.valueOf(ch));
                    }
                } catch (Exception ignored) {}
            }
        }

        return map;
    }

    private static String normalizeHexKey(String hex) {
        if (hex.length() < 4) {
            return "0000".substring(hex.length()) + hex.toUpperCase();
        }
        return hex.toUpperCase();
    }

    private static String decodeHexUnicode(String hex) {
        StringBuilder sb = new StringBuilder();
        if (hex.length() % 4 == 0) {
            for (int i = 0; i < hex.length(); i += 4) {
                try {
                    int code = Integer.parseInt(hex.substring(i, i + 4), 16);
                    sb.append((char) code);
                } catch (Exception ignored) {}
            }
        } else if (hex.length() % 2 == 0) {
            for (int i = 0; i < hex.length(); i += 2) {
                try {
                    int code = Integer.parseInt(hex.substring(i, i + 2), 16);
                    sb.append((char) code);
                } catch (Exception ignored) {}
            }
        }
        return sb.toString();
    }

    private static byte[] decompressZlib(byte[] data) throws Exception {
        Inflater inflater = new Inflater();
        inflater.setInput(data);
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream(data.length * 2);
        byte[] buffer = new byte[1024];
        while (!inflater.finished()) {
            int count = inflater.inflate(buffer);
            if (count == 0) break;
            outputStream.write(buffer, 0, count);
        }
        inflater.end();
        return outputStream.toByteArray();
    }

    private static void parseTextFromBtEt(
        String block,
        StringBuilder sb,
        Map<String, Map<String, String>> fontCmaps,
        Map<String, String> fallbackCmap
    ) {
        String currentFont = "F1";
        StringBuilder lineBuilder = new StringBuilder();

        Matcher opMatcher = PDF_OPERATOR_PATTERN.matcher(block);
        while (opMatcher.find()) {
            if (opMatcher.group(1) != null) {
                currentFont = opMatcher.group(1);
            } else if (opMatcher.group(2) != null) {
                // [ ... ] TJ
                String tjArray = opMatcher.group(2);
                Matcher tokenMatcher = PDF_TJ_TOKEN_PATTERN.matcher(tjArray);
                while (tokenMatcher.find()) {
                    if (tokenMatcher.group(1) != null) {
                        decodeHexTokens(tokenMatcher.group(1), currentFont, fontCmaps, fallbackCmap, lineBuilder);
                    } else if (tokenMatcher.group(2) != null) {
                        lineBuilder.append(unescapePdfString(tokenMatcher.group(2)));
                    }
                }
            } else if (opMatcher.group(3) != null) {
                // <hex> Tj
                decodeHexTokens(opMatcher.group(3), currentFont, fontCmaps, fallbackCmap, lineBuilder);
            } else if (opMatcher.group(4) != null) {
                // (literal) Tj
                lineBuilder.append(unescapePdfString(opMatcher.group(4)));
            }
        }

        String line = lineBuilder.toString().trim();
        if (!line.isEmpty()) {
            sb.append(line).append("\n");
        }
    }

    private static void decodeHexTokens(
        String hexStr,
        String font,
        Map<String, Map<String, String>> fontCmaps,
        Map<String, String> fallbackCmap,
        StringBuilder out
    ) {
        Map<String, String> activeCmap = fontCmaps.getOrDefault(font, fallbackCmap);
        for (int i = 0; i < hexStr.length(); i += 4) {
            String chunk = hexStr.substring(i, Math.min(i + 4, hexStr.length()));
            String key = normalizeHexKey(chunk);
            String val = activeCmap.get(key);
            if (val == null) {
                val = fallbackCmap.get(key);
            }
            if (val != null) {
                out.append(val);
            } else if (chunk.length() == 4) {
                try {
                    int code = Integer.parseInt(chunk, 16);
                    if (code >= 32 && code <= 126) {
                        out.append((char) code);
                    }
                } catch (Exception ignored) {}
            }
        }
    }

    private static String unescapePdfString(String str) {
        return str
            .replace("\\n", "\n")
            .replace("\\r", "\r")
            .replace("\\t", "\t")
            .replace("\\(", "(")
            .replace("\\)", ")")
            .replace("\\\\", "\\");
    }

    // -------------------------------------------------------------
    // DOC (Word 97-2004 CFBF, Word-HTML, RTF) Extraction
    // -------------------------------------------------------------

    private static String extractDoc(byte[] bytes) throws IOException {
        if (bytes == null || bytes.length == 0) {
            throw new IllegalArgumentException("Spoofed or empty file: DOC document is empty.");
        }

        // 1. Binary OLE2 / Compound File Binary Format (.doc)
        if (isOleDoc(bytes)) {
            String text = extractOleDoc(bytes);
            if (text != null && !text.isBlank()) {
                return text;
            }
        }

        // 2. Rich Text Format (.rtf saved as .doc)
        if (isRtfDoc(bytes)) {
            String text = extractRtf(bytes);
            if (text != null && !text.isBlank()) {
                return text;
            }
        }

        // 3. Word HTML / XML / MHTML (.doc exported by synthesis or Word HTML)
        if (isHtmlOrXmlDoc(bytes)) {
            String text = extractHtmlOrXml(bytes);
            if (text != null && !text.isBlank()) {
                return text;
            }
        }

        // 4. Fallback: Plain text format (reject if contains binary null bytes)
        int nullCount = 0;
        int checkLen = Math.min(bytes.length, 512);
        for (int i = 0; i < checkLen; i++) {
            if (bytes[i] == 0) nullCount++;
        }
        if (nullCount <= 2) {
            String text = new String(bytes, StandardCharsets.UTF_8).trim();
            if (!text.isBlank()) {
                return text;
            }
        }

        throw new IllegalArgumentException("Spoofed or image-only file: DOC document contains no extractable text.");
    }

    private static boolean isOleDoc(byte[] bytes) {
        return bytes.length >= 8 &&
               bytes[0] == (byte) 0xD0 &&
               bytes[1] == (byte) 0xCF &&
               bytes[2] == (byte) 0x11 &&
               bytes[3] == (byte) 0xE0 &&
               bytes[4] == (byte) 0xA1 &&
               bytes[5] == (byte) 0xB1 &&
               bytes[6] == (byte) 0x1A &&
               bytes[7] == (byte) 0xE1;
    }

    private static String extractOleDoc(byte[] bytes) {
        if (bytes.length < 512) {
            throw new IllegalArgumentException("Spoofed file: DOC file lacks valid OLE2 CFBF header.");
        }

        int sectorShift = readShortLe(bytes, 30);
        if (sectorShift < 7 || sectorShift > 14) sectorShift = 9;
        int sectorSize = 1 << sectorShift;

        int numFatSectors = readIntLe(bytes, 44);
        int dirFirstSector = readIntLe(bytes, 48);
        int difatFirstSector = readIntLe(bytes, 68);
        int numDifatSectors = readIntLe(bytes, 72);
        int miniSectorShift = readShortLe(bytes, 32);
        if (miniSectorShift < 5 || miniSectorShift > 10) miniSectorShift = 6;
        int miniSectorSize = 1 << miniSectorShift;
        int miniFatFirstSector = readIntLe(bytes, 60);
        int numMiniFatSectors = readIntLe(bytes, 64);
        int miniCutoff = readIntLe(bytes, 56);
        if (miniCutoff <= 0) miniCutoff = 4096;

        int maxSectors = Math.max(1, bytes.length / sectorSize);

        // Collect FAT sector IDs
        List<Integer> fatSecIds = new ArrayList<>();
        int headerFatCount = Math.min(109, Math.max(0, numFatSectors));
        for (int i = 0; i < headerFatCount; i++) {
            int sec = readIntLe(bytes, 76 + i * 4);
            if (sec >= 0 && sec < maxSectors) {
                fatSecIds.add(sec);
            }
        }

        int curDifatSec = difatFirstSector;
        int difatVisited = 0;
        while (curDifatSec >= 0 && curDifatSec < maxSectors && difatVisited < numDifatSectors) {
            difatVisited++;
            int offset = (curDifatSec + 1) * sectorSize;
            if (offset + sectorSize > bytes.length) break;
            int entriesInDifat = (sectorSize / 4) - 1;
            for (int i = 0; i < entriesInDifat && fatSecIds.size() < numFatSectors; i++) {
                int sec = readIntLe(bytes, offset + i * 4);
                if (sec >= 0 && sec < maxSectors) {
                    fatSecIds.add(sec);
                }
            }
            curDifatSec = readIntLe(bytes, offset + entriesInDifat * 4);
        }

        // Build FAT array
        int totalFatEntries = fatSecIds.size() * (sectorSize / 4);
        int[] fat = new int[totalFatEntries];
        Arrays.fill(fat, -1);
        for (int i = 0; i < fatSecIds.size(); i++) {
            int secId = fatSecIds.get(i);
            int offset = (secId + 1) * sectorSize;
            int baseIdx = i * (sectorSize / 4);
            for (int j = 0; j < sectorSize / 4; j++) {
                if (offset + j * 4 + 4 <= bytes.length) {
                    fat[baseIdx + j] = readIntLe(bytes, offset + j * 4);
                }
            }
        }

        // Read Directory stream
        byte[] dirBytes = readStreamFromFat(bytes, sectorSize, fat, dirFirstSector, bytes.length);
        if (dirBytes.length < 128) return null;

        // Parse Directory entries
        int rootStartSec = -1;
        long rootStreamSize = 0;
        int wordDocStartSec = -1;
        long wordDocSize = 0;
        int table0StartSec = -1;
        long table0Size = 0;
        int table1StartSec = -1;
        long table1Size = 0;

        int numDirEntries = dirBytes.length / 128;
        for (int i = 0; i < numDirEntries; i++) {
            int entryOffset = i * 128;
            int nameLen = readShortLe(dirBytes, entryOffset + 64);
            String name = "";
            if (nameLen > 2 && nameLen <= 64) {
                name = new String(dirBytes, entryOffset, nameLen - 2, StandardCharsets.UTF_16LE);
            }
            int type = dirBytes[entryOffset + 66] & 0xFF;
            int startSec = readIntLe(dirBytes, entryOffset + 116);
            long streamSize = readLongLe(dirBytes, entryOffset + 120);

            if (type == 5) { // Root Storage
                rootStartSec = startSec;
                rootStreamSize = streamSize;
            } else if ("WordDocument".equalsIgnoreCase(name)) {
                wordDocStartSec = startSec;
                wordDocSize = streamSize;
            } else if ("0Table".equalsIgnoreCase(name)) {
                table0StartSec = startSec;
                table0Size = streamSize;
            } else if ("1Table".equalsIgnoreCase(name)) {
                table1StartSec = startSec;
                table1Size = streamSize;
            }
        }

        if (wordDocStartSec < 0 && wordDocSize <= 0) {
            return scanPrintableText(bytes);
        }

        // Read Mini Stream & Mini FAT
        byte[] miniStream = null;
        int[] miniFat = null;
        if (rootStartSec >= 0 && rootStreamSize > 0) {
            miniStream = readStreamFromFat(bytes, sectorSize, fat, rootStartSec, rootStreamSize);
        }
        if (miniFatFirstSector >= 0 && miniFatFirstSector < maxSectors && numMiniFatSectors > 0) {
            byte[] miniFatBytes = readStreamFromFat(bytes, sectorSize, fat, miniFatFirstSector, (long) numMiniFatSectors * sectorSize);
            miniFat = new int[miniFatBytes.length / 4];
            for (int i = 0; i < miniFat.length; i++) {
                miniFat[i] = readIntLe(miniFatBytes, i * 4);
            }
        }

        // Read streams
        byte[] wordDocBytes = readOleStream(bytes, sectorSize, fat, miniSectorSize, miniFat, miniStream, miniCutoff, wordDocStartSec, wordDocSize);
        byte[] table0Bytes = readOleStream(bytes, sectorSize, fat, miniSectorSize, miniFat, miniStream, miniCutoff, table0StartSec, table0Size);
        byte[] table1Bytes = readOleStream(bytes, sectorSize, fat, miniSectorSize, miniFat, miniStream, miniCutoff, table1StartSec, table1Size);

        if (wordDocBytes == null || wordDocBytes.length < 32) {
            return scanPrintableText(bytes);
        }

        // Piece table extraction
        String pieceTableText = extractTextFromWordPieceTable(wordDocBytes, table0Bytes, table1Bytes);
        if (pieceTableText != null && !pieceTableText.isBlank()) {
            return pieceTableText;
        }

        // Fallback: Scan WordDocument stream or entire document for printable text
        String fallbackWordDoc = scanPrintableText(wordDocBytes);
        if (fallbackWordDoc != null && !fallbackWordDoc.isBlank()) {
            return fallbackWordDoc;
        }

        return scanPrintableText(bytes);
    }

    private static byte[] readOleStream(
        byte[] fileBytes,
        int sectorSize,
        int[] fat,
        int miniSectorSize,
        int[] miniFat,
        byte[] miniStream,
        int miniCutoff,
        int startSec,
        long streamSize
    ) {
        if (startSec < 0 || streamSize <= 0) {
            return new byte[0];
        }
        if (streamSize < miniCutoff && miniStream != null && miniFat != null && miniStream.length > 0) {
            return readStreamFromMiniFat(miniStream, miniSectorSize, miniFat, startSec, streamSize);
        }
        return readStreamFromFat(fileBytes, sectorSize, fat, startSec, streamSize);
    }

    private static byte[] readStreamFromFat(byte[] fileBytes, int sectorSize, int[] fat, int startSec, long streamSize) {
        if (startSec < 0 || startSec >= fat.length || streamSize <= 0) {
            return new byte[0];
        }
        int size = (int) Math.min(streamSize, fileBytes.length);
        ByteArrayOutputStream baos = new ByteArrayOutputStream(size);
        int currentSec = startSec;
        Set<Integer> visited = new HashSet<>();
        while (currentSec >= 0 && currentSec < fat.length && !visited.contains(currentSec)) {
            visited.add(currentSec);
            int secOffset = (currentSec + 1) * sectorSize;
            if (secOffset >= fileBytes.length) break;
            int bytesToRead = (int) Math.min((long) sectorSize, streamSize - baos.size());
            bytesToRead = Math.min(bytesToRead, fileBytes.length - secOffset);
            if (bytesToRead <= 0) break;
            baos.write(fileBytes, secOffset, bytesToRead);
            if (baos.size() >= streamSize) break;
            currentSec = fat[currentSec];
            if (currentSec < 0) break;
        }
        return baos.toByteArray();
    }

    private static byte[] readStreamFromMiniFat(byte[] miniStream, int miniSectorSize, int[] miniFat, int startSec, long streamSize) {
        if (startSec < 0 || startSec >= miniFat.length || streamSize <= 0) {
            return new byte[0];
        }
        int size = (int) Math.min(streamSize, miniStream.length);
        ByteArrayOutputStream baos = new ByteArrayOutputStream(size);
        int currentSec = startSec;
        Set<Integer> visited = new HashSet<>();
        while (currentSec >= 0 && currentSec < miniFat.length && !visited.contains(currentSec)) {
            visited.add(currentSec);
            int secOffset = currentSec * miniSectorSize;
            if (secOffset >= miniStream.length) break;
            int bytesToRead = (int) Math.min((long) miniSectorSize, streamSize - baos.size());
            bytesToRead = Math.min(bytesToRead, miniStream.length - secOffset);
            if (bytesToRead <= 0) break;
            baos.write(miniStream, secOffset, bytesToRead);
            if (baos.size() >= streamSize) break;
            currentSec = miniFat[currentSec];
            if (currentSec < 0) break;
        }
        return baos.toByteArray();
    }

    private static String extractTextFromWordPieceTable(byte[] wordDoc, byte[] table0, byte[] table1) {
        if (wordDoc.length < 34) return null;

        int flags = readShortLe(wordDoc, 10);
        boolean use1Table = (flags & 0x0200) != 0;
        byte[] activeTable = use1Table ? table1 : table0;
        if (activeTable == null || activeTable.length == 0) {
            activeTable = use1Table ? table0 : table1;
        }
        if (activeTable == null || activeTable.length == 0) return null;

        int csw = readShortLe(wordDoc, 32);
        int cslwOffset = 34 + csw * 2;
        if (cslwOffset + 2 > wordDoc.length) return null;
        int cslw = readShortLe(wordDoc, cslwOffset);
        int fibRgOffset = cslwOffset + 2 + cslw * 4 + 2;

        if (fibRgOffset + 268 > wordDoc.length) return null;
        int fcClx = readIntLe(wordDoc, fibRgOffset + 264);
        int lcbClx = readIntLe(wordDoc, fibRgOffset + 268);

        if (fcClx < 0 || lcbClx <= 0 || fcClx + lcbClx > activeTable.length) {
            return null;
        }

        int cur = fcClx;
        int endClx = fcClx + lcbClx;
        while (cur < endClx) {
            int clxt = activeTable[cur] & 0xFF;
            if (clxt == 0x01) { // clxtGrpprl
                if (cur + 3 > endClx) break;
                int cb = readShortLe(activeTable, cur + 1);
                cur += 3 + cb;
            } else if (clxt == 0x02) { // clxtPlcfpcd
                if (cur + 5 > endClx) break;
                int lcbPcd = readIntLe(activeTable, cur + 1);
                cur += 5;
                if (lcbPcd > 4 && cur + lcbPcd <= endClx) {
                    int numPieces = (lcbPcd - 4) / 12;
                    if (numPieces <= 0) break;
                    int[] aCp = new int[numPieces + 1];
                    for (int p = 0; p <= numPieces; p++) {
                        aCp[p] = readIntLe(activeTable, cur + p * 4);
                    }
                    int pcdOffset = cur + (numPieces + 1) * 4;
                    StringBuilder sb = new StringBuilder();
                    for (int p = 0; p < numPieces; p++) {
                        int pcdBase = pcdOffset + p * 8;
                        int fc = readIntLe(activeTable, pcdBase + 2);
                        boolean compressed = (fc & 0x40000000) != 0;
                        int actualFc = compressed ? (fc & ~0x40000000) / 2 : fc;
                        int charCount = aCp[p + 1] - aCp[p];
                        if (charCount <= 0) continue;

                        if (compressed) {
                            int byteLen = Math.min(charCount, Math.max(0, wordDoc.length - actualFc));
                            if (actualFc >= 0 && byteLen > 0) {
                                for (int b = 0; b < byteLen; b++) {
                                    int c = wordDoc[actualFc + b] & 0xFF;
                                    appendWordChar(c, sb);
                                }
                            }
                        } else {
                            int byteLen = Math.min(charCount * 2, Math.max(0, wordDoc.length - actualFc));
                            if (actualFc >= 0 && byteLen >= 2) {
                                for (int b = 0; b + 1 < byteLen; b += 2) {
                                    int c = readShortLe(wordDoc, actualFc + b) & 0xFFFF;
                                    appendWordChar(c, sb);
                                }
                            }
                        }
                    }
                    String res = cleanExtractedText(sb.toString());
                    if (!res.isBlank()) return res;
                }
                break;
            } else {
                break;
            }
        }
        return null;
    }

    private static void appendWordChar(int c, StringBuilder sb) {
        if (c == 0x0D || c == 0x0B || c == 0x0C) {
            sb.append("\n");
        } else if (c == 0x09) {
            sb.append(" ");
        } else if (c == 0x13 || c == 0x14 || c == 0x15 || c == 0x07 || c == 0x01 || c == 0x08) {
            // Ignore Word field and cell control markers
        } else if (c >= 32 && c <= 126) {
            sb.append((char) c);
        } else if (c >= 128) {
            sb.append((char) c);
        }
    }

    private static String scanPrintableText(byte[] data) {
        if (data == null || data.length == 0) return "";
        StringBuilder sb = new StringBuilder();
        StringBuilder run = new StringBuilder();

        for (int i = 0; i < data.length; i++) {
            int c = data[i] & 0xFF;
            if (c == 0x0D || c == 0x0A) {
                if (run.length() >= 3) {
                    sb.append(run).append("\n");
                }
                run.setLength(0);
            } else if (c >= 32 && c <= 126) {
                run.append((char) c);
            } else if (c == 0x09) {
                run.append(" ");
            } else {
                if (run.length() >= 4) {
                    sb.append(run).append(" ");
                }
                run.setLength(0);
            }
        }
        if (run.length() >= 3) {
            sb.append(run);
        }
        return cleanExtractedText(sb.toString());
    }

    private static boolean isRtfDoc(byte[] bytes) {
        int checkLen = Math.min(bytes.length, 64);
        String prefix = new String(bytes, 0, checkLen, StandardCharsets.ISO_8859_1).trim();
        return prefix.startsWith("{\\rtf");
    }

    private static String extractRtf(byte[] bytes) {
        String rtf = new String(bytes, StandardCharsets.ISO_8859_1);
        rtf = rtf.replaceAll("(?s)\\{\\\\(?:fonttbl|colortbl|stylesheet|info|pict)[^{}]*\\}", "");
        rtf = rtf.replaceAll("\\\\par\\b|\\\\line\\b", "\n");
        rtf = rtf.replaceAll("\\\\tab\\b", " ");

        // Decode hex \'xx
        Matcher hexMatcher = Pattern.compile("\\\\'([0-9a-fA-F]{2})").matcher(rtf);
        StringBuilder decoded = new StringBuilder();
        while (hexMatcher.find()) {
            int code = Integer.parseInt(hexMatcher.group(1), 16);
            hexMatcher.appendReplacement(decoded, Matcher.quoteReplacement(String.valueOf((char) code)));
        }
        hexMatcher.appendTail(decoded);
        rtf = decoded.toString();

        // Decode unicode \\uN escapes
        Matcher uMatcher = Pattern.compile("\\\\u([0-9]{2,5})\\??").matcher(rtf);
        StringBuilder uDecoded = new StringBuilder();
        while (uMatcher.find()) {
            int code = Integer.parseInt(uMatcher.group(1));
            uMatcher.appendReplacement(uDecoded, Matcher.quoteReplacement(String.valueOf((char) code)));
        }
        uMatcher.appendTail(uDecoded);
        rtf = uDecoded.toString();

        // Strip remaining control words and braces
        rtf = rtf.replaceAll("\\\\[a-zA-Z]+-?[0-9]*\\s?", "");
        rtf = rtf.replace("{", "").replace("}", "");
        return cleanExtractedText(rtf);
    }

    private static boolean isHtmlOrXmlDoc(byte[] bytes) {
        int checkLen = Math.min(bytes.length, 1024);
        String prefix = new String(bytes, 0, checkLen, StandardCharsets.ISO_8859_1).toLowerCase();
        return prefix.contains("<html") ||
               prefix.contains("<!doctype html") ||
               prefix.contains("<?xml") ||
               prefix.contains("<w:worddocument") ||
               prefix.contains("xmlns:w=") ||
               prefix.contains("<body");
    }

    private static String extractHtmlOrXml(byte[] bytes) {
        String content = new String(bytes, StandardCharsets.UTF_8);
        content = content.replaceAll("(?is)<style\\b[^>]*>.*?</style>", " ");
        content = content.replaceAll("(?is)<script\\b[^>]*>.*?</script>", " ");
        content = content.replaceAll("(?is)<head\\b[^>]*>.*?</head>", " ");
        content = content.replaceAll("(?i)<br\\s*/?>", "\n");
        content = content.replaceAll("(?i)</?(?:p|h[1-6]|tr|div|li|blockquote)[^>]*>", "\n");
        content = content.replaceAll("<[^>]+>", " ");
        content = unescapeXml(content);
        content = content.replaceAll("&nbsp;", " ");
        return cleanExtractedText(content);
    }

    private static String cleanExtractedText(String text) {
        if (text == null) return "";
        StringBuilder sb = new StringBuilder();
        for (String line : text.split("\n")) {
            String trimmed = line.trim().replaceAll("\\s+", " ");
            if (!trimmed.isEmpty()) {
                sb.append(trimmed).append("\n");
            }
        }
        return sb.toString().trim();
    }

    private static int readShortLe(byte[] b, int off) {
        if (off + 1 >= b.length || off < 0) return 0;
        return (b[off] & 0xFF) | ((b[off + 1] & 0xFF) << 8);
    }

    private static int readIntLe(byte[] b, int off) {
        if (off + 3 >= b.length || off < 0) return 0;
        return (b[off] & 0xFF) |
               ((b[off + 1] & 0xFF) << 8) |
               ((b[off + 2] & 0xFF) << 16) |
               ((b[off + 3] & 0xFF) << 24);
    }

    private static long readLongLe(byte[] b, int off) {
        if (off + 7 >= b.length || off < 0) return (long) readIntLe(b, off) & 0xFFFFFFFFL;
        long low = (long) readIntLe(b, off) & 0xFFFFFFFFL;
        long high = (long) readIntLe(b, off + 4) & 0xFFFFFFFFL;
        return low | (high << 32);
    }
}

