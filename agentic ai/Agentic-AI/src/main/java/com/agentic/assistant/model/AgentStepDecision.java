package com.agentic.assistant.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Structured decision returned by Gemini during each iteration of the agent loop.
 * Gemini specifies either a TOOL_CALL (with toolName and toolArguments) or a FINAL_ANSWER.
 */
public class AgentStepDecision {

    private String objective;
    private List<String> planSteps = new ArrayList<>();
    private String thought;
    private String action; // "TOOL_CALL" or "FINAL_ANSWER"
    private String toolName;
    private Map<String, Object> toolArguments = new LinkedHashMap<>();
    private String finalAnswer;

    public String getObjective() {
        return objective;
    }

    public void setObjective(String objective) {
        this.objective = objective;
    }

    public List<String> getPlanSteps() {
        return planSteps;
    }

    public void setPlanSteps(List<String> planSteps) {
        this.planSteps = planSteps != null ? new ArrayList<>(planSteps) : new ArrayList<>();
    }

    public String getThought() {
        return thought;
    }

    public void setThought(String thought) {
        this.thought = thought;
    }

    public String getAction() {
        return action;
    }

    public void setAction(String action) {
        this.action = action;
    }

    public String getToolName() {
        return toolName;
    }

    public void setToolName(String toolName) {
        this.toolName = toolName;
    }

    public Map<String, Object> getToolArguments() {
        return toolArguments;
    }

    public void setToolArguments(Map<String, Object> toolArguments) {
        this.toolArguments = toolArguments != null ? new LinkedHashMap<>(toolArguments) : new LinkedHashMap<>();
    }

    public String getFinalAnswer() {
        return finalAnswer;
    }

    public void setFinalAnswer(String finalAnswer) {
        this.finalAnswer = finalAnswer;
    }

    public boolean isToolCall() {
        return "TOOL_CALL".equalsIgnoreCase(action);
    }
}
