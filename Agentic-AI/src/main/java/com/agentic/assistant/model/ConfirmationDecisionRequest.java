package com.agentic.assistant.model;

/**
 * Request body sent when the user approves or cancels a pending confirmation action.
 */
public class ConfirmationDecisionRequest {

    private String sessionId;
    private String actionId;
    private boolean approved;

    public ConfirmationDecisionRequest() {
    }

    public ConfirmationDecisionRequest(String sessionId, String actionId, boolean approved) {
        this.sessionId = sessionId;
        this.actionId = actionId;
        this.approved = approved;
    }

    public String getSessionId() {
        return sessionId;
    }

    public void setSessionId(String sessionId) {
        this.sessionId = sessionId;
    }

    public String getActionId() {
        return actionId;
    }

    public void setActionId(String actionId) {
        this.actionId = actionId;
    }

    public boolean isApproved() {
        return approved;
    }

    public void setApproved(boolean approved) {
        this.approved = approved;
    }
}
