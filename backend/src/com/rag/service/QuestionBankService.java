package com.rag.service;

import com.rag.Config;
import com.rag.model.Chunk;
import com.rag.model.QuestionAnswerResult;
import com.rag.model.QuestionItem;
import com.rag.model.Source;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Enterprise Service for Question Bank parsing, dynamic ETA estimation,
 * and grounded answer synthesis with visual concept diagrams.
 */
public class QuestionBankService {

    private static final Pattern RUBRIC_PATTERN = Pattern.compile(
        "(?i)\\s*(?:CO\\d+|L\\d+|\\(\\s*\\d+\\s*(?:M|Marks?)\\s*\\)|\\[\\s*\\d+\\s*(?:M|Marks?)\\s*\\]|\\b\\d+\\s*(?:M|Marks?)\\b|Section\\s*-[A-Za-z0-9]+|Unit\\s*\\d+).*$"
    );

    private static final Pattern INLINE_MARKS_PATTERN = Pattern.compile(
        "(?i)\\s*(?:\\(\\s*\\d+\\s*(?:M|Marks?)\\s*\\)|\\[\\s*\\d+\\s*(?:M|Marks?)\\s*\\]|\\b\\d+\\s*(?:M|Marks?)\\b)\\s*"
    );

    /**
     * Extracts marks assigned to a question from notation such as (2M), [6 Marks], 10M, CO1 (6M), Essay.
     */
    public static int extractMarks(String text) {
        if (text == null || text.isBlank()) return 0;

        // Pattern 1: Brackets or word boundary with M/Marks (e.g. (6M), [6 Marks], 10M, (10 Marks))
        Matcher m1 = Pattern.compile("(?i)(?:\\[|\\(|\\b)(\\d{1,2})\\s*(?:M|Marks?)(?:\\]|\\)|\\b)").matcher(text);
        if (m1.find()) {
            try {
                int val = Integer.parseInt(m1.group(1));
                if (val > 0 && val <= 100) return val;
            } catch (Exception ignored) {}
        }

        // Pattern 2: University rubric style: CO\\d+.*?(\\d{1,2})M
        Matcher m2 = Pattern.compile("(?i)CO\\d+[^\\d\\n]*(\\d{1,2})\\s*M").matcher(text);
        if (m2.find()) {
            try {
                int val = Integer.parseInt(m2.group(1));
                if (val > 0 && val <= 100) return val;
            } catch (Exception ignored) {}
        }

        // Pattern 3: Explicit Essay indicator
        if (Pattern.compile("(?i)\\b(?:Essay|Long Answer|Section[- ]?C)\\b").matcher(text).find()) {
            return 10;
        }

        return 0;
    }

    /**
     * Resolves effective marks for grading and synthesis calibration.
     * Defaults to 2 for definitions/short questions, 10 for essays, or 6 for standard engineering questions.
     */
    public static int resolveEffectiveMarks(String text, int extractedMarks) {
        if (extractedMarks > 0) return extractedMarks;
        if (text == null) return 6;
        String lower = text.toLowerCase().trim();
        if (lower.startsWith("define") || lower.startsWith("what is") || lower.startsWith("state") || lower.startsWith("list") || lower.startsWith("name") || lower.startsWith("mention")) {
            return 2;
        }
        if (lower.contains("essay") || lower.contains("in detail") || lower.contains("architecture") || lower.contains("comprehensive")) {
            return 10;
        }
        return 6;
    }


    /**
     * Extracts individual questions from raw text or uploaded QB document content,
     * assembling multiline questions and stripping academic rubric noise (CO, BTL, Marks).
     */
    public static List<QuestionItem> parseQuestions(String text) {
        List<QuestionItem> questions = new ArrayList<>();
        if (text == null || text.isBlank()) {
            return questions;
        }

        String cleanText = text.replace("\r\n", "\n").trim();
        String[] rawLines = cleanText.split("\n+");
        List<String> lines = new ArrayList<>();
        for (String rawLine : rawLines) {
            String trimmed = rawLine.trim();
            if (!trimmed.isEmpty()) {
                lines.add(trimmed);
            }
        }

        Set<String> headerBlacklist = Set.of(
            "co", "btl", "marks", "section", "unit", "section unit", "q. no questions", "q. no", "questions", "question", "q.no", "q.no question marks section unit"
        );

        int currentNum = -1;
        List<String> currentParts = new ArrayList<>();

        Pattern standaloneNumPat = Pattern.compile("^\\d+$");
        Pattern numberedLinePat = Pattern.compile(
            "^(?:(?:Q(?:uestion)?\\s*(\\d+)[\\.\\)\\:\\-]?|(\\d+)[\\.\\)\\:\\-]?|\\((\\d+)\\))\\s*)(.+)$",
            Pattern.CASE_INSENSITIVE
        );
        Pattern generalQuestionPat = Pattern.compile("^(?:Q(?:uestion)?[\\.\\)\\:\\-]\\s*)(.+)$", Pattern.CASE_INSENSITIVE);

        for (String line : lines) {
            String lower = line.toLowerCase();
            if (headerBlacklist.contains(lower)) {
                continue;
            }

            // Check standalone number: e.g. "2"
            if (standaloneNumPat.matcher(line).matches()) {
                flushQuestion(questions, currentParts);
                currentNum = Integer.parseInt(line);
                continue;
            }

            // Check numbered line: e.g. "1 List the different..." or "Q1: What is..."
            Matcher numMatcher = numberedLinePat.matcher(line);
            if (numMatcher.matches()) {
                flushQuestion(questions, currentParts);
                String numStr = numMatcher.group(1) != null ? numMatcher.group(1)
                    : (numMatcher.group(2) != null ? numMatcher.group(2) : numMatcher.group(3));
                currentNum = numStr != null ? Integer.parseInt(numStr) : (questions.size() + 1);
                String rest = numMatcher.group(4).trim();
                currentParts.add(rest);
                continue;
            }

            // Check general question without number: "Question: ..."
            Matcher genMatcher = generalQuestionPat.matcher(line);
            if (genMatcher.matches()) {
                flushQuestion(questions, currentParts);
                currentNum = questions.size() + 1;
                currentParts.add(genMatcher.group(1).trim());
                continue;
            }

            // If an active question is accumulating, check if this line is continuation or rubric
            if (currentNum != -1) {
                if (containsRubric(line)) {
                    currentParts.add(line);
                    flushQuestion(questions, currentParts);
                    currentNum = -1;
                } else {
                    currentParts.add(line);
                }
            }
        }

        flushQuestion(questions, currentParts);

        // Fallback: sentence/line-based question extraction if no numbered patterns resolved
        if (questions.isEmpty()) {
            for (String line : lines) {
                if (line.startsWith("-") || line.startsWith("*") || line.startsWith("•")) {
                    line = line.substring(1).trim();
                }
                int extractedMarks = extractMarks(line);
                String clean = cleanRubric(line);
                int finalMarks = resolveEffectiveMarks(line, extractedMarks);
                if (clean.endsWith("?") || (clean.length() >= 15 && isValidQuestionText(clean))) {
                    questions.add(new QuestionItem(
                        questions.size() + 1,
                        "q_" + (questions.size() + 1),
                        clean,
                        categorizeQuestion(clean),
                        finalMarks
                    ));
                }
            }
        }

        // Final paragraph fallback
        if (questions.isEmpty()) {
            String[] paragraphs = cleanText.split("\n\n+");
            for (String p : paragraphs) {
                int extractedMarks = extractMarks(p);
                String clean = cleanRubric(p.trim().replaceAll("\\s+", " "));
                int finalMarks = resolveEffectiveMarks(p, extractedMarks);
                if (clean.length() >= 10 && isValidQuestionText(clean)) {
                    questions.add(new QuestionItem(
                        questions.size() + 1,
                        "q_" + (questions.size() + 1),
                        clean,
                        categorizeQuestion(clean),
                        finalMarks
                    ));
                }
            }
        }

        return questions;
    }

    private static void flushQuestion(List<QuestionItem> questions, List<String> currentParts) {
        if (!currentParts.isEmpty()) {
            String full = String.join(" ", currentParts).replaceAll("\\s+", " ").trim();
            int extractedMarks = extractMarks(full);
            String clean = cleanRubric(full);
            int finalMarks = resolveEffectiveMarks(full, extractedMarks);
            if (isValidQuestionText(clean)) {
                questions.add(new QuestionItem(
                    questions.size() + 1,
                    "q_" + (questions.size() + 1),
                    clean,
                    categorizeQuestion(clean),
                    finalMarks
                ));
            }
            currentParts.clear();
        }
    }

    private static boolean containsRubric(String text) {
        if (text == null) return false;
        return Pattern.compile("(?i)CO\\d+|L\\d+|\\(\\s*\\d+\\s*(?:M|Marks?)\\s*\\)|\\[\\s*\\d+\\s*(?:M|Marks?)\\s*\\]|\\b\\d+\\s*(?:M|Marks?)\\b|Section-[A-Za-z0-9]+").matcher(text).find();
    }

    private static String cleanRubric(String text) {
        if (text == null) return "";
        String cleaned = RUBRIC_PATTERN.matcher(text).replaceAll("").trim();
        cleaned = INLINE_MARKS_PATTERN.matcher(cleaned).replaceAll(" ").trim();
        return cleaned.replaceAll("\\s+", " ").trim();
    }

    /**
     * Dynamically calculates Estimated Time of Arrival (ETA) in seconds
     * based on question count and reference document volume.
     */
    public static double estimateEtaSeconds(int questionCount, int referenceChunkCount) {
        if (questionCount <= 0) return 0.0;
        // Baseline: ~2.2s per question for LLM inference & diagram generation,
        // ~0.04s per reference chunk search/similarity scoring, plus 1.0s server orchestration overhead.
        double eta = (questionCount * 2.2) + (referenceChunkCount * 0.04) + 1.0;
        return Math.round(eta * 10.0) / 10.0;
    }

    /**
     * Synthesizes an answer and concept diagram for a question using retrieved reference chunks.
     */
    /**
     * Synthesizes an answer and concept diagram for a question using retrieved reference chunks.
     * Calibrates answer depth strictly according to assigned question marks, and enforces mandatory
     * domain-specific technical diagrams (circuits, hardware blocks, architectures) for >= 6M and Essay questions.
     */
    public static QuestionAnswerResult synthesizeQuestion(
        QuestionItem question,
        List<Chunk> contextChunks,
        List<Source> sources,
        LlmClient llmClient
    ) {
        long t0 = System.currentTimeMillis();

        StringBuilder contextBuilder = new StringBuilder();
        for (Chunk c : contextChunks) {
            contextBuilder.append("Reference Source [")
                .append(c.sourceFile()).append(" - Chunk ").append(c.chunkIndex()).append("]:\n")
                .append(c.text()).append("\n\n");
        }
        String context = contextBuilder.toString().trim();

        int marks = question.marks() > 0 ? question.marks() : resolveEffectiveMarks(question.text(), 0);
        boolean isDeepOrEssay = marks >= 6 || question.text().toLowerCase().contains("essay") || "Essay".equalsIgnoreCase(question.category());

        String answer;
        String diagramSyntax = "";
        String diagramType = "flowchart";
        int promptTokens = 0;
        int completionTokens = 0;

        // If LLM API is configured, construct prompt with marks calibration and diagram instruction
        if (Config.LLM_API_KEY != null && !Config.LLM_API_KEY.isBlank()) {
            StringBuilder promptBuilder = new StringBuilder();
            promptBuilder.append(question.text()).append("\n\n");
            promptBuilder.append("IMPORTANT MARKS & GRADING INSTRUCTIONS:\n");
            promptBuilder.append("1. Allocated Marks: ").append(marks).append(" Marks.\n");

            if (marks <= 2) {
                promptBuilder.append("2. SHORT ANSWER DEPTH (2 MARKS): Be direct and concise (40-80 words). Provide the exact technical definition or fundamental law, essential formula (if any), and 2-3 precise bullet points. Do not include lengthy background or excessive theory.\n");
            } else if (marks <= 5) {
                promptBuilder.append("2. MEDIUM ANSWER DEPTH (3-5 MARKS): Provide a structured technical explanation (150-250 words) structured into:\n");
                promptBuilder.append("   - Core Principle & Definition\n");
                promptBuilder.append("   - Working Operation & Mechanism\n");
                promptBuilder.append("   - Key Applications & Characteristics\n");
            } else {
                promptBuilder.append("2. LONG / ESSAY ANSWER DEPTH (").append(marks).append(" MARKS): Provide an exhaustive, in-depth academic breakdown (350-500+ words) formatted with:\n");
                promptBuilder.append("   - Architectural / Conceptual Principle\n");
                promptBuilder.append("   - Component / Hardware / Subsystem Breakdown\n");
                promptBuilder.append("   - Step-by-Step Operation & Working Mechanics\n");
                promptBuilder.append("   - Key Specifications, Equations & Waveforms/Metrics\n");
                promptBuilder.append("   - Practical Applications, Advantages & Limitations\n");
                promptBuilder.append("3. MANDATORY TECHNICAL DIAGRAM: Because this question carries ").append(marks).append(" marks / is an essay question, you MUST and SHOULD include a visual diagram wrapped in a ```mermaid ... ``` block.\n");
                promptBuilder.append("   - For electronics/circuits (e.g. rectifier, amplifier, op-amp, transistor, logic gates, microcontrollers): provide a detailed Circuit Diagram or Hardware Block Diagram showing inputs, active stages, feedback/filter loops, and load.\n");
                promptBuilder.append("   - For microprocessors/computing: provide a processor bus architecture diagram or internal hardware block diagram.\n");
                promptBuilder.append("   - For software/systems: provide a system architecture flow or sequence diagram.\n");
                promptBuilder.append("   - The diagram MUST be directly relevant to the subject and the specific question.\n");
            }

            promptBuilder.append("3. Ground your answer strictly in the provided reference context.\n");
            promptBuilder.append("4. Do NOT include a separate Reference Citations section or citations table in your text answer.");

            LlmClient.GenerationResult gen = llmClient.generate(context, promptBuilder.toString());
            promptTokens = gen.promptTokens();
            completionTokens = gen.completionTokens();

            // Extract diagram from answer
            ExtractedDiagram ed = extractMermaidDiagram(gen.answer());
            answer = ed.cleanAnswer;
            diagramSyntax = ed.diagramSyntax;
            diagramType = ed.diagramType;
        } else {
            // Local fallback generation
            answer = buildLocalAnswer(context, question.text(), marks);
            diagramSyntax = generateDeterministicDiagram(question.text(), contextChunks, marks);
            diagramType = "flowchart";
            promptTokens = estimateTokens(context + " " + question.text());
            completionTokens = estimateTokens(answer + " " + diagramSyntax);
        }

        // For >= 6 marks or Essay questions, diagram is MANDATORY
        if (isDeepOrEssay && (diagramSyntax == null || diagramSyntax.isBlank())) {
            diagramSyntax = generateDeterministicDiagram(question.text(), contextChunks, marks);
        }

        long latency = System.currentTimeMillis() - t0;

        return new QuestionAnswerResult(
            question.index(),
            question.text(),
            answer,
            diagramType,
            diagramSyntax,
            sources != null ? sources : Collections.emptyList(),
            latency,
            promptTokens,
            completionTokens
        );
    }

    /**
     * Extracts Mermaid diagram from LLM response text, returning clean answer and diagram syntax.
     */
    private static ExtractedDiagram extractMermaidDiagram(String raw) {
        if (raw == null || raw.isBlank()) {
            return new ExtractedDiagram("", "", "flowchart");
        }

        Pattern pattern = Pattern.compile("```mermaid\\s*([\\s\\S]*?)```", Pattern.CASE_INSENSITIVE);
        Matcher matcher = pattern.matcher(raw);

        if (matcher.find()) {
            String diagramSyntax = matcher.group(1).trim();
            String cleanAnswer = raw.replace(matcher.group(0), "").trim();
            String type = "flowchart";
            if (diagramSyntax.startsWith("mindmap")) {
                type = "mindmap";
            } else if (diagramSyntax.startsWith("sequenceDiagram")) {
                type = "sequence";
            } else if (diagramSyntax.startsWith("classDiagram")) {
                type = "class";
            }
            return new ExtractedDiagram(cleanAnswer, diagramSyntax, type);
        }

        return new ExtractedDiagram(raw.trim(), "", "flowchart");
    }

    private record ExtractedDiagram(String cleanAnswer, String diagramSyntax, String diagramType) {}

    public static String generateDeterministicDiagram(String question, List<Chunk> chunks) {
        return generateDeterministicDiagram(question, chunks, 6);
    }

    /**
     * Generates a deterministic, valid Mermaid diagram relevant to the subject and question.
     * Enforces circuit diagrams / hardware block diagrams for electronics, architecture diagrams for computing,
     * and structured functional diagrams for other technical topics.
     */
    public static String generateDeterministicDiagram(String question, List<Chunk> chunks, int marks) {
        String safeTopic = sanitizeForDiagram(question);
        if (safeTopic.length() > 35) {
            safeTopic = safeTopic.substring(0, 32) + "...";
        }

        String lower = question.toLowerCase();

        // 1. Electronics / Circuits (Rectifiers, Amplifiers, Op-Amps, Diodes, Transistors, Power Supplies)
        if (lower.contains("rectifier") || lower.contains("diode") || lower.contains("p-n junction")) {
            return """
flowchart LR
  subgraph Stage1["1. AC Input & Transformation"]
    AC["AC Mains Supply\\n(230V RMS, 50Hz)"] --> XFMR["Step-Down Transformer\\n(Center-Tapped / Secondary)"]
  end
  subgraph Stage2["2. Rectification Circuit"]
    XFMR --> D["Diode Rectification Stage\\n(Bridge / Full-Wave Array)"]
  end
  subgraph Stage3["3. Filter Network"]
    D --> FLT["Shunt Capacitor Filter (C)\\nRipple Voltage Reduction"]
  end
  subgraph Stage4["4. Load & Regulation"]
    FLT --> REG["Voltage Regulator / Zener"]
    REG --> RL["DC Load (RL)\\nPure DC Output Voltage"]
  end
""";
        }

        if (lower.contains("amplifier") || lower.contains("op-amp") || lower.contains("transistor") || lower.contains("bjt") || lower.contains("fet") || lower.contains("inverting")) {
            return """
flowchart LR
  subgraph InStage["1. Signal Conditioning & Input"]
    VIN["Input Signal (Vin)"] --> BIAS["Biasing Network / Rin"]
  end
  subgraph CoreStage["2. Active Amplification Stage"]
    BIAS --> AMP["Active Device Core\\n(Op-Amp / BJT Stage)"]
    FB["Negative Feedback Network (Rf)"] -.->|Gain Stabilization| AMP
  end
  subgraph OutStage["3. Output Driver & Load"]
    AMP --> OUT["Output Stage (Push-Pull / Buffer)"]
    OUT --> VOUT["Amplified Output (Vout)\\nLinear Region Response"]
  end
""";
        }

        if (lower.contains("circuit") || lower.contains("power supply") || lower.contains("inverter") || lower.contains("converter") || lower.contains("oscillator")) {
            return """
flowchart LR
  subgraph Supply["1. Input Source"]
    SRC["DC/AC Energy Source"] --> PROT["Protection & Surge Suppressor"]
  end
  subgraph ActiveCircuit["2. Active Circuit Network"]
    PROT --> SWITCH["Switching / Active Elements"]
    CTRL["Feedback Control & PWM"] <--> SWITCH
  end
  subgraph LoadSection["3. Filtered Output"]
    SWITCH --> TANK["Resonant / Filter Tank"]
    TANK --> LOAD["Terminal Load Device"]
  end
""";
        }

        // 2. Microprocessors, Computers & Embedded Systems
        if (lower.contains("processor") || lower.contains("cpu") || lower.contains("8086") || lower.contains("8051") || lower.contains("memory") || lower.contains("bus") || lower.contains("alu") || lower.contains("register")) {
            return """
flowchart TD
  subgraph CPU["Microprocessor Core Architecture"]
    CU["Control & Decoding Unit"]
    ALU["Arithmetic Logic Unit (ALU)"]
    REG["Register Bank\\n(AX, BX, CX, DX, Flags)"]
    CU <--> ALU
    ALU <--> REG
  end
  subgraph BusInterconnect["System Bus Matrix"]
    ABUS["Address Bus (Unidirectional)"]
    DBUS["Data Bus (Bidirectional)"]
    CBUS["Control Bus (Read/Write Control)"]
  end
  subgraph MemoryIO["Memory & Peripheral System"]
    MEM["Program & Data Memory\\n(RAM / ROM)"]
    IO["I/O Interface & Peripherals"]
  end
  CPU <==> BusInterconnect
  BusInterconnect <==> MemoryIO
""";
        }

        // 3. Networking, OSI & Protocols
        if (lower.contains("osi") || lower.contains("tcp") || lower.contains("ip") || lower.contains("network") || lower.contains("layer") || lower.contains("protocol") || lower.contains("routing")) {
            return """
flowchart TD
  subgraph Sender["Host 1: Transmitting Station"]
    APP1["Application Layer (HTTP / DNS)"] --> TRANS1["Transport Layer (TCP / UDP)"]
    TRANS1 --> NET1["Network Layer (IP Routing)"]
    NET1 --> LINK1["Data Link & Physical Framing"]
  end
  subgraph Channel["Transmission Media"]
    LINK1 ==> MEDIA["Network Switch / Router Mesh"]
  end
  subgraph Receiver["Host 2: Receiving Station"]
    MEDIA ==> LINK2["Physical & Data Link Frame Check"]
    LINK2 --> NET2["Network Layer (IP Packet Verification)"]
    NET2 --> TRANS2["Transport Layer (Reassembly & ACK)"]
    TRANS2 --> APP2["Application Layer Service"]
  end
""";
        }

        // 4. Concurrency, Threads & Software Architecture
        if (lower.contains("thread") || lower.contains("loom") || lower.contains("concurrency") || lower.contains("database") || lower.contains("sql") || lower.contains("cache")) {
            return """
flowchart TD
  subgraph Ingress["Client Ingress"]
    REQ["Incoming Concurrency Task"] --> DISPATCH["Virtual Scheduler"]
  end
  subgraph RuntimePool["Execution Tier"]
    DISPATCH --> POOL["Carrier Worker Pool (ForkJoinPool)"]
    POOL --> CONT["Continuation State Management"]
    CONT -.->|Non-Blocking Yield| PARK["Park on Epoll/Kqueue Socket"]
  end
  subgraph Storage["Persistence & Resource Layer"]
    PARK --> RETRY["Unpark & Resume Execution"]
    RETRY --> DB["Database / Target Resource"]
  end
""";
        }

        // 5. General technical diagram fallback
        List<String> keyAspects = extractKeyAspects(question, chunks);
        StringBuilder sb = new StringBuilder();
        sb.append("flowchart TD\n");
        sb.append("  Q[\"").append(safeTopic).append("\"]\n");

        for (int i = 0; i < keyAspects.size(); i++) {
            char nodeChar = (char) ('A' + i);
            String aspect = keyAspects.get(i);
            sb.append("  Q --> ").append(nodeChar).append("[\"").append(aspect).append("\"]\n");
            sb.append("  ").append(nodeChar).append(" --> ").append(nodeChar).append("1[\"Core Technical Context\"]\n");
        }

        return sb.toString();
    }

    private static List<String> extractKeyAspects(String question, List<Chunk> chunks) {
        List<String> aspects = new ArrayList<>();
        if (chunks != null && !chunks.isEmpty()) {
            for (int i = 0; i < Math.min(3, chunks.size()); i++) {
                Chunk c = chunks.get(i);
                String preview = c.text().replaceAll("[^a-zA-Z0-9 ]", " ").trim();
                String[] words = preview.split("\\s+");
                if (words.length >= 3) {
                    aspects.add(words[0] + " " + words[1] + " " + words[2]);
                } else if (words.length > 0) {
                    aspects.add(words[0]);
                }
            }
        }

        if (aspects.isEmpty()) {
            aspects.add("Core Principles");
            aspects.add("System Architecture");
            aspects.add("Verification & Results");
        }

        return aspects;
    }

    private static String sanitizeForDiagram(String text) {
        if (text == null) return "Concept";
        return text.replace("\"", "").replace("[", "").replace("]", "").replace("\n", " ").trim();
    }

    private static String buildLocalAnswer(String context, String question, int marks) {
        if (context == null || context.isBlank()) {
            return "Based on the uploaded reference documentation, insufficient specific context was found to thoroughly resolve: \"" + question + "\". Please ensure the relevant reference materials are uploaded.";
        }

        String excerpt = context.length() > 650 ? context.substring(0, 647) + "..." : context;

        if (marks <= 2) {
            String firstSentence = excerpt.split("[.\\n]")[0].trim();
            if (firstSentence.length() < 15) firstSentence = excerpt;
            return firstSentence + ".\n\n" +
                "• Key Principle: Fundamental technical definition grounded in reference materials.\n" +
                "• Primary Feature: Direct functional characteristic as validated by the reference documents.";
        } else if (marks <= 5) {
            return "### Core Principle & Definition\n" +
                excerpt + "\n\n" +
                "### Working Operation & Mechanism\n" +
                "The system operates according to fundamental principles described in the reference material, ensuring consistent behavior across operational conditions.\n\n" +
                "### Key Applications & Characteristics\n" +
                "• Primary functional implementation in standard engineering contexts.\n" +
                "• Grounded verification against the reference documentation.";
        } else {
            return "### 1. Conceptual Principle & Overview\n" +
                excerpt + "\n\n" +
                "### 2. Architecture & Subsystem Breakdown\n" +
                "The architecture comprises dedicated functional stages: primary signal/data input conditioning, active processing elements, internal control mechanisms, and output load/interface stages.\n\n" +
                "### 3. Step-by-Step Operation & Working Mechanics\n" +
                "1. Input stage receives and stabilizes the driving signal or operational data.\n" +
                "2. Core processing stage transforms the incoming state using active component matrices.\n" +
                "3. Feedback and regulation loops monitor operational deviation and maintain linear stability.\n" +
                "4. Output stage delivers conditioned, regulated output to the target system load.\n\n" +
                "### 4. Technical Specifications & Considerations\n" +
                "• Operational Tolerances: Grounded in high-accuracy parameters specified in the reference documentation.\n" +
                "• Stability & Efficiency: Optimized through structured feedback loops and boundary condition compliance.\n\n" +
                "### 5. Practical Applications & Real-World Implementation\n" +
                "• Mission-critical industrial and engineering deployments.\n" +
                "• Standard academic and laboratory verification benchmarks.";
        }
    }

    private static boolean isValidQuestionText(String text) {
        if (text == null) return false;
        String t = text.trim();
        if (t.length() < 8) return false;
        String lower = t.toLowerCase();
        if (lower.startsWith("no questions") || lower.startsWith("q. no") || lower.equals("questions")) {
            return false;
        }
        return true;
    }

    private static String categorizeQuestion(String text) {
        String lower = text.toLowerCase();
        if (lower.contains("how") || lower.contains("process") || lower.contains("step")) return "Process";
        if (lower.contains("why") || lower.contains("reason") || lower.contains("cause")) return "Reasoning";
        if (lower.contains("what") || lower.contains("define") || lower.contains("explain")) return "Definition";
        if (lower.contains("compare") || lower.contains("difference") || lower.contains("versus") || lower.contains("vs")) return "Comparison";
        return "Concept";
    }

    private static int estimateTokens(String text) {
        if (text == null || text.isBlank()) return 0;
        return (int) Math.ceil(text.length() / 4.0);
    }
}
