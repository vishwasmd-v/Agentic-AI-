package com.agentic.assistant.tools;

import com.agentic.assistant.model.ToolDefinition;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Central registry that discovers all AgentTool Spring beans, provides lookup by name,
 * and formats tool specifications for both the REST API and Gemini prompts.
 */
@Component
public class ToolRegistry {

    private final Map<String, AgentTool> toolsByName;

    public ToolRegistry(List<AgentTool> tools) {
        Map<String, AgentTool> map = new LinkedHashMap<>();
        for (AgentTool tool : tools) {
            map.put(tool.getName().toLowerCase(Locale.ROOT), tool);
        }
        this.toolsByName = Collections.unmodifiableMap(map);
    }

    public Optional<AgentTool> findTool(String name) {
        if (name == null || name.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(toolsByName.get(name.trim().toLowerCase(Locale.ROOT)));
    }

    public List<ToolDefinition> getAllDefinitions() {
        List<ToolDefinition> definitions = new ArrayList<>();
        for (AgentTool tool : toolsByName.values()) {
            definitions.add(tool.toDefinition());
        }
        return definitions;
    }

    /**
     * Formats every registered tool into a structured prompt catalog for Gemini.
     */
    public String formatToolsForPrompt() {
        StringBuilder sb = new StringBuilder();
        for (AgentTool tool : toolsByName.values()) {
            sb.append("- Name: ").append(tool.getName()).append("\n")
              .append("  Description: ").append(tool.getDescription()).append("\n")
              .append("  Arguments: ").append(tool.getParametersDescription()).append("\n");
        }
        return sb.toString().trim();
    }
}
