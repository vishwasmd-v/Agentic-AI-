package com.agentic.assistant.model;

/**
 * Standardized return value from executing any AgentTool.
 */
public class ToolResult {

    private final boolean success;
    private final String output;

    private ToolResult(boolean success, String output) {
        this.success = success;
        this.output = output;
    }

    public static ToolResult ok(String output) {
        return new ToolResult(true, output);
    }

    public static ToolResult error(String errorMessage) {
        return new ToolResult(false, errorMessage);
    }

    public boolean isSuccess() {
        return success;
    }

    public String getOutput() {
        return output;
    }
}
