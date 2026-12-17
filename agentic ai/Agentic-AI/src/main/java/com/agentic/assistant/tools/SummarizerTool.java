package com.agentic.assistant.tools;

import com.agentic.assistant.model.ToolResult;
import com.agentic.assistant.service.GeminiClient;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Summarizes user-provided text or retrieved content.
 * Uses the Gemini API when configured, and falls back to a deterministic
 * extractive Java summarizer if Gemini is unavailable.
 */
@Component
public class SummarizerTool implements AgentTool {

    private static final int MAX_TEXT_LENGTH = 20_000;
    private static final Set<String> STOP_WORDS = Set.of(
            "the", "a", "an", "and", "or", "but", "in", "on", "at", "to", "for",
            "of", "with", "by", "from", "is", "are", "was", "were", "be", "been",
            "it", "this", "that", "as", "into", "about", "can", "will", "not"
    );

    private final GeminiClient geminiClient;

    public SummarizerTool(GeminiClient geminiClient) {
        this.geminiClient = geminiClient;
    }

    @Override
    public String getName() {
        return "summarizer";
    }

    @Override
    public String getDescription() {
        return "Summarizes long text or research snippets into concise bullet points or a short paragraph.";
    }

    @Override
    public String getParametersDescription() {
        return "{\"text\": \"the text to summarize\", \"maxPoints\": \"optional integer 1-8 (default 3)\", \"style\": \"optional 'bullet' or 'paragraph'\"}";
    }

    @Override
    public ToolResult execute(Map<String, Object> arguments) {
        String text = AgentTool.stringArg(arguments, "text");
        if (text.isBlank()) {
            return ToolResult.error("Missing required argument 'text'.");
        }
        if (text.length() > MAX_TEXT_LENGTH) {
            return ToolResult.error("Text exceeds maximum length of " + MAX_TEXT_LENGTH + " characters.");
        }

        int maxPoints = Math.max(1, Math.min(8, AgentTool.intArg(arguments, "maxPoints", 3)));
        String style = AgentTool.stringArg(arguments, "style");
        if (style.isBlank()) {
            style = "bullet";
        }

        if (geminiClient.isConfigured()) {
            try {
                String systemPrompt = "You are a concise, accurate summarization assistant. Only summarize facts present in the provided text.";
                String userPrompt = String.format(
                        "Summarize the following text in %s format using at most %d key points:%n%n%s",
                        style, maxPoints, text);
                String summary = geminiClient.generateText(systemPrompt, userPrompt);
                return ToolResult.ok(summary);
            } catch (Exception ignored) {
                // Fall back to deterministic Java extractive summarizer if Gemini call fails
            }
        }

        return ToolResult.ok(extractiveSummarize(text, maxPoints, "paragraph".equalsIgnoreCase(style)));
    }

    /**
     * Pure-Java extractive summarizer that scores sentences by meaningful term frequency.
     */
    private String extractiveSummarize(String text, int maxPoints, boolean asParagraph) {
        String[] rawSentences = text.split("(?<=[.!?])\\s+");
        List<String> sentences = new ArrayList<>();
        for (String s : rawSentences) {
            String trimmed = s.trim();
            if (!trimmed.isEmpty()) {
                sentences.add(trimmed);
            }
        }
        if (sentences.size() <= maxPoints) {
            return formatSentences(sentences, asParagraph);
        }

        Map<String, Integer> wordFreq = new HashMap<>();
        for (String sentence : sentences) {
            for (String word : tokenize(sentence)) {
                if (!STOP_WORDS.contains(word) && word.length() > 2) {
                    wordFreq.merge(word, 1, Integer::sum);
                }
            }
        }

        record ScoredSentence(int index, String text, double score) {}
        List<ScoredSentence> scored = new ArrayList<>();
        for (int i = 0; i < sentences.size(); i++) {
            String sentence = sentences.get(i);
            List<String> tokens = tokenize(sentence);
            double score = 0;
            for (String token : tokens) {
                score += wordFreq.getOrDefault(token, 0);
            }
            if (!tokens.isEmpty()) {
                score /= Math.sqrt(tokens.size());
            }
            if (i == 0) {
                score *= 1.15; // slight boost for opening topic sentence
            }
            scored.add(new ScoredSentence(i, sentence, score));
        }

        List<ScoredSentence> top = scored.stream()
                .sorted(Comparator.comparingDouble(ScoredSentence::score).reversed())
                .limit(maxPoints)
                .sorted(Comparator.comparingInt(ScoredSentence::index))
                .toList();

        List<String> selected = top.stream().map(ScoredSentence::text).toList();
        return formatSentences(selected, asParagraph);
    }

    private List<String> tokenize(String sentence) {
        String[] parts = sentence.toLowerCase(Locale.ROOT).split("[^a-z0-9]+");
        List<String> tokens = new ArrayList<>();
        for (String part : parts) {
            if (!part.isBlank()) {
                tokens.add(part);
            }
        }
        return tokens;
    }

    private String formatSentences(List<String> sentences, boolean asParagraph) {
        if (asParagraph) {
            return String.join(" ", sentences);
        }
        StringBuilder sb = new StringBuilder();
        for (String sentence : sentences) {
            sb.append("- ").append(sentence).append("\n");
        }
        return sb.toString().trim();
    }
}
