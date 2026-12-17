package com.agentic.assistant.memory;

import com.agentic.assistant.config.AgentConfig;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AgentMemoryTest {

    @Test
    void enforcesWindowLimitAndClearsSession() {
        AgentConfig config = new AgentConfig();
        config.getAgent().setMaxMemoryMessages(3);
        AgentMemory memory = new AgentMemory(config);

        memory.addMessage("s1", "user", "First");
        memory.addMessage("s1", "assistant", "Second");
        memory.addMessage("s1", "user", "Third");
        memory.addMessage("s1", "assistant", "Fourth");

        assertEquals(3, memory.getHistory("s1").size());
        String formatted = memory.formatHistoryForPrompt("s1");
        assertFalse(formatted.contains("First"));
        assertTrue(formatted.contains("Fourth"));

        memory.clearSession("s1");
        assertTrue(memory.getHistory("s1").isEmpty());
    }
}
