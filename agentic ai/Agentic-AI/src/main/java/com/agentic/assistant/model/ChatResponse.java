package com.agentic.assistant.model;

import java.util.ArrayList;
import java.util.List;

/**
 * Full REST response returned to the frontend containing the final answer,
 * the agent's plan, all tool execution logs, and any safety confirmation prompt.
 */
public class ChatResponse {

    private String sessionId;
    private String status; // COMPLETED, AWAITING_CONFIRMATION, MAX_ITERATIONS_REACHED, ERROR
    private String reply;
    private AgentPlan plan;
    private List<ToolExecutionLog> toolLogs = new ArrayList<>();
    private int iterationsUsed;
    private int maxIterations;
    private ConfirmationRequest confirmationRequest;
    private String errorMessage;

    public String getSessionId() {
        return sessionId;
    }

    public void setSessionId(String sessionId) {
        this.sessionId = sessionId;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getReply() {
        return reply;
    }

    public void setReply(String reply) {
        this.reply = reply;
    }

    public AgentPlan getPlan() {
        return plan;
    }

    public void setPlan(AgentPlan plan) {
        this.plan = plan;
    }

    public List<ToolExecutionLog> getToolLogs() {
        return toolLogs;
    }

    public void setToolLogs(List<ToolExecutionLog> toolLogs) {
        this.toolLogs = toolLogs != null ? new ArrayList<>(toolLogs) : new ArrayList<>();
    }

    public int getIterationsUsed() {
        return iterationsUsed;
    }

    public void setIterationsUsed(int iterationsUsed) {
        this.iterationsUsed = iterationsUsed;
    }

    public int getMaxIterations() {
        return maxIterations;
    }

    public void setMaxIterations(int maxIterations) {
        this.maxIterations = maxIterations;
    }

    public ConfirmationRequest getConfirmationRequest() {
        return confirmationRequest;
    }

    public void setConfirmationRequest(ConfirmationRequest confirmationRequest) {
        this.confirmationRequest = confirmationRequest;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public void setErrorMessage(String errorMessage) {
        this.errorMessage = errorMessage;
    }
}
