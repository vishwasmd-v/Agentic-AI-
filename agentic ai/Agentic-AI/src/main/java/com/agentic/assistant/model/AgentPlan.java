package com.agentic.assistant.model;

import java.util.ArrayList;
import java.util.List;

/**
 * Represents the AI agent's high-level understanding and step-by-step plan
 * for fulfilling a user's request.
 */
public class AgentPlan {

    private String objective;
    private List<String> steps = new ArrayList<>();
    private String status;

    public AgentPlan() {
    }

    public AgentPlan(String objective, List<String> steps, String status) {
        this.objective = objective;
        this.steps = steps != null ? new ArrayList<>(steps) : new ArrayList<>();
        this.status = status;
    }

    public String getObjective() {
        return objective;
    }

    public void setObjective(String objective) {
        this.objective = objective;
    }

    public List<String> getSteps() {
        return steps;
    }

    public void setSteps(List<String> steps) {
        this.steps = steps != null ? new ArrayList<>(steps) : new ArrayList<>();
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }
}
