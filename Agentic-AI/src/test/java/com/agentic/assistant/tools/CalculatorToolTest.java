package com.agentic.assistant.tools;

import com.agentic.assistant.model.ToolResult;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class CalculatorToolTest {

    private final CalculatorTool calculator = new CalculatorTool();

    @Test
    void evaluatesArithmeticAndPrecedence() {
        ToolResult result = calculator.execute(Map.of("expression", "2 + 3 * 4 - (10 / 2)"));
        assertTrue(result.isSuccess());
        assertTrue(result.getOutput().endsWith("= 9"));
    }

    @Test
    void evaluatesFunctionsAndConstants() {
        ToolResult result = calculator.execute(Map.of("expression", "sqrt(144) + round(pi)"));
        assertTrue(result.isSuccess());
        assertTrue(result.getOutput().endsWith("= 15"));
    }

    @Test
    void rejectsDivisionByZeroAndInvalidExpressions() {
        ToolResult divZero = calculator.execute(Map.of("expression", "10 / 0"));
        assertFalse(divZero.isSuccess());

        ToolResult codeInjection = calculator.execute(Map.of("expression", "Runtime.getRuntime()"));
        assertFalse(codeInjection.isSuccess());

        ToolResult empty = calculator.execute(Map.of("expression", "   "));
        assertFalse(empty.isSuccess());
    }
}
