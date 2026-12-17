package com.agentic.assistant.model;

/**
 * Records a single tool invocation made by the agent during the execution loop.
 */
public class ToolExecutionLog {

    private int iteration;
    private String toolName;
    private String argumentsJson;
    private String output;
    private boolean success;
    private long durationMs;

    public ToolExecutionLog() {
    }

    public ToolExecutionLog(int iteration, String toolName, String argumentsJson,
                            String output, boolean success, long durationMs) {
        this.iteration = iteration;
        this.toolName = toolName;
        this.argumentsJson = argumentsJson;
        this.output = output;
        this.success = success;
        this.durationMs = durationMs;
    }

    public int getIteration() {
        return iteration;
    }

    public void setIteration(int iteration) {
        this.iteration = iteration;
    }

    public String getToolName() {
        return toolName;
    }

    public void setToolName(String toolName) {
        this.toolName = toolName;
    }

    public String getArgumentsJson() {
        return argumentsJson;
    }

    public void setArgumentsJson(String argumentsJson) {
        this.argumentsJson = argumentsJson;
    }

    public String getOutput() {
        return output;
    }

    public void setOutput(String output) {
        this.output = output;
    }

    public boolean isSuccess() {
        return success;
    }

    public void setSuccess(boolean success) {
        this.success = success;
    }

    public long getDurationMs() {
        return durationMs;
    }

    public void setDurationMs(long durationMs) {
        this.durationMs = durationMs;
    }
}
