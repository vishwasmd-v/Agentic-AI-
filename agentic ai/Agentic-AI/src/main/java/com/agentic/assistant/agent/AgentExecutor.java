package com.agentic.assistant.agent;

import com.agentic.assistant.config.AgentConfig;
import com.agentic.assistant.model.AgentPlan;
import com.agentic.assistant.model.AgentStepDecision;
import com.agentic.assistant.model.ChatResponse;
import com.agentic.assistant.model.ConfirmationRequest;
import com.agentic.assistant.model.ToolExecutionLog;
import com.agentic.assistant.model.ToolResult;
import com.agentic.assistant.tools.AgentTool;
import com.agentic.assistant.tools.ToolRegistry;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Executes the bounded Agent Execution Loop:
 * Request -> Reasoning & Planning -> Tool Selection -> Safety Check -> Tool Execution -> Observation -> Final Answer.
 */
@Component
public class AgentExecutor {

    private final AgentPlanner planner;
    private final ToolRegistry toolRegistry;
    private final ObjectMapper objectMapper;
    private final int maxIterations;

    public AgentExecutor(AgentPlanner planner,
                         ToolRegistry toolRegistry,
                         ObjectMapper objectMapper,
                         AgentConfig config) {
        this.planner = planner;
        this.toolRegistry = toolRegistry;
        this.objectMapper = objectMapper;
        this.maxIterations = Math.max(1, config.getAgent().getMaxIterations());
    }

    /**
     * Runs a fresh agent execution loop for a user message.
     */
    public ExecutionOutcome execute(String sessionId, String userMessage) {
        AgentPlan plan = new AgentPlan();
        List<ToolExecutionLog> logs = new ArrayList<>();
        return runLoop(sessionId, userMessage, plan, logs, 1);
    }

    /**
     * Resumes a paused execution loop after the user approves or cancels a pending confirmation.
     */
    public ExecutionOutcome resumeAfterConfirmation(PendingExecution pending, boolean approved) {
        List<ToolExecutionLog> logs = new ArrayList<>(pending.toolLogs());
        AgentPlan plan = pending.plan();

        if (!approved) {
            logs.add(new ToolExecutionLog(
                    pending.iteration(),
                    pending.toolName(),
                    safeToJson(pending.arguments()),
                    "Action cancelled by user before execution.",
                    false,
                    0L
            ));
            plan.setStatus("CANCELLED");

            ChatResponse response = buildResponse(
                    pending.sessionId(),
                    "COMPLETED",
                    "Understood. I cancelled the pending " + pending.toolName() + " action, so nothing was modified.",
                    plan,
                    logs,
                    pending.iteration()
            );
            return new ExecutionOutcome(response, null);
        }

        Optional<AgentTool> toolOpt = toolRegistry.findTool(pending.toolName());
        if (toolOpt.isEmpty()) {
            ChatResponse error = buildErrorResponse(pending.sessionId(), plan, logs, pending.iteration(),
                    "Confirmed tool '" + pending.toolName() + "' is no longer available.");
            return new ExecutionOutcome(error, null);
        }

        ToolExecutionLog executedLog = invokeToolSafely(toolOpt.get(), pending.arguments(), pending.iteration());
        logs.add(executedLog);

        return runLoop(pending.sessionId(), pending.userMessage(), plan, logs, pending.iteration() + 1);
    }

    private ExecutionOutcome runLoop(String sessionId,
                                     String userMessage,
                                     AgentPlan plan,
                                     List<ToolExecutionLog> logs,
                                     int startIteration) {
        int iterationsUsed = Math.max(0, startIteration - 1);

        try {
            for (int iteration = startIteration; iteration <= maxIterations; iteration++) {
                iterationsUsed = iteration;

                AgentStepDecision decision = planner.decideNextStep(
                        sessionId, userMessage, plan, logs, iteration, maxIterations);
                updatePlanFromDecision(plan, decision);

                if (!decision.isToolCall()) {
                    plan.setStatus("COMPLETED");
                    ChatResponse completed = buildResponse(
                            sessionId,
                            "COMPLETED",
                            decision.getFinalAnswer(),
                            plan,
                            logs,
                            iterationsUsed
                    );
                    return new ExecutionOutcome(completed, null);
                }

                String toolName = decision.getToolName();
                Map<String, Object> args = decision.getToolArguments() != null
                        ? decision.getToolArguments()
                        : new LinkedHashMap<>();

                Optional<AgentTool> toolOpt = toolRegistry.findTool(toolName);
                if (toolOpt.isEmpty()) {
                    logs.add(new ToolExecutionLog(
                            iteration,
                            toolName != null ? toolName : "unknown",
                            safeToJson(args),
                            "Error: Unknown tool '" + toolName + "'. Please select a valid tool from the catalog.",
                            false,
                            0L
                    ));
                    continue;
                }

                AgentTool tool = toolOpt.get();
                if (tool.requiresConfirmation(args)) {
                    String actionId = UUID.randomUUID().toString();
                    String summary = tool.confirmationSummary(args);
                    ConfirmationRequest confirmation = new ConfirmationRequest(actionId, tool.getName(), summary, args);

                    plan.setStatus("AWAITING_CONFIRMATION");
                    ChatResponse awaiting = buildResponse(
                            sessionId,
                            "AWAITING_CONFIRMATION",
                            "Safety check: please confirm before I run '" + tool.getName() + "' (" + summary + ").",
                            plan,
                            logs,
                            iterationsUsed
                    );
                    awaiting.setConfirmationRequest(confirmation);

                    PendingExecution pending = new PendingExecution(
                            actionId, sessionId, userMessage, plan, logs, iteration, tool.getName(), args
                    );
                    return new ExecutionOutcome(awaiting, pending);
                }

                ToolExecutionLog log = invokeToolSafely(tool, args, iteration);
                logs.add(log);
            }

            plan.setStatus("MAX_ITERATIONS_REACHED");
            String fallbackReply = planner.synthesizeMaxIterationAnswer(userMessage, plan, logs);
            ChatResponse maxIterResponse = buildResponse(
                    sessionId,
                    "MAX_ITERATIONS_REACHED",
                    fallbackReply,
                    plan,
                    logs,
                    iterationsUsed
            );
            return new ExecutionOutcome(maxIterResponse, null);

        } catch (Exception ex) {
            plan.setStatus("ERROR");
            ChatResponse error = buildErrorResponse(sessionId, plan, logs, iterationsUsed, ex.getMessage());
            return new ExecutionOutcome(error, null);
        }
    }

    private ToolExecutionLog invokeToolSafely(AgentTool tool, Map<String, Object> args, int iteration) {
        long startNanos = System.nanoTime();
        ToolResult result;
        try {
            result = tool.execute(args);
        } catch (Exception ex) {
            result = ToolResult.error("Tool execution failed unexpectedly: " + ex.getMessage());
        }
        long durationMs = (System.nanoTime() - startNanos) / 1_000_000L;
        return new ToolExecutionLog(
                iteration,
                tool.getName(),
                safeToJson(args),
                result.getOutput(),
                result.isSuccess(),
                durationMs
        );
    }

    private void updatePlanFromDecision(AgentPlan plan, AgentStepDecision decision) {
        if (decision.getObjective() != null && !decision.getObjective().isBlank()) {
            plan.setObjective(decision.getObjective());
        }
        if (decision.getPlanSteps() != null && !decision.getPlanSteps().isEmpty()) {
            plan.setSteps(decision.getPlanSteps());
        }
        plan.setStatus("IN_PROGRESS");
    }

    private ChatResponse buildResponse(String sessionId,
                                       String status,
                                       String reply,
                                       AgentPlan plan,
                                       List<ToolExecutionLog> logs,
                                       int iterationsUsed) {
        ChatResponse response = new ChatResponse();
        response.setSessionId(sessionId);
        response.setStatus(status);
        response.setReply(reply);
        response.setPlan(plan);
        response.setToolLogs(logs);
        response.setIterationsUsed(iterationsUsed);
        response.setMaxIterations(maxIterations);
        return response;
    }

    private ChatResponse buildErrorResponse(String sessionId,
                                            AgentPlan plan,
                                            List<ToolExecutionLog> logs,
                                            int iterationsUsed,
                                            String errorMessage) {
        String safeError = (errorMessage == null || errorMessage.isBlank())
                ? "An unexpected error occurred while processing your request."
                : errorMessage;
        ChatResponse response = buildResponse(
                sessionId,
                "ERROR",
                "I encountered an issue while processing your request: " + safeError,
                plan,
                logs,
                iterationsUsed
        );
        response.setErrorMessage(safeError);
        return response;
    }

    private String safeToJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            return String.valueOf(value);
        }
    }

    /**
     * Captures the loop state when paused waiting for user confirmation.
     */
    public record PendingExecution(
            String actionId,
            String sessionId,
            String userMessage,
            AgentPlan plan,
            List<ToolExecutionLog> toolLogs,
            int iteration,
            String toolName,
            Map<String, Object> arguments
    ) {
    }

    /**
     * Result of an AgentExecutor run, containing the API response and optional pending action.
     */
    public record ExecutionOutcome(
            ChatResponse response,
            PendingExecution pendingExecution
    ) {
    }
}
