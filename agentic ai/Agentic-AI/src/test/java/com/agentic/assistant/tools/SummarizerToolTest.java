package com.agentic.assistant.tools;

import com.agentic.assistant.config.AgentConfig;
import com.agentic.assistant.model.ToolResult;
import com.agentic.assistant.service.GeminiClient;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import java.net.http.HttpClient;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class SummarizerToolTest {

    @Test
    void fallsBackToExtractiveSummarizationWhenGeminiKeyMissing() {
        AgentConfig config = new AgentConfig();
        GeminiClient geminiClient = new GeminiClient(HttpClient.newHttpClient(), new ObjectMapper(), config);
        SummarizerTool summarizer = new SummarizerTool(geminiClient);

        String paragraph = "Java is a widely used object-oriented programming language. "
                + "Spring Boot simplifies building production-ready Java web applications. "
                + "Virtual threads improve concurrency for I/O-bound workloads. "
                + "Maven manages project dependencies and builds consistently.";

        ToolResult result = summarizer.execute(Map.of("text", paragraph, "maxPoints", 2, "style", "bullet"));
        assertTrue(result.isSuccess());
        assertTrue(result.getOutput().contains("- "));
    }

    @Test
    void rejectsBlankText() {
        AgentConfig config = new AgentConfig();
        GeminiClient geminiClient = new GeminiClient(HttpClient.newHttpClient(), new ObjectMapper(), config);
        SummarizerTool summarizer = new SummarizerTool(geminiClient);

        ToolResult result = summarizer.execute(Map.of("text", " "));
        assertFalse(result.isSuccess());
    }
}
