package com.agentic.assistant.agent;

import com.agentic.assistant.memory.AgentMemory;
import com.agentic.assistant.model.AgentPlan;
import com.agentic.assistant.model.AgentStepDecision;
import com.agentic.assistant.model.ToolExecutionLog;
import com.agentic.assistant.service.GeminiClient;
import com.agentic.assistant.tools.ToolRegistry;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.util.List;

/**
 * Uses Gemini to analyze the user's request, break multi-step goals into a plan,
 * and decide at each iteration whether to call a tool or produce a final answer.
 */
@Component
public class AgentPlanner {

    private static final String SYSTEM_INSTRUCTION = """
            You are a careful, autonomous Java Agentic AI Personal Assistant.
            Your job is to understand the user's request, identify the objective, break complex tasks
            into clear steps, select and invoke the right tools one at a time, observe each tool's output,
            and deliver an accurate final answer.

            Rules:
            1. Always respond with valid JSON matching the requested schema.
            2. Only select tools from the Provided Tools list using their exact names and argument names.
            3. Never invent or hallucinate tool outputs. If a tool fails, adjust your arguments or explain the failure honestly.
            4. Never output executable code for the host to run.
            5. When you have enough information to answer the user completely, set "action" to "FINAL_ANSWER" and provide "finalAnswer".
            6. Keep "planSteps" concise (1 to 5 steps) and preserve the overall plan across iterations.
            """;

    private final GeminiClient geminiClient;
    private final ToolRegistry toolRegistry;
    private final AgentMemory agentMemory;
    private final ObjectMapper objectMapper;

    public AgentPlanner(GeminiClient geminiClient,
                        ToolRegistry toolRegistry,
                        AgentMemory agentMemory,
                        ObjectMapper objectMapper) {
        this.geminiClient = geminiClient;
        this.toolRegistry = toolRegistry;
        this.agentMemory = agentMemory;
        this.objectMapper = objectMapper;
    }

    /**
     * Asks Gemini to plan or decide the next action in the agent execution loop.
     */
    public AgentStepDecision decideNextStep(String sessionId,
                                            String userMessage,
                                            AgentPlan currentPlan,
                                            List<ToolExecutionLog> toolLogs,
                                            int currentIteration,
                                            int maxIterations) {
        String prompt = buildReasoningPrompt(sessionId, userMessage, currentPlan, toolLogs, currentIteration, maxIterations);
        String rawJson = geminiClient.generateJson(SYSTEM_INSTRUCTION, prompt);
        return parseDecision(rawJson);
    }

    /**
     * Produces a final summary answer when the iteration limit is reached before FINAL_ANSWER.
     */
    public String synthesizeMaxIterationAnswer(String userMessage,
                                               AgentPlan currentPlan,
                                               List<ToolExecutionLog> toolLogs) {
        if (geminiClient.isConfigured()) {
            try {
                String prompt = String.format(
                        "The user asked: %s%n%nExecution reached the maximum step limit.%nTool observations collected:%n%s%n%nProvide the best possible final answer based strictly on these observations, and mention any unfinished steps.",
                        userMessage, formatToolLogs(toolLogs));
                return geminiClient.generateText(
                        "You summarize completed agent work clearly and honestly without inventing missing results.",
                        prompt);
            } catch (Exception ignored) {
                // Fall back to deterministic summary below
            }
        }
        if (toolLogs == null || toolLogs.isEmpty()) {
            return "I reached the maximum number of reasoning steps before completing your request. Please try rephrasing or breaking it into a smaller question.";
        }
        ToolExecutionLog last = toolLogs.get(toolLogs.size() - 1);
        return "I reached the maximum step limit (" + toolLogs.size() + " tool call(s)). Latest result from "
                + last.getToolName() + ":\n" + last.getOutput();
    }

    private String buildReasoningPrompt(String sessionId,
                                        String userMessage,
                                        AgentPlan currentPlan,
                                        List<ToolExecutionLog> toolLogs,
                                        int currentIteration,
                                        int maxIterations) {
        StringBuilder sb = new StringBuilder();
        sb.append("### Available Tools\n")
          .append(toolRegistry.formatToolsForPrompt()).append("\n\n");

        sb.append("### Conversation History\n")
          .append(agentMemory.formatHistoryForPrompt(sessionId)).append("\n\n");

        sb.append("### Current User Request\n")
          .append(userMessage).append("\n\n");

        if (currentPlan != null && currentPlan.getObjective() != null) {
            sb.append("### Existing Plan\n")
              .append("Objective: ").append(currentPlan.getObjective()).append("\n")
              .append("Steps: ").append(currentPlan.getSteps()).append("\n\n");
        }

        sb.append("### Tool Observations So Far (Iteration ")
          .append(currentIteration).append(" of ").append(maxIterations).append(")\n")
          .append(formatToolLogs(toolLogs)).append("\n\n");

        sb.append("""
                ### Required JSON Output Schema
                {
                  "objective": "short statement of user's goal",
                  "planSteps": ["Step 1", "Step 2"],
                  "thought": "your reasoning for this iteration",
                  "action": "TOOL_CALL or FINAL_ANSWER",
                  "toolName": "tool name if TOOL_CALL else null",
                  "toolArguments": {"argName": "value"},
                  "finalAnswer": "final response if FINAL_ANSWER else null"
                }
                """);
        return sb.toString();
    }

    private String formatToolLogs(List<ToolExecutionLog> toolLogs) {
        if (toolLogs == null || toolLogs.isEmpty()) {
            return "None yet.";
        }
        StringBuilder sb = new StringBuilder();
        for (ToolExecutionLog log : toolLogs) {
            sb.append("- Iteration #").append(log.getIteration())
              .append(" | Tool: ").append(log.getToolName())
              .append(" | Success: ").append(log.isSuccess()).append("\n")
              .append("  Args: ").append(log.getArgumentsJson()).append("\n")
              .append("  Output: ").append(log.getOutput()).append("\n");
        }
        return sb.toString().trim();
    }

    private AgentStepDecision parseDecision(String rawResponse) {
        String cleaned = stripMarkdownFences(rawResponse);
        try {
            AgentStepDecision decision = objectMapper.readValue(cleaned, AgentStepDecision.class);
            normalizeDecision(decision);
            return decision;
        } catch (Exception ex) {
            // Try extracting JSON object bounds if Gemini added surrounding prose
            int start = cleaned.indexOf('{');
            int end = cleaned.lastIndexOf('}');
            if (start >= 0 && end > start) {
                try {
                    AgentStepDecision decision = objectMapper.readValue(cleaned.substring(start, end + 1), AgentStepDecision.class);
                    normalizeDecision(decision);
                    return decision;
                } catch (Exception ignored) {
                    // Fall through to structured error
                }
            }
            throw new GeminiClient.GeminiApiException("Could not parse Gemini decision JSON: " + ex.getMessage(), ex);
        }
    }

    private void normalizeDecision(AgentStepDecision decision) {
        if (decision.getAction() == null || decision.getAction().isBlank()) {
            if (decision.getToolName() != null && !decision.getToolName().isBlank()) {
                decision.setAction("TOOL_CALL");
            } else {
                decision.setAction("FINAL_ANSWER");
            }
        }
        if ("FINAL_ANSWER".equalsIgnoreCase(decision.getAction())
                && (decision.getFinalAnswer() == null || decision.getFinalAnswer().isBlank())) {
            decision.setFinalAnswer(decision.getThought() != null ? decision.getThought() : "Done.");
        }
    }

    private String stripMarkdownFences(String text) {
        String trimmed = text == null ? "" : text.trim();
        if (trimmed.startsWith("```")) {
            trimmed = trimmed.replaceFirst("^```(?:json)?\\s*", "");
            trimmed = trimmed.replaceFirst("\\s*```$", "");
        }
        return trimmed.trim();
    }
}
