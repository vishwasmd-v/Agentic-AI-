(() => {
    const SESSION_KEY = "java_agentic_ai_session_id";
    let sessionId = localStorage.getItem(SESSION_KEY) || generateSessionId();
    localStorage.setItem(SESSION_KEY, sessionId);

    // DOM Elements
    const chatMessages = document.getElementById("chatMessages");
    const chatForm = document.getElementById("chatForm");
    const userInput = document.getElementById("userInput");
    const sendBtn = document.getElementById("sendBtn");
    const clearChatBtn = document.getElementById("clearChatBtn");
    const refreshNotesBtn = document.getElementById("refreshNotesBtn");

    const statusBadge = document.getElementById("statusBadge");
    const statusText = document.getElementById("statusText");
    const iterationBadge = document.getElementById("iterationBadge");
    const executionStatusDetail = document.getElementById("executionStatusDetail");

    const planStatusPill = document.getElementById("planStatusPill");
    const agentObjective = document.getElementById("agentObjective");
    const planStepsList = document.getElementById("planStepsList");

    const toolCountPill = document.getElementById("toolCountPill");
    const toolLogsList = document.getElementById("toolLogsList");

    const toolsList = document.getElementById("toolsList");
    const notesList = document.getElementById("notesList");
    const notesCount = document.getElementById("notesCount");

    function generateSessionId() {
        return "session-" + Math.random().toString(36).substring(2, 10);
    }

    // Initialize panels
    loadTools();
    loadNotes();

    // Sample prompt chips
    document.querySelectorAll(".chip").forEach((chip) => {
        chip.addEventListener("click", () => {
            userInput.value = chip.dataset.prompt;
            userInput.focus();
        });
    });

    // Tab switching for Tools & Notes
    document.querySelectorAll(".tab-btn").forEach((btn) => {
        btn.addEventListener("click", () => {
            document.querySelectorAll(".tab-btn").forEach((b) => b.classList.remove("active"));
            document.querySelectorAll(".tab-content").forEach((c) => c.classList.remove("active"));
            btn.classList.add("active");
            document.getElementById(btn.dataset.tab).classList.add("active");
        });
    });

    // Enter sends message; Shift+Enter inserts newline
    userInput.addEventListener("keydown", (event) => {
        if (event.key === "Enter" && !event.shiftKey) {
            event.preventDefault();
            chatForm.requestSubmit();
        }
    });

    chatForm.addEventListener("submit", async (event) => {
        event.preventDefault();
        const message = userInput.value.trim();
        if (!message) return;

        appendMessage("user", "You", message);
        userInput.value = "";
        setRunningState(true, "Analyzing request and planning steps...");

        try {
            const response = await fetch("/api/agent/chat", {
                method: "POST",
                headers: { "Content-Type": "application/json" },
                body: JSON.stringify({ sessionId, message })
            });

            const data = await response.json();
            if (!response.ok && !data.reply) {
                throw new Error(data.errorMessage || "Request failed with status " + response.status);
            }
            handleAgentResponse(data);
        } catch (err) {
            setStatus("error", "Error", err.message);
            appendMessage("assistant", "Agent Error", err.message, true);
        } finally {
            setRunningState(false);
        }
    });

    clearChatBtn.addEventListener("click", async () => {
        try {
            await fetch(`/api/agent/chat/${encodeURIComponent(sessionId)}`, { method: "DELETE" });
        } catch (e) {
            // Ignore network error during reset
        }
        sessionId = generateSessionId();
        localStorage.setItem(SESSION_KEY, sessionId);

        chatMessages.innerHTML = "";
        appendMessage(
            "assistant",
            "Agent Assistant",
            "Chat history and session memory cleared. Give me a new instruction when ready!"
        );
        resetInspector();
    });

    refreshNotesBtn.addEventListener("click", () => loadNotes());

    function handleAgentResponse(data) {
        updatePlanUI(data.plan, data.status);
        updateToolLogsUI(data.toolLogs || []);

        const maxIter = data.maxIterations || 6;
        const usedIter = data.iterationsUsed || 0;
        iterationBadge.textContent = `${usedIter} / ${maxIter} steps`;

        if (data.status === "AWAITING_CONFIRMATION" && data.confirmationRequest) {
            setStatus("confirm", "Confirmation Needed", "Waiting for your approval before executing an irreversible action.");
            highlightWorkflow("tools", true);
            appendConfirmationMessage(data.reply, data.confirmationRequest);
        } else if (data.status === "ERROR") {
            setStatus("error", "Error", data.errorMessage || "An error occurred during execution.");
            appendMessage("assistant", "Agent Assistant", data.reply || data.errorMessage, true);
        } else {
            const label = data.status === "MAX_ITERATIONS_REACHED" ? "Max Steps Reached" : "Completed";
            setStatus("ready", "Ready", `${label} in ${usedIter} iteration(s).`);
            highlightWorkflow("answer", false);
            appendMessage("assistant", "Agent Assistant", data.reply);
        }

        // Refresh notes panel in case NotesTool modified notes
        loadNotes();
    }

    function appendMessage(role, author, text, isError = false) {
        const wrapper = document.createElement("div");
        wrapper.className = `message message-${role}` + (isError ? " message-error" : "");

        const meta = document.createElement("div");
        meta.className = "message-meta";
        meta.textContent = author;

        const bubble = document.createElement("div");
        bubble.className = "message-bubble";
        bubble.textContent = text;

        wrapper.appendChild(meta);
        wrapper.appendChild(bubble);
        chatMessages.appendChild(wrapper);
        chatMessages.scrollTop = chatMessages.scrollHeight;
        return wrapper;
    }

    function appendConfirmationMessage(text, confirmation) {
        const wrapper = appendMessage("assistant", "Agent Safety Check", text);
        const card = document.createElement("div");
        card.className = "confirmation-card";

        const desc = document.createElement("p");
        desc.textContent = `Pending Action: ${confirmation.toolName} — ${confirmation.summary}`;

        const actions = document.createElement("div");
        actions.className = "confirmation-actions";

        const approveBtn = document.createElement("button");
        approveBtn.className = "btn btn-primary";
        approveBtn.type = "button";
        approveBtn.textContent = "Confirm & Execute";

        const cancelBtn = document.createElement("button");
        cancelBtn.className = "btn btn-danger";
        cancelBtn.type = "button";
        cancelBtn.textContent = "Cancel Action";

        approveBtn.addEventListener("click", () => submitConfirmation(confirmation.actionId, true, card));
        cancelBtn.addEventListener("click", () => submitConfirmation(confirmation.actionId, false, card));

        actions.appendChild(approveBtn);
        actions.appendChild(cancelBtn);
        card.appendChild(desc);
        card.appendChild(actions);
        wrapper.appendChild(card);
        chatMessages.scrollTop = chatMessages.scrollHeight;
    }

    async function submitConfirmation(actionId, approved, cardEl) {
        cardEl.querySelectorAll("button").forEach((b) => (b.disabled = true));
        setRunningState(true, approved ? "Executing confirmed action..." : "Cancelling action...");

        try {
            const response = await fetch("/api/agent/confirm", {
                method: "POST",
                headers: { "Content-Type": "application/json" },
                body: JSON.stringify({ sessionId, actionId, approved })
            });
            const data = await response.json();
            handleAgentResponse(data);
        } catch (err) {
            setStatus("error", "Error", err.message);
            appendMessage("assistant", "Agent Error", err.message, true);
        } finally {
            setRunningState(false);
        }
    }

    function updatePlanUI(plan, overallStatus) {
        if (!plan) {
            return;
        }
        if (plan.objective) {
            agentObjective.textContent = "Objective: " + plan.objective;
            agentObjective.classList.remove("hidden");
        }
        planStepsList.innerHTML = "";
        const steps = plan.steps || [];
        if (steps.length === 0) {
            planStepsList.innerHTML = '<li class="empty-state">Direct response (no multi-step plan needed).</li>';
        } else {
            steps.forEach((step) => {
                const li = document.createElement("li");
                li.textContent = step;
                planStepsList.appendChild(li);
            });
        }

        planStatusPill.textContent = overallStatus === "COMPLETED" ? "Done" : overallStatus;
        planStatusPill.className = "pill " + (overallStatus === "ERROR" ? "pill-danger" : "pill-success");
    }

    function updateToolLogsUI(logs) {
        toolCountPill.textContent = `${logs.length} call${logs.length === 1 ? "" : "s"}`;
        toolLogsList.innerHTML = "";

        if (logs.length === 0) {
            toolLogsList.innerHTML = '<p class="empty-state">No tools were required for this request.</p>';
            return;
        }

        logs.forEach((log) => {
            const item = document.createElement("div");
            item.className = "tool-log-item";

            const top = document.createElement("div");
            top.className = "tool-log-top";

            const name = document.createElement("span");
            name.className = "tool-name";
            name.textContent = `#${log.iteration} ${log.toolName}`;

            const badge = document.createElement("span");
            badge.className = "pill " + (log.success ? "pill-success" : "pill-danger");
            badge.textContent = log.success ? `OK (${log.durationMs}ms)` : "Failed";

            top.appendChild(name);
            top.appendChild(badge);
            item.appendChild(top);

            item.appendChild(createCodeBlock("Arguments", log.argumentsJson || "{}"));
            item.appendChild(createCodeBlock("Observed Output", log.output || ""));
            toolLogsList.appendChild(item);
        });
    }

    function createCodeBlock(labelText, content) {
        const block = document.createElement("div");
        block.className = "tool-block";

        const label = document.createElement("div");
        label.className = "tool-block-label";
        label.textContent = labelText;

        const pre = document.createElement("pre");
        pre.className = "tool-code";
        pre.textContent = content;

        block.appendChild(label);
        block.appendChild(pre);
        return block;
    }

    async function loadTools() {
        try {
            const res = await fetch("/api/agent/tools");
            const tools = await res.json();
            toolsList.innerHTML = "";
            tools.forEach((tool) => {
                const li = document.createElement("li");
                li.className = "compact-item";
                const title = document.createElement("strong");
                title.textContent = tool.name + (tool.requiresConfirmation ? " (Confirms destructive actions)" : "");
                const desc = document.createElement("span");
                desc.textContent = tool.description;
                li.appendChild(title);
                li.appendChild(desc);
                toolsList.appendChild(li);
            });
        } catch (err) {
            toolsList.innerHTML = '<li class="empty-state">Unable to load tools.</li>';
        }
    }

    async function loadNotes() {
        try {
            const res = await fetch("/api/agent/notes");
            const notes = await res.json();
            notesCount.textContent = notes.length;
            notesList.innerHTML = "";
            if (notes.length === 0) {
                notesList.innerHTML = '<li class="empty-state">No notes saved in memory yet.</li>';
                return;
            }
            notes.forEach((note) => {
                const li = document.createElement("li");
                li.className = "compact-item";
                const title = document.createElement("strong");
                title.textContent = `[${note.id}] ${note.title}`;
                const content = document.createElement("span");
                content.textContent = note.content;
                li.appendChild(title);
                li.appendChild(content);
                notesList.appendChild(li);
            });
        } catch (err) {
            notesList.innerHTML = '<li class="empty-state">Unable to load notes.</li>';
        }
    }

    function setRunningState(isRunning, detailText) {
        sendBtn.disabled = isRunning;
        userInput.disabled = isRunning;
        if (isRunning) {
            setStatus("running", "Running", detailText || "Agent loop in progress...");
            highlightWorkflow("plan", true);
        }
    }

    function setStatus(type, label, detail) {
        statusBadge.className = `status-badge status-${type}`;
        statusText.textContent = label;
        if (detail) {
            executionStatusDetail.textContent = detail;
        }
    }

    function highlightWorkflow(activeStage, isActive) {
        const stages = ["understand", "plan", "tools", "answer"];
        const idx = stages.indexOf(activeStage);
        document.querySelectorAll(".wf-step").forEach((el) => {
            el.classList.remove("active", "done");
            const elIdx = stages.indexOf(el.dataset.stage);
            if (elIdx < idx || (!isActive && elIdx <= idx)) {
                el.classList.add("done");
            } else if (isActive && elIdx === idx) {
                el.classList.add("active");
            }
        });
    }

    function resetInspector() {
        setStatus("ready", "Ready", "Waiting for user instruction.");
        iterationBadge.textContent = "0 / 6 steps";
        planStatusPill.textContent = "Idle";
        planStatusPill.className = "pill pill-muted";
        agentObjective.classList.add("hidden");
        agentObjective.textContent = "";
        planStepsList.innerHTML = '<li class="empty-state">No active plan yet. Send a message to see how the agent breaks down your task.</li>';
        toolCountPill.textContent = "0 calls";
        toolLogsList.innerHTML = '<p class="empty-state">No tools executed yet.</p>';
        document.querySelectorAll(".wf-step").forEach((el) => el.classList.remove("active", "done"));
    }
})();
