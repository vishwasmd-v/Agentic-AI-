package com.agentic.assistant.service;

import com.agentic.assistant.agent.AgentExecutor;
import com.agentic.assistant.config.AgentConfig;
import com.agentic.assistant.memory.AgentMemory;
import com.agentic.assistant.model.ChatRequest;
import com.agentic.assistant.model.ChatResponse;
import com.agentic.assistant.model.ConfirmationDecisionRequest;
import com.agentic.assistant.model.Note;
import com.agentic.assistant.model.ToolDefinition;
import com.agentic.assistant.tools.NotesTool;
import com.agentic.assistant.tools.ToolRegistry;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Coordinates user chat sessions, input validation, conversation memory,
 * pending safety confirmations, and autonomous execution via AgentExecutor.
 */
@Service
public class AgentService {

    private static final int MAX_USER_MESSAGE_LENGTH = 4000;

    private final AgentExecutor agentExecutor;
    private final AgentMemory agentMemory;
    private final ToolRegistry toolRegistry;
    private final NotesTool notesTool;
    private final int maxIterations;

    private final Map<String, AgentExecutor.PendingExecution> pendingActions = new ConcurrentHashMap<>();

    public AgentService(AgentExecutor agentExecutor,
                        AgentMemory agentMemory,
                        ToolRegistry toolRegistry,
                        NotesTool notesTool,
                        AgentConfig config) {
        this.agentExecutor = agentExecutor;
        this.agentMemory = agentMemory;
        this.toolRegistry = toolRegistry;
        this.notesTool = notesTool;
        this.maxIterations = Math.max(1, config.getAgent().getMaxIterations());
    }

    /**
     * Validates a chat request, runs the agent loop, updates session memory, and returns the response.
     */
    public ChatResponse handleChat(ChatRequest request) {
        if (request == null || request.getMessage() == null || request.getMessage().isBlank()) {
            throw new IllegalArgumentException("Message must not be empty.");
        }
        String message = request.getMessage().trim();
        if (message.length() > MAX_USER_MESSAGE_LENGTH) {
            throw new IllegalArgumentException("Message exceeds maximum length of " + MAX_USER_MESSAGE_LENGTH + " characters.");
        }

        String sessionId = normalizeSessionId(request.getSessionId());
        // Clear any stale unconfirmed action for this session when a new prompt arrives
        clearPendingForSession(sessionId);

        AgentExecutor.ExecutionOutcome outcome = agentExecutor.execute(sessionId, message);
        ChatResponse response = outcome.response();

        if (outcome.pendingExecution() != null) {
            pendingActions.put(outcome.pendingExecution().actionId(), outcome.pendingExecution());
        } else if (!"ERROR".equals(response.getStatus()) && response.getReply() != null) {
            agentMemory.addMessage(sessionId, "user", message);
            agentMemory.addMessage(sessionId, "assistant", response.getReply());
        }

        return response;
    }

    /**
     * Processes user approval or cancellation for a pending destructive/external tool action.
     */
    public ChatResponse handleConfirmation(ConfirmationDecisionRequest decision) {
        if (decision == null || decision.getActionId() == null || decision.getActionId().isBlank()) {
            throw new IllegalArgumentException("Confirmation actionId is required.");
        }

        AgentExecutor.PendingExecution pending = pendingActions.remove(decision.getActionId());
        if (pending == null) {
            ChatResponse missing = new ChatResponse();
            missing.setSessionId(normalizeSessionId(decision.getSessionId()));
            missing.setStatus("ERROR");
            missing.setMaxIterations(maxIterations);
            missing.setErrorMessage("This confirmation request has expired or was already handled.");
            missing.setReply("This confirmation request has expired or was already handled.");
            return missing;
        }

        if (decision.getSessionId() != null && !decision.getSessionId().isBlank()
                && !pending.sessionId().equals(decision.getSessionId().trim())) {
            pendingActions.put(pending.actionId(), pending);
            throw new IllegalArgumentException("Confirmation action does not belong to the active session.");
        }

        AgentExecutor.ExecutionOutcome outcome = agentExecutor.resumeAfterConfirmation(pending, decision.isApproved());
        ChatResponse response = outcome.response();

        if (outcome.pendingExecution() != null) {
            pendingActions.put(outcome.pendingExecution().actionId(), outcome.pendingExecution());
        } else if (!"ERROR".equals(response.getStatus()) && response.getReply() != null) {
            agentMemory.addMessage(pending.sessionId(), "user", pending.userMessage());
            agentMemory.addMessage(pending.sessionId(), "assistant", response.getReply());
        }

        return response;
    }

    /**
     * Clears conversation memory and any pending confirmation for a session.
     */
    public void clearSession(String sessionId) {
        if (sessionId == null || sessionId.isBlank()) {
            return;
        }
        String trimmed = sessionId.trim();
        agentMemory.clearSession(trimmed);
        clearPendingForSession(trimmed);
    }

    public List<ToolDefinition> getAvailableTools() {
        return toolRegistry.getAllDefinitions();
    }

    public List<Note> getSavedNotes() {
        return notesTool.getAllNotes();
    }

    private void clearPendingForSession(String sessionId) {
        pendingActions.entrySet().removeIf(entry -> entry.getValue().sessionId().equals(sessionId));
    }

    private String normalizeSessionId(String sessionId) {
        if (sessionId == null || sessionId.isBlank()) {
            return "session-" + UUID.randomUUID().toString().substring(0, 8);
        }
        return sessionId.trim();
    }
}
