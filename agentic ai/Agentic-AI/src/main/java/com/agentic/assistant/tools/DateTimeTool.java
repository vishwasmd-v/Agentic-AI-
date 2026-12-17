package com.agentic.assistant.tools;

import com.agentic.assistant.model.ToolResult;
import org.springframework.stereotype.Component;

import java.time.DateTimeException;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.Locale;
import java.util.Map;

/**
 * Returns the current date, time, day of week, and timezone information.
 */
@Component
public class DateTimeTool implements AgentTool {

    private static final DateTimeFormatter DEFAULT_FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss z");

    @Override
    public String getName() {
        return "date_time";
    }

    @Override
    public String getDescription() {
        return "Returns the current date, time, day of week, and timezone (supports optional IANA timezone and custom format).";
    }

    @Override
    public String getParametersDescription() {
        return "{\"timezone\": \"optional IANA zone like 'UTC', 'Asia/Kolkata', 'America/New_York'\", \"format\": \"optional pattern like 'yyyy-MM-dd HH:mm:ss'\"}";
    }

    @Override
    public ToolResult execute(Map<String, Object> arguments) {
        String zoneInput = AgentTool.stringArg(arguments, "timezone");
        String formatInput = AgentTool.stringArg(arguments, "format");

        ZoneId zoneId;
        if (zoneInput.isBlank()) {
            zoneId = ZoneId.systemDefault();
        } else {
            try {
                zoneId = ZoneId.of(zoneInput);
            } catch (DateTimeException ex) {
                return ToolResult.error("Invalid timezone '" + zoneInput + "'. Use an IANA timezone such as 'UTC', 'Asia/Kolkata', or 'America/New_York'.");
            }
        }

        DateTimeFormatter formatter;
        if (formatInput.isBlank()) {
            formatter = DEFAULT_FORMATTER;
        } else {
            try {
                formatter = DateTimeFormatter.ofPattern(formatInput);
            } catch (IllegalArgumentException ex) {
                return ToolResult.error("Invalid date/time format pattern '" + formatInput + "': " + ex.getMessage());
            }
        }

        ZonedDateTime now = ZonedDateTime.now(zoneId);
        String dayOfWeek = now.getDayOfWeek().getDisplayName(TextStyle.FULL, Locale.ENGLISH);
        String formatted = now.format(formatter);

        String output = String.format(
                "Current Date & Time: %s%nDay of Week: %s%nTimezone: %s%nISO-8601: %s",
                formatted,
                dayOfWeek,
                zoneId.getId(),
                now.toOffsetDateTime()
        );
        return ToolResult.ok(output);
    }
}
