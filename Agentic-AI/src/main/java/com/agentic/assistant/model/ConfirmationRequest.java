package com.agentic.assistant.model;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Represents a pending external or irreversible action that requires explicit user confirmation
 * before the agent executes it.
 */
public class ConfirmationRequest {

    private String actionId;
    private String toolName;
    private String summary;
    private Map<String, Object> arguments = new LinkedHashMap<>();

    public ConfirmationRequest() {
    }

    public ConfirmationRequest(String actionId, String toolName, String summary, Map<String, Object> arguments) {
        this.actionId = actionId;
        this.toolName = toolName;
        this.summary = summary;
        this.arguments = arguments != null ? new LinkedHashMap<>(arguments) : new LinkedHashMap<>();
    }

    public String getActionId() {
        return actionId;
    }

    public void setActionId(String actionId) {
        this.actionId = actionId;
    }

    public String getToolName() {
        return toolName;
    }

    public void setToolName(String toolName) {
        this.toolName = toolName;
    }

    public String getSummary() {
        return summary;
    }

    public void setSummary(String summary) {
        this.summary = summary;
    }

    public Map<String, Object> getArguments() {
        return arguments;
    }

    public void setArguments(Map<String, Object> arguments) {
        this.arguments = arguments != null ? new LinkedHashMap<>(arguments) : new LinkedHashMap<>();
    }
}
