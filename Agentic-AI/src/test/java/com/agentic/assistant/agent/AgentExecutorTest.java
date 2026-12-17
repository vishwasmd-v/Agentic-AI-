package com.agentic.assistant.agent;

import com.agentic.assistant.config.AgentConfig;
import com.agentic.assistant.memory.AgentMemory;
import com.agentic.assistant.model.ChatResponse;
import com.agentic.assistant.service.GeminiClient;
import com.agentic.assistant.tools.CalculatorTool;
import com.agentic.assistant.tools.NotesTool;
import com.agentic.assistant.tools.ToolRegistry;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import java.net.http.HttpClient;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class AgentExecutorTest {

    @Test
    void executesMultiStepToolLoopAndCompletes() {
        ObjectMapper mapper = new ObjectMapper();
        AgentConfig config = new AgentConfig();
        config.getAgent().setMaxIterations(5);

        AtomicInteger turn = new AtomicInteger(0);
        GeminiClient stubGemini = new GeminiClient(HttpClient.newHttpClient(), mapper, config) {
            @Override
            public boolean isConfigured() {
                return true;
            }

            @Override
            public String generateJson(String systemInstruction, String userPrompt) {
                if (turn.getAndIncrement() == 0) {
                    return """
                            {
                              "objective": "Calculate 15 * 4",
                              "planSteps": ["Use calculator tool", "Return final answer"],
                              "thought": "Need calculator for 15 * 4",
                              "action": "TOOL_CALL",
                              "toolName": "calculator",
                              "toolArguments": {"expression": "15 * 4"}
                            }
                            """;
                }
                return """
                        {
                          "objective": "Calculate 15 * 4",
                          "planSteps": ["Use calculator tool", "Return final answer"],
                          "thought": "Calculator returned 60",
                          "action": "FINAL_ANSWER",
                          "finalAnswer": "15 * 4 equals 60."
                        }
                        """;
            }
        };

        ToolRegistry registry = new ToolRegistry(List.of(new CalculatorTool(), new NotesTool()));
        AgentPlanner planner = new AgentPlanner(stubGemini, registry, new AgentMemory(config), mapper);
        AgentExecutor executor = new AgentExecutor(planner, registry, mapper, config);

        AgentExecutor.ExecutionOutcome outcome = executor.execute("sess-1", "What is 15 * 4?");
        ChatResponse response = outcome.response();

        assertNull(outcome.pendingExecution());
        assertEquals("COMPLETED", response.getStatus());
        assertEquals("15 * 4 equals 60.", response.getReply());
        assertEquals(2, response.getIterationsUsed());
        assertEquals(1, response.getToolLogs().size());
        assertTrue(response.getToolLogs().get(0).isSuccess());
        assertTrue(response.getToolLogs().get(0).getOutput().contains("60"));
    }

    @Test
    void pausesForConfirmationOnDestructiveNotesDeleteAndResumes() {
        ObjectMapper mapper = new ObjectMapper();
        AgentConfig config = new AgentConfig();
        config.getAgent().setMaxIterations(4);

        NotesTool notesTool = new NotesTool();
        notesTool.execute(java.util.Map.of("action", "save", "title", "Temp", "content", "Delete me"));

        AtomicInteger turn = new AtomicInteger(0);
        GeminiClient stubGemini = new GeminiClient(HttpClient.newHttpClient(), mapper, config) {
            @Override
            public boolean isConfigured() {
                return true;
            }

            @Override
            public String generateJson(String systemInstruction, String userPrompt) {
                if (turn.getAndIncrement() == 0) {
                    return """
                            {
                              "objective": "Delete Temp note",
                              "planSteps": ["Delete Temp note", "Confirm deletion"],
                              "thought": "Calling notes delete",
                              "action": "TOOL_CALL",
                              "toolName": "notes",
                              "toolArguments": {"action": "delete", "title": "Temp"}
                            }
                            """;
                }
                return """
                        {
                          "objective": "Delete Temp note",
                          "planSteps": ["Delete Temp note", "Confirm deletion"],
                          "thought": "Note deleted",
                          "action": "FINAL_ANSWER",
                          "finalAnswer": "I deleted the Temp note."
                        }
                        """;
            }
        };

        ToolRegistry registry = new ToolRegistry(List.of(notesTool));
        AgentPlanner planner = new AgentPlanner(stubGemini, registry, new AgentMemory(config), mapper);
        AgentExecutor executor = new AgentExecutor(planner, registry, mapper, config);

        AgentExecutor.ExecutionOutcome paused = executor.execute("sess-2", "Delete my Temp note");
        assertEquals("AWAITING_CONFIRMATION", paused.response().getStatus());
        assertNotNull(paused.pendingExecution());
        assertEquals(1, notesTool.getAllNotes().size()); // Not deleted yet!

        AgentExecutor.ExecutionOutcome resumed = executor.resumeAfterConfirmation(paused.pendingExecution(), true);
        assertEquals("COMPLETED", resumed.response().getStatus());
        assertEquals("I deleted the Temp note.", resumed.response().getReply());
        assertTrue(notesTool.getAllNotes().isEmpty());
    }

    @Test
    void stopsAtMaxIterationsLimit() {
        ObjectMapper mapper = new ObjectMapper();
        AgentConfig config = new AgentConfig();
        config.getAgent().setMaxIterations(2);

        GeminiClient loopingGemini = new GeminiClient(HttpClient.newHttpClient(), mapper, config) {
            @Override
            public boolean isConfigured() {
                return false; // forces deterministic max-iter fallback text
            }

            @Override
            public String generateJson(String systemInstruction, String userPrompt) {
                return """
                        {
                          "objective": "Loop test",
                          "planSteps": ["Keep calculating"],
                          "thought": "Keep calling calculator",
                          "action": "TOOL_CALL",
                          "toolName": "calculator",
                          "toolArguments": {"expression": "1 + 1"}
                        }
                        """;
            }
        };

        ToolRegistry registry = new ToolRegistry(List.of(new CalculatorTool()));
        AgentPlanner planner = new AgentPlanner(loopingGemini, registry, new AgentMemory(config), mapper);
        AgentExecutor executor = new AgentExecutor(planner, registry, mapper, config);

        AgentExecutor.ExecutionOutcome outcome = executor.execute("sess-3", "Loop forever");
        assertEquals("MAX_ITERATIONS_REACHED", outcome.response().getStatus());
        assertEquals(2, outcome.response().getIterationsUsed());
        assertEquals(2, outcome.response().getToolLogs().size());
    }
}
