package com.rag.service;

import com.rag.model.QuestionAnswerResult;
import com.rag.model.Source;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Enterprise Report Generator.
 * Generates ultra-minimalist, black-and-white academic & enterprise synthesis documents
 * in dedicated formats: Markdown (.md), Monochrome Print-Ready HTML (.html), and Word (.doc).
 */
public class ReportGenerator {

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss z");

    /**
     * Generates a clean, strictly black-and-white HTML document ready for display or direct printing/PDF export.
     */
    public static String generateHtmlMonochrome(
        String title,
        String operator,
        List<QuestionAnswerResult> results,
        List<String> referenceDocs
    ) {
        String nowStr = ZonedDateTime.now(ZoneId.systemDefault()).format(DATE_FORMATTER);
        StringBuilder sb = new StringBuilder();

        sb.append("<!DOCTYPE html>\n");
        sb.append("<html lang=\"en\">\n");
        sb.append("<head>\n");
        sb.append("  <meta charset=\"UTF-8\">\n");
        sb.append("  <meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\">\n");
        sb.append("  <title>").append(escapeHtml(title)).append(" - Black & White Synthesis Report</title>\n");
        sb.append("  <script src=\"https://cdn.jsdelivr.net/npm/mermaid@10/dist/mermaid.min.js\"></script>\n");
        sb.append("  <script>\n");
        sb.append("    document.addEventListener('DOMContentLoaded', function() {\n");
        sb.append("      mermaid.initialize({\n");
        sb.append("        startOnLoad: true,\n");
        sb.append("        theme: 'neutral',\n");
        sb.append("        themeVariables: {\n");
        sb.append("          primaryColor: '#ffffff',\n");
        sb.append("          primaryTextColor: '#000000',\n");
        sb.append("          primaryBorderColor: '#000000',\n");
        sb.append("          lineColor: '#000000',\n");
        sb.append("          secondaryColor: '#ffffff',\n");
        sb.append("          tertiaryColor: '#ffffff'\n");
        sb.append("        }\n");
        sb.append("      });\n");
        sb.append("    });\n");
        sb.append("  </script>\n");
        sb.append("  <style>\n");
        sb.append("    /* Ultra-Minimalist Pure Black & White Palette */\n");
        sb.append("    * { box-sizing: border-box; margin: 0; padding: 0; }\n");
        sb.append("    body {\n");
        sb.append("      background-color: #ffffff;\n");
        sb.append("      color: #000000;\n");
        sb.append("      font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, Helvetica, Arial, sans-serif;\n");
        sb.append("      line-height: 1.6;\n");
        sb.append("      padding: 40px 20px;\n");
        sb.append("      font-size: 14px;\n");
        sb.append("    }\n");
        sb.append("    .container { max-width: 860px; margin: 0 auto; }\n");
        sb.append("    .report-header {\n");
        sb.append("      border-bottom: 2px solid #000000;\n");
        sb.append("      padding-bottom: 16px;\n");
        sb.append("      margin-bottom: 30px;\n");
        sb.append("    }\n");
        sb.append("    h1 { font-size: 24px; font-weight: 700; text-transform: uppercase; letter-spacing: 0.5px; margin-bottom: 8px; color: #000000; }\n");
        sb.append("    .meta-table { width: 100%; border-collapse: collapse; margin-top: 10px; font-size: 12px; }\n");
        sb.append("    .meta-table td { padding: 4px 8px; border: 1px solid #cccccc; color: #000000; }\n");
        sb.append("    .meta-table td.label { font-weight: 600; width: 180px; background-color: #f7f7f7; }\n");
        sb.append("    .question-block {\n");
        sb.append("      border: 1px solid #000000;\n");
        sb.append("      padding: 24px;\n");
        sb.append("      margin-bottom: 36px;\n");
        sb.append("      page-break-inside: avoid;\n");
        sb.append("      background: #ffffff;\n");
        sb.append("    }\n");
        sb.append("    .question-title {\n");
        sb.append("      font-size: 16px;\n");
        sb.append("      font-weight: 700;\n");
        sb.append("      border-bottom: 1px solid #000000;\n");
        sb.append("      padding-bottom: 8px;\n");
        sb.append("      margin-bottom: 14px;\n");
        sb.append("      color: #000000;\n");
        sb.append("    }\n");
        sb.append("    .section-label {\n");
        sb.append("      font-size: 11px;\n");
        sb.append("      font-weight: 700;\n");
        sb.append("      text-transform: uppercase;\n");
        sb.append("      letter-spacing: 1px;\n");
        sb.append("      margin-top: 16px;\n");
        sb.append("      margin-bottom: 6px;\n");
        sb.append("      color: #000000;\n");
        sb.append("    }\n");
        sb.append("    .answer-text {\n");
        sb.append("      font-size: 14px;\n");
        sb.append("      white-space: pre-wrap;\n");
        sb.append("      margin-bottom: 16px;\n");
        sb.append("      color: #111111;\n");
        sb.append("    }\n");
        sb.append("    .diagram-container {\n");
        sb.append("      border: 1px dashed #000000;\n");
        sb.append("      padding: 16px;\n");
        sb.append("      margin: 14px 0;\n");
        sb.append("      text-align: center;\n");
        sb.append("      background: #ffffff;\n");
        sb.append("    }\n");
        sb.append("    .diagram-container svg {\n");
        sb.append("      max-width: 100% !important;\n");
        sb.append("      height: auto !important;\n");
        sb.append("    .no-print { margin-bottom: 24px; display: flex; gap: 10px; }\n");
        sb.append("    .btn { background: #000000; color: #ffffff; border: 1px solid #000000; padding: 8px 16px; font-size: 13px; font-weight: 600; cursor: pointer; text-decoration: none; }\n");
        sb.append("    .btn:hover { background: #ffffff; color: #000000; }\n");
        sb.append("    @media print {\n");
        sb.append("      .no-print { display: none !important; }\n");
        sb.append("      body { padding: 0; }\n");
        sb.append("      .question-block { page-break-inside: avoid; }\n");
        sb.append("    }\n");
        sb.append("  </style>\n");
        sb.append("</head>\n");
        sb.append("<body>\n");
        sb.append("<div class=\"container\">\n");

        // Action Toolbar (Screen only)
        sb.append("  <div class=\"no-print\">\n");
        sb.append("    <button onclick=\"window.print()\" class=\"btn\">PRINT / SAVE AS PDF</button>\n");
        sb.append("    <a href=\"/\" class=\"btn\" style=\"background:#ffffff; color:#000000;\">BACK TO WORKSPACE</a>\n");
        sb.append("  </div>\n");

        // Report Header
        sb.append("  <header class=\"report-header\">\n");
        sb.append("    <h1>").append(escapeHtml(title)).append("</h1>\n");
        sb.append("    <p style=\"font-size:12px; color:#333;\">Minimalist Monochrome Knowledge Synthesis Document</p>\n");
        sb.append("    <table class=\"meta-table\">\n");
        sb.append("      <tr><td class=\"label\">Generated Timestamp</td><td>").append(escapeHtml(nowStr)).append("</td></tr>\n");
        sb.append("      <tr><td class=\"label\">Operator / Session</td><td>").append(escapeHtml(operator != null && !operator.isBlank() ? operator : "Default Workspace User")).append("</td></tr>\n");
        sb.append("      <tr><td class=\"label\">Questions Resolved</td><td>").append(results.size()).append(" Questions</td></tr>\n");
        sb.append("      <tr><td class=\"label\">Reference Documents</td><td>").append(escapeHtml(referenceDocs != null && !referenceDocs.isEmpty() ? String.join(", ", referenceDocs) : "All Active Ledger Documents")).append("</td></tr>\n");
        sb.append("    </table>\n");
        sb.append("  </header>\n");

        // Question Sections
        for (QuestionAnswerResult r : results) {
            sb.append("  <section class=\"question-block\">\n");
            sb.append("    <div class=\"question-title\">QUESTION ").append(r.index()).append(": ").append(escapeHtml(r.question())).append("</div>\n");
            
            sb.append("    <div class=\"section-label\">Synthesized Grounded Answer</div>\n");
            sb.append("    <div class=\"answer-text\">").append(escapeHtml(r.answer())).append("</div>\n");

            if (r.diagramSyntax() != null && !r.diagramSyntax().isBlank()) {
                sb.append("    <div class=\"section-label\">Concept & Workflow Diagram</div>\n");
                sb.append("    <div class=\"diagram-container\">\n");
                sb.append("      <div class=\"mermaid\">\n");
                sb.append(escapeHtml(r.diagramSyntax())).append("\n");
                sb.append("      </div>\n");
                sb.append("    </div>\n");
            }

            sb.append("  </section>\n");
        }

        sb.append("  <footer style=\"margin-top:40px; padding-top:16px; border-top:1px solid #cccccc; font-size:11px; text-align:center; color:#555;\">\n");
        sb.append("    AI Answerer Platform &bull; Java 21 LTS LTS Virtual Threads &bull; EmbeddingGemma 2 Grounded Synthesis\n");
        sb.append("  </footer>\n");
        sb.append("</div>\n");
        sb.append("</body>\n");
        sb.append("</html>\n");

        return sb.toString();
    }

    /**
     * Generates a clean, structured Markdown document.
     */
    public static String generateMarkdown(
        String title,
        String operator,
        List<QuestionAnswerResult> results,
        List<String> referenceDocs
    ) {
        String nowStr = ZonedDateTime.now(ZoneId.systemDefault()).format(DATE_FORMATTER);
        StringBuilder sb = new StringBuilder();

        sb.append("# ").append(title).append("\n\n");
        sb.append("**Generated:** ").append(nowStr).append("  \n");
        sb.append("**Operator:** ").append(operator != null && !operator.isBlank() ? operator : "Default User").append("  \n");
        sb.append("**Questions Resolved:** ").append(results.size()).append("  \n");
        sb.append("**Reference Documents:** ").append(referenceDocs != null && !referenceDocs.isEmpty() ? String.join(", ", referenceDocs) : "Active Ledger Documents").append("\n\n");
        sb.append("---\n\n");

        for (QuestionAnswerResult r : results) {
            sb.append("## Question ").append(r.index()).append(": ").append(r.question()).append("\n\n");
            sb.append("### Grounded Answer\n\n");
            sb.append(r.answer()).append("\n\n");

            if (r.diagramSyntax() != null && !r.diagramSyntax().isBlank()) {
                sb.append("### Concept Diagram\n\n");
                sb.append("```mermaid\n");
                sb.append(r.diagramSyntax()).append("\n");
                sb.append("```\n\n");
            }

            sb.append("---\n\n");
        }

        sb.append("*Generated by AI Answerer Platform (Java 21 Virtual Threads & EmbeddingGemma 2)*\n");
        return sb.toString();
    }

    /**
     * Generates a Microsoft Word-compatible HTML document in clean monochrome black & white.
     */
    public static String generateWordDoc(
        String title,
        String operator,
        List<QuestionAnswerResult> results,
        List<String> referenceDocs
    ) {
        String nowStr = ZonedDateTime.now(ZoneId.systemDefault()).format(DATE_FORMATTER);
        StringBuilder sb = new StringBuilder();

        sb.append("<html xmlns:o='urn:schemas-microsoft-com:office:office' xmlns:w='urn:schemas-microsoft-com:office:word' xmlns='http://www.w3.org/TR/REC-html40'>\n");
        sb.append("<head><meta charset='utf-8'><title>").append(escapeHtml(title)).append("</title>\n");
        sb.append("<!--[if gte mso 9]>\n");
        sb.append("<xml>\n");
        sb.append("  <w:WordDocument>\n");
        sb.append("    <w:View>Print</w:View>\n");
        sb.append("    <w:Zoom>100</w:Zoom>\n");
        sb.append("    <w:DoNotOptimizeForBrowser/>\n");
        sb.append("  </w:WordDocument>\n");
        sb.append("</xml>\n");
        sb.append("<![endif]-->\n");
        sb.append("<style>\n");
        sb.append("  @page Section1 { size: 595.3pt 841.9pt; margin: 72pt 72pt 72pt 72pt; mso-header-margin: 36pt; mso-footer-margin: 36pt; mso-paper-source: 0; }\n");
        sb.append("  div.Section1 { page: Section1; }\n");
        sb.append("  body { font-family: 'Times New Roman', serif; font-size: 12pt; color: #000000; line-height: 1.5; }\n");
        sb.append("  h1 { font-size: 18pt; font-weight: bold; text-align: center; margin-bottom: 12pt; text-transform: uppercase; }\n");
        sb.append("  h2 { font-size: 14pt; font-weight: bold; border-bottom: 1pt solid #000000; padding-bottom: 4pt; margin-top: 18pt; }\n");
        sb.append("  h3 { font-size: 12pt; font-weight: bold; margin-top: 10pt; text-transform: uppercase; }\n");
        sb.append("  table { width: 100%; border-collapse: collapse; margin-top: 8pt; margin-bottom: 12pt; }\n");
        sb.append("  th, td { border: 1pt solid #000000; padding: 5pt; font-size: 10pt; }\n");
        sb.append("  th { font-weight: bold; background: #f0f0f0; }\n");
        sb.append("  pre { font-family: 'Courier New', monospace; font-size: 10pt; border: 1pt dashed #000000; padding: 8pt; background: #fafafa; }\n");
        sb.append("</style></head><body>\n");
        sb.append("<div class='Section1'>\n");

        sb.append("<h1>").append(escapeHtml(title)).append("</h1>\n");
        sb.append("<p style='text-align:center;'><strong>Generated:</strong> ").append(escapeHtml(nowStr)).append(" | <strong>Operator:</strong> ").append(escapeHtml(operator)).append("</p>\n");
        sb.append("<p><strong>Reference Documents:</strong> ").append(escapeHtml(referenceDocs != null ? String.join(", ", referenceDocs) : "Active Knowledge Base")).append("</p>\n");
        sb.append("<hr style='border: 1pt solid #000000;'/>\n");

        for (QuestionAnswerResult r : results) {
            sb.append("<h2>Question ").append(r.index()).append(": ").append(escapeHtml(r.question())).append("</h2>\n");
            sb.append("<h3>Grounded Answer</h3>\n");
            sb.append("<p>").append(escapeHtml(r.answer()).replace("\n", "<br/>")).append("</p>\n");

            if (r.diagramSyntax() != null && !r.diagramSyntax().isBlank()) {
                sb.append("<h3>Concept Diagram (Mermaid Definition)</h3>\n");
                sb.append("<pre>").append(escapeHtml(r.diagramSyntax())).append("</pre>\n");
            }
        }

        sb.append("</div>\n");
        sb.append("</body></html>\n");
        return sb.toString();
    }

    /**
     * Generates a native Microsoft Word OpenXML (.docx) document as a raw ZIP byte array
     * without any third-party dependencies using standard Java ZipOutputStream.
     */
    public static byte[] generateDocx(
        String title,
        String operator,
        List<QuestionAnswerResult> results,
        List<String> referenceDocs
    ) throws IOException {
        String nowStr = ZonedDateTime.now(ZoneId.systemDefault()).format(DATE_FORMATTER);
        ByteArrayOutputStream baos = new ByteArrayOutputStream();

        try (ZipOutputStream zos = new ZipOutputStream(baos)) {
            // 1. [Content_Types].xml
            zos.putNextEntry(new ZipEntry("[Content_Types].xml"));
            zos.write("""
<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
  <Override PartName="/word/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml"/>
</Types>
""".trim().getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();

            // 2. _rels/.rels
            zos.putNextEntry(new ZipEntry("_rels/.rels"));
            zos.write("""
<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
</Relationships>
""".trim().getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();

            // 3. word/_rels/document.xml.rels
            zos.putNextEntry(new ZipEntry("word/_rels/document.xml.rels"));
            zos.write("""
<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
</Relationships>
""".trim().getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();

            // 4. word/styles.xml
            zos.putNextEntry(new ZipEntry("word/styles.xml"));
            zos.write("""
<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:styles xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
  <w:docDefaults>
    <w:rPrDefault>
      <w:rPr>
        <w:rFonts w:ascii="Times New Roman" w:hAnsi="Times New Roman" w:cs="Times New Roman"/>
        <w:sz w:val="24"/>
        <w:szCs w:val="24"/>
        <w:color w:val="000000"/>
      </w:rPr>
    </w:rPrDefault>
  </w:docDefaults>
  <w:style w:type="paragraph" w:default="1" w:styleId="Normal">
    <w:name w:val="Normal"/>
    <w:qFormat/>
  </w:style>
  <w:style w:type="paragraph" w:styleId="Heading1">
    <w:name w:val="heading 1"/>
    <w:basedOn w:val="Normal"/>
    <w:next w:val="Normal"/>
    <w:qFormat/>
    <w:pPr>
      <w:spacing w:before="240" w:after="120"/>
    </w:pPr>
    <w:rPr>
      <w:b/>
      <w:sz w:val="32"/>
      <w:szCs w:val="32"/>
    </w:rPr>
  </w:style>
  <w:style w:type="paragraph" w:styleId="Heading2">
    <w:name w:val="heading 2"/>
    <w:basedOn w:val="Normal"/>
    <w:next w:val="Normal"/>
    <w:qFormat/>
    <w:pPr>
      <w:spacing w:before="200" w:after="80"/>
    </w:pPr>
    <w:rPr>
      <w:b/>
      <w:sz w:val="28"/>
      <w:szCs w:val="28"/>
    </w:rPr>
  </w:style>
</w:styles>
""".trim().getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();

            // 5. word/document.xml
            zos.putNextEntry(new ZipEntry("word/document.xml"));
            StringBuilder doc = new StringBuilder();
            doc.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n");
            doc.append("<w:document xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\">\n");
            doc.append("<w:body>\n");

            // Title
            doc.append("<w:p><w:pPr><w:pStyle w:val=\"Heading1\"/><w:jc w:val=\"center\"/></w:pPr>");
            doc.append("<w:r><w:t>").append(escapeXml(title)).append("</w:t></w:r></w:p>\n");

            // Subtitle / Meta
            doc.append("<w:p><w:pPr><w:jc w:val=\"center\"/><w:spacing w:after=\"200\"/></w:pPr>");
            doc.append("<w:r><w:rPr><w:i/><w:sz w:val=\"20\"/></w:rPr>");
            doc.append("<w:t>Generated: ").append(escapeXml(nowStr)).append(" | Operator: ").append(escapeXml(operator)).append("</w:t></w:r></w:p>\n");

            if (referenceDocs != null && !referenceDocs.isEmpty()) {
                doc.append("<w:p><w:pPr><w:spacing w:after=\"240\"/></w:pPr>");
                doc.append("<w:r><w:rPr><w:b/><w:sz w:val=\"20\"/></w:rPr><w:t>Reference Materials: </w:t></w:r>");
                doc.append("<w:r><w:rPr><w:sz w:val=\"20\"/></w:rPr><w:t>").append(escapeXml(String.join(", ", referenceDocs))).append("</w:t></w:r></w:p>\n");
            }

            for (QuestionAnswerResult r : results) {
                // Question Header
                doc.append("<w:p><w:pPr><w:pStyle w:val=\"Heading2\"/><w:pBdr><w:bottom w:val=\"single\" w:sz=\"6\" w:space=\"4\" w:color=\"000000\"/></w:pBdr></w:pPr>");
                doc.append("<w:r><w:t>QUESTION ").append(r.index()).append(": ").append(escapeXml(r.question())).append("</w:t></w:r></w:p>\n");

                // Section Label: Grounded Answer
                doc.append("<w:p><w:pPr><w:spacing w:before=\"120\" w:after=\"60\"/></w:pPr>");
                doc.append("<w:r><w:rPr><w:b/><w:sz w:val=\"22\"/></w:rPr><w:t>Grounded Synthesis Answer</w:t></w:r></w:p>\n");

                // Answer paragraphs
                String[] answerLines = r.answer().split("\n");
                for (String line : answerLines) {
                    if (line.isBlank()) continue;
                    doc.append("<w:p><w:pPr><w:spacing w:after=\"100\"/></w:pPr>");
                    doc.append("<w:r><w:t xml:space=\"preserve\">").append(escapeXml(line)).append("</w:t></w:r></w:p>\n");
                }

                // Diagram if present
                if (r.diagramSyntax() != null && !r.diagramSyntax().isBlank()) {
                    doc.append("<w:p><w:pPr><w:spacing w:before=\"160\" w:after=\"60\"/></w:pPr>");
                    doc.append("<w:r><w:rPr><w:b/><w:sz w:val=\"22\"/></w:rPr><w:t>Concept &amp; Workflow Diagram (Mermaid Specification)</w:t></w:r></w:p>\n");

                    String[] diagLines = r.diagramSyntax().split("\n");
                    for (String dLine : diagLines) {
                        doc.append("<w:p><w:pPr><w:pBdr><w:left w:val=\"single\" w:sz=\"8\" w:space=\"8\" w:color=\"000000\"/></w:pBdr><w:shd w:val=\"clear\" w:color=\"auto\" w:fill=\"F5F5F5\"/><w:spacing w:after=\"40\"/></w:pPr>");
                        doc.append("<w:r><w:rPr><w:rFonts w:ascii=\"Courier New\" w:hAnsi=\"Courier New\"/><w:sz w:val=\"18\"/></w:rPr>");
                        doc.append("<w:t xml:space=\"preserve\">").append(escapeXml(dLine)).append("</w:t></w:r></w:p>\n");
                    }
                }
            }

            // Document Section Properties (A4 Size: 11906 x 16838 twips, 1440 margins = 1 inch)
            doc.append("<w:sectPr>\n");
            doc.append("  <w:pgSz w:w=\"11906\" w:h=\"16838\"/>\n");
            doc.append("  <w:pgMar w:top=\"1440\" w:right=\"1440\" w:bottom=\"1440\" w:left=\"1440\" w:header=\"720\" w:footer=\"720\" w:gutter=\"0\"/>\n");
            doc.append("</w:sectPr>\n");

            doc.append("</w:body></w:document>\n");

            zos.write(doc.toString().getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();
        }

        return baos.toByteArray();
    }

    private static String escapeXml(String text) {
        if (text == null) return "";
        return text
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;");
    }

    private static String escapeHtml(String text) {
        if (text == null) return "";
        return text
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&#39;");
    }
}
