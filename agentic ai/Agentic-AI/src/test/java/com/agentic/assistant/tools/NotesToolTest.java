package com.agentic.assistant.tools;

import com.agentic.assistant.model.ToolResult;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class NotesToolTest {

    @Test
    void savesListsSearchesAndDeletesNotes() {
        NotesTool notesTool = new NotesTool();

        ToolResult saved = notesTool.execute(Map.of(
                "action", "save",
                "title", "Java Virtual Threads",
                "content", "Project Loom adds lightweight virtual threads in Java 21."
        ));
        assertTrue(saved.isSuccess());
        assertEquals(1, notesTool.getAllNotes().size());

        ToolResult listed = notesTool.execute(Map.of("action", "list"));
        assertTrue(listed.isSuccess());
        assertTrue(listed.getOutput().contains("Java Virtual Threads"));

        ToolResult searched = notesTool.execute(Map.of("action", "search", "query", "Loom"));
        assertTrue(searched.isSuccess());
        assertTrue(searched.getOutput().contains("note-1"));

        assertFalse(notesTool.requiresConfirmation(Map.of("action", "save")));
        assertTrue(notesTool.requiresConfirmation(Map.of("action", "delete", "id", "note-1")));

        ToolResult deleted = notesTool.execute(Map.of("action", "delete", "id", "note-1"));
        assertTrue(deleted.isSuccess());
        assertTrue(notesTool.getAllNotes().isEmpty());
    }

    @Test
    void validatesMissingArguments() {
        NotesTool notesTool = new NotesTool();
        assertFalse(notesTool.execute(Map.of("action", "save", "title", "OnlyTitle")).isSuccess());
        assertFalse(notesTool.execute(Map.of("action", "unknown")).isSuccess());
    }
}
