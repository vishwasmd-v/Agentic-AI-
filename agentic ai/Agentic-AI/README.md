# Java-Based Agentic AI Personal Assistant

A beginner-friendly **Agentic AI Personal Assistant** built with **Java 17+**, **Spring Boot**, **Maven**, **Google Gemini API**, and a modern **HTML/CSS/JavaScript** web interface.

Unlike a static chatbot, this assistant uses an autonomous **Agent Execution Loop**:

```text
User Request -> AI Understanding -> Task Planning -> Tool Selection -> Safety Check -> Tool Execution -> Result Observation -> Final Answer
```

---

## Project Architecture

```text
src/main/java/com/agentic/assistant/
├── PersonalAssistantApplication.java   # Spring Boot entry point
├── config/
│   ├── AgentConfig.java                # Configuration properties (Gemini, loop limits, search keys)
│   └── AppConfig.java                  # Shared HttpClient & configuration bean wiring
├── controller/
│   └── AgentController.java            # REST API endpoints (/api/agent/*)
├── service/
│   ├── AgentService.java               # Session orchestration, validation, confirmation handling
│   └── GeminiClient.java               # Google Gemini REST API client (x-goog-api-key header)
├── agent/
│   ├── AgentPlanner.java               # Prompt builder & JSON decision parser (objective, plan, tool/answer)
│   └── AgentExecutor.java              # Bounded reasoning-acting loop + confirmation pause/resume
├── tools/
│   ├── AgentTool.java                  # Common tool interface + argument validation helpers
│   ├── ToolRegistry.java               # Auto-discovers tools and formats them for Gemini & UI
│   ├── CalculatorTool.java             # Safe pure-Java recursive-descent math evaluator
│   ├── DateTimeTool.java               # Current date, time, day of week, and timezone support
│   ├── WebSearchTool.java              # Live web search (Tavily / Serper / Wikipedia + DuckDuckGo fallback)
│   ├── SummarizerTool.java             # Text summarization via Gemini (with extractive Java fallback)
│   └── NotesTool.java                  # In-memory notes (save, list, get, search, delete, clear)
├── memory/
│   └── AgentMemory.java                # Per-session sliding-window conversation memory
└── model/
    ├── AgentPlan.java                  # Objective + steps + status
    ├── AgentStepDecision.java          # Structured JSON decision from Gemini
    ├── ChatRequest.java                # Incoming user chat payload
    ├── ChatResponse.java               # Final reply, plan, tool logs, and confirmation prompt
    ├── ConfirmationDecisionRequest.java
    ├── ConfirmationRequest.java
    ├── MemoryMessage.java
    ├── Note.java
    ├── ToolDefinition.java
    ├── ToolExecutionLog.java
    └── ToolResult.java

src/main/resources/
├── application.properties              # Environment variable bindings & defaults
└── static/
    ├── index.html                      # Two-column chat & live inspector UI
    ├── styles.css                      # Modern dark theme layout
    └── app.js                          # Frontend REST client & execution inspector
```

---

## Prerequisites

- **Java 17 or later** (tested on JDK 25)
- **Maven Wrapper** included (`mvnw.cmd` on Windows, `./mvnw` on macOS/Linux — no global Maven installation required)
- **Google Gemini API Key** from [Google AI Studio](https://aistudio.google.com/)

---

## Environment Variables

Keep all API keys in environment variables (never hardcode them in source files):

| Variable | Required | Default | Description |
| --- | --- | --- | --- |
| `GEMINI_API_KEY` | **Yes** | *(empty)* | Your Google Gemini API key |
| `GEMINI_MODEL` | No | `gemini-3-flash-preview` | Gemini model ID |
| `TAVILY_API_KEY` | No | *(empty)* | Optional Tavily Search API key |
| `SERPER_API_KEY` | No | *(empty)* | Optional Serper Google Search API key |

> If neither `TAVILY_API_KEY` nor `SERPER_API_KEY` is set, `WebSearchTool` automatically uses the free **DuckDuckGo Instant Answer + Wikipedia Search APIs**.

---

## Running the Application

### 1. Terminal (Windows PowerShell)

```powershell
$env:GEMINI_API_KEY="your-gemini-api-key-here"
.\mvnw.cmd spring-boot:run
```

### 2. Terminal (macOS / Linux / Git Bash)

```bash
export GEMINI_API_KEY="your-gemini-api-key-here"
./mvnw spring-boot:run
```

Then open your browser to: **http://localhost:8080**

### 3. Running Tests

```powershell
.\mvnw.cmd test
```

---

## Running in IntelliJ IDEA or VS Code

### IntelliJ IDEA
1. Open the project folder (`pom.xml` is detected automatically as a Maven project).
2. Wait for Maven dependencies to sync.
3. Open `PersonalAssistantApplication.java`.
4. Click **Run** > **Edit Configurations...**, select `PersonalAssistantApplication`, and add `GEMINI_API_KEY=your-gemini-api-key-here` under **Environment variables**.
5. Click **Run** and open **http://localhost:8080**.

### VS Code
1. Install the **Extension Pack for Java** (`vscjava.vscode-java-pack`).
2. Open the project folder in VS Code.
3. Open a PowerShell terminal in VS Code, set `$env:GEMINI_API_KEY="your-gemini-api-key-here"`, and run `.\mvnw.cmd spring-boot:run` (or configure `env` in `.vscode/launch.json` for `PersonalAssistantApplication`).
4. Open **http://localhost:8080**.

---

## Safety & Reliability Features

- **No arbitrary code execution:** `CalculatorTool` uses a safe recursive-descent parser instead of `ScriptEngine` or runtime evaluation.
- **Argument validation:** Every tool validates inputs and returns structured errors back to the agent loop so the agent can recover cleanly.
- **Iteration cap:** `agent.max-iterations` (default `6`) prevents infinite tool loops.
- **Human-in-the-loop confirmation:** Destructive actions (`notes` with `action: "delete"` or `"clear"`) pause the loop and display a **Confirm & Execute / Cancel Action** card in the chat UI before modifying state.
- **Session memory & reset:** `AgentMemory` remembers recent turns per session (`agent.memory.max-messages=20`) and clears cleanly via the **Clear Chat** button.
