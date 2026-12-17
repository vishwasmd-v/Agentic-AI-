package com.agentic.assistant.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.net.http.HttpClient;
import java.time.Duration;

/**
 * Provides shared infrastructure beans such as the Java HttpClient used by GeminiClient
 * and WebSearchTool, and binds application.properties values into AgentConfig.
 */
@Configuration
public class AppConfig {

    @Bean
    public HttpClient httpClient(@Value("${gemini.api.timeout-seconds:30}") int timeoutSeconds) {
        return HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(Math.max(5, timeoutSeconds)))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
    }

    @Bean
    public AgentConfig agentConfig(
            @Value("${gemini.api.key:}") String geminiKey,
            @Value("${gemini.api.model:gemini-3-flash-preview}") String geminiModel,
            @Value("${gemini.api.base-url:https://generativelanguage.googleapis.com/v1beta/models}") String geminiBaseUrl,
            @Value("${gemini.api.timeout-seconds:15}") int timeoutSeconds,
            @Value("${agent.max-iterations:6}") int maxIterations,
            @Value("${agent.memory.max-messages:20}") int maxMemoryMessages,
            @Value("${search.tavily.api-key:}") String tavilyApiKey,
            @Value("${search.serper.api-key:}") String serperApiKey) {
        AgentConfig config = new AgentConfig();
        config.getGemini().setKey(geminiKey);
        config.getGemini().setModel(geminiModel);
        config.getGemini().setBaseUrl(geminiBaseUrl);
        config.getGemini().setTimeoutSeconds(timeoutSeconds);
        config.getAgent().setMaxIterations(Math.max(1, maxIterations));
        config.getAgent().setMaxMemoryMessages(Math.max(2, maxMemoryMessages));
        config.getSearch().setTavilyApiKey(tavilyApiKey);
        config.getSearch().setSerperApiKey(serperApiKey);
        return config;
    }
}
