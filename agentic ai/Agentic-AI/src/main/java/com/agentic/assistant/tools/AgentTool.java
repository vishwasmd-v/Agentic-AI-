package com.agentic.assistant.tools;

import com.agentic.assistant.model.ToolDefinition;
import com.agentic.assistant.model.ToolResult;

import java.util.Map;

/**
 * Common contract implemented by every tool available to the AI agent.
 */
public interface AgentTool {

    /**
     * Unique tool identifier used by the AI planner (e.g., "calculator", "notes").
     */
    String getName();

    /**
     * Human-readable summary of what this tool does.
     */
    String getDescription();

    /**
     * JSON-friendly specification of expected arguments for prompt instructions.
     */
    String getParametersDescription();

    /**
     * Indicates whether this tool can perform destructive or external actions that
     * require user confirmation (used for UI metadata).
     */
    default boolean requiresConfirmation() {
        return false;
    }

    /**
     * Runtime safety check to determine whether a specific invocation needs user approval.
     */
    default boolean requiresConfirmation(Map<String, Object> arguments) {
        return requiresConfirmation();
    }

    /**
     * Builds a clear summary shown to the user before confirming an action.
     */
    default String confirmationSummary(Map<String, Object> arguments) {
        return "Execute tool '" + getName() + "' with arguments " + arguments;
    }

    /**
     * Executes the tool after validating inputs and returns a standardized ToolResult.
     */
    ToolResult execute(Map<String, Object> arguments);

    /**
     * Converts this tool into a UI/API metadata object.
     */
    default ToolDefinition toDefinition() {
        return new ToolDefinition(
                getName(),
                getDescription(),
                getParametersDescription(),
                requiresConfirmation()
        );
    }

    /**
     * Safely extracts a trimmed String argument from the tool arguments map.
     */
    static String stringArg(Map<String, Object> arguments, String key) {
        if (arguments == null || key == null) {
            return "";
        }
        Object value = arguments.get(key);
        return value == null ? "" : String.valueOf(value).trim();
    }

    /**
     * Safely extracts an integer argument with a fallback default.
     */
    static int intArg(Map<String, Object> arguments, String key, int defaultValue) {
        if (arguments == null || key == null) {
            return defaultValue;
        }
        Object value = arguments.get(key);
        if (value instanceof Number number) {
            return number.intValue();
        }
        if (value instanceof String str && !str.isBlank()) {
            try {
                return Integer.parseInt(str.trim());
            } catch (NumberFormatException ignored) {
                return defaultValue;
            }
        }
        return defaultValue;
    }
}
