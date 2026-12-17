package com.agentic.assistant.model;

import java.time.Instant;

/**
 * Represents a single conversational turn stored in AgentMemory.
 */
public class MemoryMessage {

    private String role; // "user" or "assistant"
    private String content;
    private Instant timestamp;

    public MemoryMessage() {
    }

    public MemoryMessage(String role, String content, Instant timestamp) {
        this.role = role;
        this.content = content;
        this.timestamp = timestamp;
    }

    public String getRole() {
        return role;
    }

    public void setRole(String role) {
        this.role = role;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }

    public Instant getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(Instant timestamp) {
        this.timestamp = timestamp;
    }
}
