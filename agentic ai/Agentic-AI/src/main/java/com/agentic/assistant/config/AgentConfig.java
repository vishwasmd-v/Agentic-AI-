package com.agentic.assistant.config;

/**
 * Configuration holder for Gemini API, agent execution loop, and optional search providers.
 * API keys are bound from environment variables via application.properties.
 */
public class AgentConfig {

    private final Gemini gemini = new Gemini();
    private final Agent agent = new Agent();
    private final Search search = new Search();

    public Gemini getGemini() {
        return gemini;
    }

    public Agent getAgent() {
        return agent;
    }

    public Search getSearch() {
        return search;
    }

    public static class Gemini {
        private String key = "";
        private String model = "gemini-3-flash-preview";
        private String baseUrl = "https://generativelanguage.googleapis.com/v1beta/models";
        private int timeoutSeconds = 15;

        public String getKey() {
            return key;
        }

        public void setKey(String key) {
            this.key = key;
        }

        public String getModel() {
            return model;
        }

        public void setModel(String model) {
            this.model = model;
        }

        public String getBaseUrl() {
            return baseUrl;
        }

        public void setBaseUrl(String baseUrl) {
            this.baseUrl = baseUrl;
        }

        public int getTimeoutSeconds() {
            return timeoutSeconds;
        }

        public void setTimeoutSeconds(int timeoutSeconds) {
            this.timeoutSeconds = timeoutSeconds;
        }
    }

    public static class Agent {
        private int maxIterations = 6;
        private int maxMemoryMessages = 20;

        public int getMaxIterations() {
            return maxIterations;
        }

        public void setMaxIterations(int maxIterations) {
            this.maxIterations = maxIterations;
        }

        public int getMaxMemoryMessages() {
            return maxMemoryMessages;
        }

        public void setMaxMemoryMessages(int maxMemoryMessages) {
            this.maxMemoryMessages = maxMemoryMessages;
        }
    }

    public static class Search {
        private String tavilyApiKey = "";
        private String serperApiKey = "";

        public String getTavilyApiKey() {
            return tavilyApiKey;
        }

        public void setTavilyApiKey(String tavilyApiKey) {
            this.tavilyApiKey = tavilyApiKey;
        }

        public String getSerperApiKey() {
            return serperApiKey;
        }

        public void setSerperApiKey(String serperApiKey) {
            this.serperApiKey = serperApiKey;
        }
    }
}
