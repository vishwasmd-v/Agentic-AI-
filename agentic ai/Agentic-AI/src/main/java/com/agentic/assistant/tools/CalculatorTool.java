package com.agentic.assistant.tools;

import com.agentic.assistant.model.ToolResult;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;
import java.util.Map;

/**
 * Safely evaluates mathematical expressions using a pure-Java recursive-descent parser.
 * Never executes Java or JavaScript code dynamically.
 */
@Component
public class CalculatorTool implements AgentTool {

    private static final int MAX_EXPRESSION_LENGTH = 200;

    @Override
    public String getName() {
        return "calculator";
    }

    @Override
    public String getDescription() {
        return "Performs safe mathematical calculations (+, -, *, /, %, ^, parentheses, sqrt, abs, sin, cos, tan, log, ln, round, floor, ceil, pi, e).";
    }

    @Override
    public String getParametersDescription() {
        return "{\"expression\": \"mathematical expression, e.g. '(142.50 * 0.18) + 142.50' or 'sqrt(144) + 25'\"}";
    }

    @Override
    public ToolResult execute(Map<String, Object> arguments) {
        String expression = AgentTool.stringArg(arguments, "expression");
        if (expression.isBlank()) {
            return ToolResult.error("Missing required argument 'expression'.");
        }
        if (expression.length() > MAX_EXPRESSION_LENGTH) {
            return ToolResult.error("Expression is too long (max " + MAX_EXPRESSION_LENGTH + " characters).");
        }

        // Normalize common multiplication/percentage forms safely
        String sanitized = expression
                .replace("×", "*")
                .replace("÷", "/")
                .replace("−", "-")
                .replaceAll("\\s+", "");

        try {
            double result = new ExpressionParser(sanitized).parse();
            if (Double.isNaN(result) || Double.isInfinite(result)) {
                return ToolResult.error("Calculation produced an undefined or infinite number.");
            }
            return ToolResult.ok(expression + " = " + formatResult(result));
        } catch (IllegalArgumentException ex) {
            return ToolResult.error("Invalid math expression: " + ex.getMessage());
        }
    }

    private String formatResult(double value) {
        if (Math.abs(value - Math.rint(value)) < 1e-10 && Math.abs(value) < 1e15) {
            return Long.toString(Math.round(value));
        }
        BigDecimal bd = BigDecimal.valueOf(value)
                .setScale(8, RoundingMode.HALF_UP)
                .stripTrailingZeros();
        return bd.toPlainString();
    }

    /**
     * Recursive-descent arithmetic parser:
     * expression = term (('+' | '-') term)*
     * term       = power (('*' | '/' | '%') power)*
     * power      = unary ('^' power)?
     * unary      = ('+' | '-') unary | primary
     * primary    = number | '(' expression ')' | function '(' expression ')' | constant
     */
    private static final class ExpressionParser {
        private final String input;
        private int pos = -1;
        private int ch;

        ExpressionParser(String input) {
            this.input = input;
        }

        double parse() {
            nextChar();
            double value = parseExpression();
            if (pos < input.length()) {
                throw new IllegalArgumentException("Unexpected character '" + (char) ch + "' at position " + pos);
            }
            return value;
        }

        private void nextChar() {
            ch = (++pos < input.length()) ? input.charAt(pos) : -1;
        }

        private boolean eat(int charToEat) {
            if (ch == charToEat) {
                nextChar();
                return true;
            }
            return false;
        }

        private double parseExpression() {
            double value = parseTerm();
            while (true) {
                if (eat('+')) {
                    value += parseTerm();
                } else if (eat('-')) {
                    value -= parseTerm();
                } else {
                    return value;
                }
            }
        }

        private double parseTerm() {
            double value = parsePower();
            while (true) {
                if (eat('*')) {
                    value *= parsePower();
                } else if (eat('/')) {
                    double divisor = parsePower();
                    if (divisor == 0.0) {
                        throw new IllegalArgumentException("Division by zero is not allowed.");
                    }
                    value /= divisor;
                } else if (eat('%')) {
                    double divisor = parsePower();
                    if (divisor == 0.0) {
                        throw new IllegalArgumentException("Modulo by zero is not allowed.");
                    }
                    value %= divisor;
                } else {
                    return value;
                }
            }
        }

        private double parsePower() {
            double base = parseUnary();
            if (eat('^')) {
                double exponent = parsePower();
                return Math.pow(base, exponent);
            }
            return base;
        }

        private double parseUnary() {
            if (eat('+')) {
                return parseUnary();
            }
            if (eat('-')) {
                return -parseUnary();
            }
            return parsePrimary();
        }

        private double parsePrimary() {
            if (eat('(')) {
                double value = parseExpression();
                if (!eat(')')) {
                    throw new IllegalArgumentException("Missing closing parenthesis ')'.");
                }
                return value;
            }

            if ((ch >= '0' && ch <= '9') || ch == '.') {
                int startPos = pos;
                while ((ch >= '0' && ch <= '9') || ch == '.') {
                    nextChar();
                }
                String numStr = input.substring(startPos, pos);
                try {
                    return Double.parseDouble(numStr);
                } catch (NumberFormatException e) {
                    throw new IllegalArgumentException("Invalid number '" + numStr + "'.");
                }
            }

            if ((ch >= 'a' && ch <= 'z') || (ch >= 'A' && ch <= 'Z')) {
                int startPos = pos;
                while ((ch >= 'a' && ch <= 'z') || (ch >= 'A' && ch <= 'Z')) {
                    nextChar();
                }
                String ident = input.substring(startPos, pos).toLowerCase(Locale.ROOT);
                if ("pi".equals(ident)) {
                    return Math.PI;
                }
                if ("e".equals(ident)) {
                    return Math.E;
                }
                if (!eat('(')) {
                    throw new IllegalArgumentException("Unknown identifier '" + ident + "' or missing '(' for function.");
                }
                double arg = parseExpression();
                if (!eat(')')) {
                    throw new IllegalArgumentException("Missing closing ')' after function '" + ident + "'.");
                }
                return applyFunction(ident, arg);
            }

            throw new IllegalArgumentException("Unexpected token near position " + Math.max(0, pos));
        }

        private double applyFunction(String name, double arg) {
            return switch (name) {
                case "sqrt" -> {
                    if (arg < 0) {
                        throw new IllegalArgumentException("Cannot take sqrt of a negative number.");
                    }
                    yield Math.sqrt(arg);
                }
                case "abs" -> Math.abs(arg);
                case "sin" -> Math.sin(arg);
                case "cos" -> Math.cos(arg);
                case "tan" -> Math.tan(arg);
                case "log" -> {
                    if (arg <= 0) {
                        throw new IllegalArgumentException("log() requires a positive number.");
                    }
                    yield Math.log10(arg);
                }
                case "ln" -> {
                    if (arg <= 0) {
                        throw new IllegalArgumentException("ln() requires a positive number.");
                    }
                    yield Math.log(arg);
                }
                case "round" -> Math.round(arg);
                case "floor" -> Math.floor(arg);
                case "ceil" -> Math.ceil(arg);
                default -> throw new IllegalArgumentException("Unsupported math function: '" + name + "'.");
            };
        }
    }
}
