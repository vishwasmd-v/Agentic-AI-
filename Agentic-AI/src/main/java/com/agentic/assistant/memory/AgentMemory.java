package com.agentic.assistant.memory;

import com.agentic.assistant.config.AgentConfig;
import com.agentic.assistant.model.MemoryMessage;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Stores per-session conversation history in memory so the AI agent can maintain
 * context across turns within a user session.
 */
@Component
public class AgentMemory {

    private final Map<String, Deque<MemoryMessage>> sessions = new ConcurrentHashMap<>();
    private final int maxMessagesPerSession;

    public AgentMemory(AgentConfig config) {
        this.maxMessagesPerSession = Math.max(2, config.getAgent().getMaxMemoryMessages());
    }

    /**
     * Appends a message to the session's conversation history, evicting the oldest
     * entries when the configured window size is exceeded.
     */
    public void addMessage(String sessionId, String role, String content) {
        if (sessionId == null || sessionId.isBlank() || content == null || content.isBlank()) {
            return;
        }
        Deque<MemoryMessage> history = sessions.computeIfAbsent(sessionId, key -> new ArrayDeque<>());
        synchronized (history) {
            history.addLast(new MemoryMessage(role, content.trim(), Instant.now()));
            while (history.size() > maxMessagesPerSession) {
                history.removeFirst();
            }
        }
    }

    /**
     * Returns an immutable snapshot of all messages stored for the given session.
     */
    public List<MemoryMessage> getHistory(String sessionId) {
        if (sessionId == null || sessionId.isBlank()) {
            return Collections.emptyList();
        }
        Deque<MemoryMessage> history = sessions.get(sessionId);
        if (history == null) {
            return Collections.emptyList();
        }
        synchronized (history) {
            return List.copyOf(new ArrayList<>(history));
        }
    }

    /**
     * Formats recent conversation turns into plain text for the Gemini reasoning prompt.
     */
    public String formatHistoryForPrompt(String sessionId) {
        List<MemoryMessage> messages = getHistory(sessionId);
        if (messages.isEmpty()) {
            return "No prior conversation history.";
        }
        StringBuilder sb = new StringBuilder();
        for (MemoryMessage msg : messages) {
            String speaker = "user".equalsIgnoreCase(msg.getRole()) ? "User" : "Assistant";
            sb.append(speaker).append(": ").append(msg.getContent()).append("\n");
        }
        return sb.toString().trim();
    }

    /**
     * Clears all stored messages for the given session.
     */
    public void clearSession(String sessionId) {
        if (sessionId != null && !sessionId.isBlank()) {
            sessions.remove(sessionId);
        }
    }
}
