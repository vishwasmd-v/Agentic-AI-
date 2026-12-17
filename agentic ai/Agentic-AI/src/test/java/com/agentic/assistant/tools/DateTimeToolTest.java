package com.agentic.assistant.tools;

import com.agentic.assistant.model.ToolResult;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class DateTimeToolTest {

    private final DateTimeTool dateTimeTool = new DateTimeTool();

    @Test
    void returnsCurrentDateTimeForValidZone() {
        ToolResult result = dateTimeTool.execute(Map.of("timezone", "UTC"));
        assertTrue(result.isSuccess());
        assertTrue(result.getOutput().contains("Timezone: UTC"));
        assertTrue(result.getOutput().contains("ISO-8601:"));
    }

    @Test
    void rejectsInvalidTimezoneAndFormat() {
        ToolResult badZone = dateTimeTool.execute(Map.of("timezone", "Invalid/Zone"));
        assertFalse(badZone.isSuccess());

        ToolResult badFormat = dateTimeTool.execute(Map.of("format", "invalid-pattern-%%%"));
        assertFalse(badFormat.isSuccess());
    }
}
