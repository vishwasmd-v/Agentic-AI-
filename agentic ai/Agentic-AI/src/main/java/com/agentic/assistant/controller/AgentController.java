package com.agentic.assistant.controller;

import com.agentic.assistant.model.ChatRequest;
import com.agentic.assistant.model.ChatResponse;
import com.agentic.assistant.model.ConfirmationDecisionRequest;
import com.agentic.assistant.model.Note;
import com.agentic.assistant.model.ToolDefinition;
import com.agentic.assistant.service.AgentService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * REST API controller exposing endpoints for chat, safety confirmations,
 * session clearing, available tools, and saved notes.
 */
@RestController
@RequestMapping("/api/agent")
public class AgentController {

    private final AgentService agentService;

    public AgentController(AgentService agentService) {
        this.agentService = agentService;
    }

    @PostMapping("/chat")
    public ResponseEntity<ChatResponse> chat(@RequestBody ChatRequest request) {
        return ResponseEntity.ok(agentService.handleChat(request));
    }

    @PostMapping("/confirm")
    public ResponseEntity<ChatResponse> confirm(@RequestBody ConfirmationDecisionRequest request) {
        return ResponseEntity.ok(agentService.handleConfirmation(request));
    }

    @DeleteMapping("/chat/{sessionId}")
    public ResponseEntity<Void> clearChat(@PathVariable String sessionId) {
        agentService.clearSession(sessionId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/tools")
    public ResponseEntity<List<ToolDefinition>> getTools() {
        return ResponseEntity.ok(agentService.getAvailableTools());
    }

    @GetMapping("/notes")
    public ResponseEntity<List<Note>> getNotes() {
        return ResponseEntity.ok(agentService.getSavedNotes());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ChatResponse> handleBadRequest(IllegalArgumentException ex) {
        ChatResponse response = new ChatResponse();
        response.setStatus("ERROR");
        response.setErrorMessage(ex.getMessage());
        response.setReply(ex.getMessage());
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ChatResponse> handleUnexpectedError(Exception ex) {
        ChatResponse response = new ChatResponse();
        response.setStatus("ERROR");
        response.setErrorMessage("Unexpected server error: " + ex.getMessage());
        response.setReply("Something went wrong on the server. Please try again.");
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(response);
    }
}
