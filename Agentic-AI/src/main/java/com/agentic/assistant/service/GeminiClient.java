package com.agentic.assistant.service;

import com.agentic.assistant.config.AgentConfig;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * REST client for Google's Gemini API (generateContent endpoint).
 * Reads the API key from configuration (bound to GEMINI_API_KEY) and sends requests
 * using the x-goog-api-key header so secrets never appear in URLs or logs.
 */
@Service
public class GeminiClient {

    private final HttpClient httpClient;
    private final ObjectMapper objectMapper;
    private final AgentConfig config;

    public GeminiClient(HttpClient httpClient, ObjectMapper objectMapper, AgentConfig config) {
        this.httpClient = httpClient;
        this.objectMapper = objectMapper;
        this.config = config;
    }

    /**
     * Returns true when a non-blank Gemini API key is configured.
     */
    public boolean isConfigured() {
        return !resolveApiKey().isBlank();
    }

    private String resolveApiKey() {
        String key = config.getGemini().getKey();
        if (key == null) {
            return "";
        }
        String trimmed = key.trim();
        if ((trimmed.startsWith("\"") && trimmed.endsWith("\"") && trimmed.length() >= 2)
                || (trimmed.startsWith("'") && trimmed.endsWith("'") && trimmed.length() >= 2)) {
            trimmed = trimmed.substring(1, trimmed.length() - 1).trim();
        }
        return trimmed;
    }

    /**
     * Sends a prompt to Gemini and asks for a JSON response.
     */
    public String generateJson(String systemInstruction, String userPrompt) {
        return callGenerateContent(systemInstruction, userPrompt, true);
    }

    /**
     * Sends a prompt to Gemini and asks for a plain text response.
     */
    public String generateText(String systemInstruction, String userPrompt) {
        return callGenerateContent(systemInstruction, userPrompt, false);
    }

    private String callGenerateContent(String systemInstruction, String userPrompt, boolean expectJson) {
        if (!isConfigured()) {
            throw new IllegalStateException(
                    "GEMINI_API_KEY is not set. Please set the GEMINI_API_KEY environment variable and restart the server.");
        }

        String primaryModel = config.getGemini().getModel();
        String baseUrl = config.getGemini().getBaseUrl().replaceAll("/+$", "");

        Map<String, Object> body = new LinkedHashMap<>();
        if (systemInstruction != null && !systemInstruction.isBlank()) {
            body.put("system_instruction", Map.of(
                    "parts", List.of(Map.of("text", systemInstruction))
            ));
        }

        body.put("contents", List.of(Map.of(
                "role", "user",
                "parts", List.of(Map.of("text", userPrompt))
        )));

        Map<String, Object> generationConfig = new LinkedHashMap<>();
        generationConfig.put("temperature", expectJson ? 0.2 : 0.4);
        if (expectJson) {
            generationConfig.put("responseMimeType", "application/json");
        }
        body.put("generationConfig", generationConfig);

        String requestJson = objectMapper.writeValueAsString(body);
        int timeoutSeconds = Math.max(5, config.getGemini().getTimeoutSeconds());
        String apiKey = resolveApiKey();

        List<String> candidateModels = new java.util.ArrayList<>();
        candidateModels.add(primaryModel);
        for (String fallback : List.of(
                "gemini-3.1-flash-lite-preview",
                "gemini-3.5-flash-lite",
                "gemini-flash-lite-latest")) {
            if (!candidateModels.contains(fallback)) {
                candidateModels.add(fallback);
            }
        }

        HttpResponse<String> response = sendAcrossCandidateModels(baseUrl, candidateModels, apiKey, requestJson, timeoutSeconds);

        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new GeminiApiException(extractApiErrorMessage(response.statusCode(), response.body()));
        }

        return extractTextFromResponse(response.body());
    }

    private HttpResponse<String> sendAcrossCandidateModels(String baseUrl,
                                                             List<String> models,
                                                             String apiKey,
                                                             String requestJson,
                                                             int timeoutSeconds) {
        GeminiApiException lastException = null;
        HttpResponse<String> lastResponse = null;

        for (int i = 0; i < models.size(); i++) {
            String model = models.get(i);
            boolean hasFallback = i < models.size() - 1;
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl + "/" + model + ":generateContent"))
                    .timeout(Duration.ofSeconds(timeoutSeconds))
                    .header("Content-Type", "application/json")
                    .header("x-goog-api-key", apiKey)
                    .POST(HttpRequest.BodyPublishers.ofString(requestJson))
                    .build();

            try {
                HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
                lastResponse = response;
                int status = response.statusCode();
                if (status >= 200 && status < 300) {
                    return response;
                }
                if (hasFallback && (status == 404 || status == 429 || status == 502 || status == 503 || status == 504)) {
                    continue;
                }
                return response;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new GeminiApiException("Gemini API request was interrupted.", e);
            } catch (java.net.http.HttpTimeoutException e) {
                lastException = new GeminiApiException("Gemini API request timed out after " + timeoutSeconds + "s.", e);
                if (!hasFallback) {
                    throw lastException;
                }
            } catch (IOException e) {
                lastException = new GeminiApiException("Unable to reach Gemini API: " + e.getMessage(), e);
                if (!hasFallback) {
                    throw lastException;
                }
            }
        }

        if (lastResponse != null) {
            return lastResponse;
        }
        throw lastException != null ? lastException : new GeminiApiException("Unable to reach Gemini API.");
    }

    private String extractTextFromResponse(String responseBody) {
        JsonNode root = objectMapper.readTree(responseBody);
        JsonNode candidates = root.path("candidates");
        if (!candidates.isArray() || candidates.isEmpty()) {
            JsonNode promptFeedback = root.path("promptFeedback");
            String blockReason = promptFeedback.path("blockReason").asString("");
            if (!blockReason.isBlank()) {
                throw new GeminiApiException("Gemini blocked the response (" + blockReason + ").");
            }
            throw new GeminiApiException("Gemini returned an empty response with no candidates.");
        }

        JsonNode parts = candidates.get(0).path("content").path("parts");
        if (!parts.isArray() || parts.isEmpty()) {
            throw new GeminiApiException("Gemini candidate contained no text parts.");
        }

        StringBuilder sb = new StringBuilder();
        for (JsonNode part : parts) {
            String text = part.path("text").asString("");
            if (!text.isBlank()) {
                if (!sb.isEmpty()) {
                    sb.append("\n");
                }
                sb.append(text);
            }
        }
        if (sb.isEmpty()) {
            throw new GeminiApiException("Gemini returned blank text content.");
        }
        return sb.toString().trim();
    }

    private String extractApiErrorMessage(int statusCode, String responseBody) {
        try {
            JsonNode root = objectMapper.readTree(responseBody);
            String message = root.path("error").path("message").asString("");
            if (!message.isBlank()) {
                return "Gemini API error (" + statusCode + "): " + message;
            }
        } catch (Exception ignored) {
            // Fall through to generic status message
        }
        return "Gemini API returned HTTP " + statusCode + ".";
    }

    /**
     * Runtime exception thrown when Gemini API communication or response parsing fails.
     */
    public static class GeminiApiException extends RuntimeException {
        public GeminiApiException(String message) {
            super(message);
        }

        public GeminiApiException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
