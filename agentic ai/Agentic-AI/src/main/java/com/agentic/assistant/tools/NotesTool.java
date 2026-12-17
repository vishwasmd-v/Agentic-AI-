package com.agentic.assistant.tools;

import com.agentic.assistant.model.Note;
import com.agentic.assistant.model.ToolResult;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * In-memory Notes tool supporting save, list, get, search, delete, and clear operations.
 * Destructive operations (delete, clear) require explicit user confirmation before running.
 */
@Component
public class NotesTool implements AgentTool {

    private final Map<String, Note> notesStore = new ConcurrentHashMap<>();
    private final AtomicLong idSequence = new AtomicLong(1);

    @Override
    public String getName() {
        return "notes";
    }

    @Override
    public String getDescription() {
        return "Saves, lists, retrieves, searches, and deletes personal notes in memory.";
    }

    @Override
    public String getParametersDescription() {
        return "{\"action\": \"'save' | 'list' | 'get' | 'search' | 'delete' | 'clear'\", "
                + "\"title\": \"note title (for save/get/delete)\", "
                + "\"content\": \"note body (for save)\", "
                + "\"id\": \"note id like 'note-1' (optional for get/delete)\", "
                + "\"query\": \"search keyword (for search)\"}";
    }

    @Override
    public boolean requiresConfirmation() {
        return true;
    }

    @Override
    public boolean requiresConfirmation(Map<String, Object> arguments) {
        String action = AgentTool.stringArg(arguments, "action").toLowerCase(Locale.ROOT);
        return "delete".equals(action) || "clear".equals(action);
    }

    @Override
    public String confirmationSummary(Map<String, Object> arguments) {
        String action = AgentTool.stringArg(arguments, "action").toLowerCase(Locale.ROOT);
        if ("clear".equals(action)) {
            return "Permanently delete ALL (" + notesStore.size() + ") saved notes from memory.";
        }
        String id = AgentTool.stringArg(arguments, "id");
        String title = AgentTool.stringArg(arguments, "title");
        String target = !id.isBlank() ? "ID '" + id + "'" : "title '" + title + "'";
        return "Permanently delete note with " + target + ".";
    }

    @Override
    public ToolResult execute(Map<String, Object> arguments) {
        String action = AgentTool.stringArg(arguments, "action").toLowerCase(Locale.ROOT);
        if (action.isBlank()) {
            return ToolResult.error("Missing required argument 'action' (save, list, get, search, delete, clear).");
        }

        return switch (action) {
            case "save" -> saveNote(arguments);
            case "list" -> listNotes();
            case "get" -> getNote(arguments);
            case "search" -> searchNotes(arguments);
            case "delete" -> deleteNote(arguments);
            case "clear" -> clearNotes();
            default -> ToolResult.error("Unsupported notes action '" + action + "'. Use save, list, get, search, delete, or clear.");
        };
    }

    public List<Note> getAllNotes() {
        List<Note> list = new ArrayList<>(notesStore.values());
        list.sort(Comparator.comparing(Note::getCreatedAt));
        return list;
    }

    private ToolResult saveNote(Map<String, Object> arguments) {
        String title = AgentTool.stringArg(arguments, "title");
        String content = AgentTool.stringArg(arguments, "content");
        if (title.isBlank()) {
            return ToolResult.error("Saving a note requires a non-empty 'title'.");
        }
        if (content.isBlank()) {
            return ToolResult.error("Saving a note requires non-empty 'content'.");
        }
        String id = "note-" + idSequence.getAndIncrement();
        Note note = new Note(id, title, content, Instant.now());
        notesStore.put(id, note);
        return ToolResult.ok("Saved note [" + id + "] \"" + title + "\": " + content);
    }

    private ToolResult listNotes() {
        List<Note> notes = getAllNotes();
        if (notes.isEmpty()) {
            return ToolResult.ok("No notes are currently saved.");
        }
        StringBuilder sb = new StringBuilder("Saved Notes (" + notes.size() + "):\n");
        for (Note note : notes) {
            sb.append("- [").append(note.getId()).append("] ")
              .append(note.getTitle()).append(": ")
              .append(note.getContent()).append("\n");
        }
        return ToolResult.ok(sb.toString().trim());
    }

    private ToolResult getNote(Map<String, Object> arguments) {
        String id = AgentTool.stringArg(arguments, "id");
        String title = AgentTool.stringArg(arguments, "title");
        if (id.isBlank() && title.isBlank()) {
            return ToolResult.error("Retrieving a note requires 'id' or 'title'.");
        }
        Note found = findNoteByIdOrTitle(id, title);
        if (found == null) {
            return ToolResult.error("No matching note found.");
        }
        return ToolResult.ok("[" + found.getId() + "] " + found.getTitle() + "\n" + found.getContent());
    }

    private ToolResult searchNotes(Map<String, Object> arguments) {
        String query = AgentTool.stringArg(arguments, "query");
        if (query.isBlank()) {
            return ToolResult.error("Searching notes requires a non-empty 'query'.");
        }
        String needle = query.toLowerCase(Locale.ROOT);
        List<Note> matches = new ArrayList<>();
        for (Note note : getAllNotes()) {
            if (note.getTitle().toLowerCase(Locale.ROOT).contains(needle)
                    || note.getContent().toLowerCase(Locale.ROOT).contains(needle)) {
                matches.add(note);
            }
        }
        if (matches.isEmpty()) {
            return ToolResult.ok("No notes matched \"" + query + "\".");
        }
        StringBuilder sb = new StringBuilder("Matching Notes (" + matches.size() + "):\n");
        for (Note note : matches) {
            sb.append("- [").append(note.getId()).append("] ")
              .append(note.getTitle()).append(": ")
              .append(note.getContent()).append("\n");
        }
        return ToolResult.ok(sb.toString().trim());
    }

    private ToolResult deleteNote(Map<String, Object> arguments) {
        String id = AgentTool.stringArg(arguments, "id");
        String title = AgentTool.stringArg(arguments, "title");
        if (id.isBlank() && title.isBlank()) {
            return ToolResult.error("Deleting a note requires 'id' or 'title'.");
        }
        Note found = findNoteByIdOrTitle(id, title);
        if (found == null) {
            return ToolResult.error("No matching note found to delete.");
        }
        notesStore.remove(found.getId());
        return ToolResult.ok("Deleted note [" + found.getId() + "] \"" + found.getTitle() + "\".");
    }

    private ToolResult clearNotes() {
        int count = notesStore.size();
        notesStore.clear();
        return ToolResult.ok("Cleared " + count + " note(s) from memory.");
    }

    private Note findNoteByIdOrTitle(String id, String title) {
        if (!id.isBlank() && notesStore.containsKey(id)) {
            return notesStore.get(id);
        }
        if (!title.isBlank()) {
            for (Note note : notesStore.values()) {
                if (note.getTitle().equalsIgnoreCase(title)) {
                    return note;
                }
            }
        }
        return null;
    }
}
