package com.agentic.assistant.model;

/**
 * Metadata describing an available tool for the UI and Gemini prompt generation.
 */
public class ToolDefinition {

    private String name;
    private String description;
    private String parametersDescription;
    private boolean requiresConfirmation;

    public ToolDefinition() {
    }

    public ToolDefinition(String name, String description, String parametersDescription, boolean requiresConfirmation) {
        this.name = name;
        this.description = description;
        this.parametersDescription = parametersDescription;
        this.requiresConfirmation = requiresConfirmation;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getParametersDescription() {
        return parametersDescription;
    }

    public void setParametersDescription(String parametersDescription) {
        this.parametersDescription = parametersDescription;
    }

    public boolean isRequiresConfirmation() {
        return requiresConfirmation;
    }

    public void setRequiresConfirmation(boolean requiresConfirmation) {
        this.requiresConfirmation = requiresConfirmation;
    }
}
