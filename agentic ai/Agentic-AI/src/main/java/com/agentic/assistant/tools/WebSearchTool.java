package com.agentic.assistant.tools;

import com.agentic.assistant.config.AgentConfig;
import com.agentic.assistant.model.ToolResult;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Searches the web for live information.
 * Uses Tavily API or Serper API when configured via environment variables,
 * and falls back to Wikipedia + DuckDuckGo Instant Answer APIs for zero-config usage.
 */
@Component
public class WebSearchTool implements AgentTool {

    private static final int MAX_QUERY_LENGTH = 300;
    private static final Duration SEARCH_TIMEOUT = Duration.ofSeconds(15);

    private final HttpClient httpClient;
    private final ObjectMapper objectMapper;
    private final AgentConfig config;

    public WebSearchTool(HttpClient httpClient, ObjectMapper objectMapper, AgentConfig config) {
        this.httpClient = httpClient;
        this.objectMapper = objectMapper;
        this.config = config;
    }

    @Override
    public String getName() {
        return "web_search";
    }

    @Override
    public String getDescription() {
        return "Searches the internet for facts, articles, definitions, and recent information using a search API.";
    }

    @Override
    public String getParametersDescription() {
        return "{\"query\": \"search query string\", \"maxResults\": \"optional integer 1-5 (default 3)\"}";
    }

    @Override
    public ToolResult execute(Map<String, Object> arguments) {
        String query = AgentTool.stringArg(arguments, "query");
        if (query.isBlank()) {
            return ToolResult.error("Missing required argument 'query'.");
        }
        if (query.length() > MAX_QUERY_LENGTH) {
            return ToolResult.error("Search query is too long (max " + MAX_QUERY_LENGTH + " characters).");
        }

        int maxResults = Math.max(1, Math.min(5, AgentTool.intArg(arguments, "maxResults", 3)));

        try {
            String tavilyKey = config.getSearch().getTavilyApiKey();
            if (tavilyKey != null && !tavilyKey.isBlank()) {
                return searchWithTavily(query, maxResults, tavilyKey.trim());
            }

            String serperKey = config.getSearch().getSerperApiKey();
            if (serperKey != null && !serperKey.isBlank()) {
                return searchWithSerper(query, maxResults, serperKey.trim());
            }

            return searchWithPublicApis(query, maxResults);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return ToolResult.error("Web search was interrupted.");
        } catch (IOException e) {
            return ToolResult.error("Web search failed due to network error: " + e.getMessage());
        } catch (Exception e) {
            return ToolResult.error("Web search failed: " + e.getMessage());
        }
    }

    private ToolResult searchWithTavily(String query, int maxResults, String apiKey)
            throws IOException, InterruptedException {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("api_key", apiKey);
        payload.put("query", query);
        payload.put("max_results", maxResults);
        payload.put("include_answer", true);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("https://api.tavily.com/search"))
                .timeout(SEARCH_TIMEOUT)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(payload)))
                .build();

        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            return ToolResult.error("Tavily search returned HTTP " + response.statusCode());
        }

        JsonNode root = objectMapper.readTree(response.body());
        List<String> lines = new ArrayList<>();
        String answer = root.path("answer").asString("");
        if (!answer.isBlank()) {
            lines.add("Direct Answer: " + answer);
        }
        int idx = 1;
        for (JsonNode item : root.path("results")) {
            lines.add(String.format("%d. %s%n   URL: %s%n   Snippet: %s",
                    idx++,
                    item.path("title").asString("Untitled"),
                    item.path("url").asString(""),
                    item.path("content").asString("")));
        }
        return lines.isEmpty()
                ? ToolResult.ok("No web results found for: " + query)
                : ToolResult.ok("Search Results (Tavily) for \"" + query + "\":\n" + String.join("\n", lines));
    }

    private ToolResult searchWithSerper(String query, int maxResults, String apiKey)
            throws IOException, InterruptedException {
        Map<String, Object> payload = Map.of("q", query, "num", maxResults);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("https://google.serper.dev/search"))
                .timeout(SEARCH_TIMEOUT)
                .header("Content-Type", "application/json")
                .header("X-API-KEY", apiKey)
                .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(payload)))
                .build();

        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            return ToolResult.error("Serper search returned HTTP " + response.statusCode());
        }

        JsonNode root = objectMapper.readTree(response.body());
        List<String> lines = new ArrayList<>();
        int idx = 1;
        for (JsonNode item : root.path("organic")) {
            if (idx > maxResults) {
                break;
            }
            lines.add(String.format("%d. %s%n   URL: %s%n   Snippet: %s",
                    idx++,
                    item.path("title").asString("Untitled"),
                    item.path("link").asString(""),
                    item.path("snippet").asString("")));
        }
        return lines.isEmpty()
                ? ToolResult.ok("No web results found for: " + query)
                : ToolResult.ok("Search Results (Serper) for \"" + query + "\":\n" + String.join("\n", lines));
    }

    private ToolResult searchWithPublicApis(String query, int maxResults)
            throws IOException, InterruptedException {
        List<String> lines = new ArrayList<>();
        String encodedQuery = URLEncoder.encode(query, StandardCharsets.UTF_8);

        // 1. Query DuckDuckGo Instant Answer API
        String ddgUrl = "https://api.duckduckgo.com/?q=" + encodedQuery + "&format=json&no_html=1&skip_disambig=1";
        HttpRequest ddgReq = HttpRequest.newBuilder()
                .uri(URI.create(ddgUrl))
                .timeout(SEARCH_TIMEOUT)
                .header("User-Agent", "JavaAgenticAssistant/1.0")
                .GET()
                .build();
        HttpResponse<String> ddgRes = httpClient.send(ddgReq, HttpResponse.BodyHandlers.ofString());
        if (ddgRes.statusCode() == 200 && ddgRes.body() != null && !ddgRes.body().isBlank()) {
            JsonNode ddgRoot = objectMapper.readTree(ddgRes.body());
            String abstractText = ddgRoot.path("AbstractText").asString("");
            String abstractUrl = ddgRoot.path("AbstractURL").asString("");
            if (!abstractText.isBlank()) {
                lines.add("Instant Answer: " + abstractText + (abstractUrl.isBlank() ? "" : " (" + abstractUrl + ")"));
            }
            for (JsonNode topic : ddgRoot.path("RelatedTopics")) {
                if (lines.size() >= maxResults) {
                    break;
                }
                String text = topic.path("Text").asString("");
                String url = topic.path("FirstURL").asString("");
                if (!text.isBlank()) {
                    lines.add("- " + text + (url.isBlank() ? "" : " (" + url + ")"));
                }
            }
        }

        // 2. Query Wikipedia Search API to supplement or provide rich factual snippets
        String wikiUrl = "https://en.wikipedia.org/w/api.php?action=query&list=search&srsearch="
                + encodedQuery + "&srlimit=" + maxResults + "&format=json&utf8=1";
        HttpRequest wikiReq = HttpRequest.newBuilder()
                .uri(URI.create(wikiUrl))
                .timeout(SEARCH_TIMEOUT)
                .header("User-Agent", "JavaAgenticAssistant/1.0")
                .GET()
                .build();
        HttpResponse<String> wikiRes = httpClient.send(wikiReq, HttpResponse.BodyHandlers.ofString());
        if (wikiRes.statusCode() == 200 && wikiRes.body() != null && !wikiRes.body().isBlank()) {
            JsonNode wikiSearch = objectMapper.readTree(wikiRes.body()).path("query").path("search");
            int count = 1;
            for (JsonNode item : wikiSearch) {
                String title = item.path("title").asString("");
                String snippet = stripHtml(item.path("snippet").asString(""));
                String pageUrl = "https://en.wikipedia.org/wiki/" + URLEncoder.encode(title.replace(' ', '_'), StandardCharsets.UTF_8);
                lines.add(String.format("Wikipedia %d. %s%n   URL: %s%n   Snippet: %s", count++, title, pageUrl, snippet));
            }
        }

        if (lines.isEmpty()) {
            return ToolResult.ok("No public web results were found for \"" + query + "\".");
        }
        return ToolResult.ok("Web Search Results for \"" + query + "\":\n" + String.join("\n", lines));
    }

    private String stripHtml(String raw) {
        return raw.replaceAll("<[^>]*>", "")
                .replace("&quot;", "\"")
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replaceAll("\\s+", " ")
                .trim();
    }
}
