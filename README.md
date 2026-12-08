# OmniRoute Agent for JetBrains IDEs

OmniRoute Agent is an IntelliJ Platform plugin that connects JetBrains IDEs to a self-hosted [OmniRoute](https://github.com/cheaper-inference/OmniRoute) server. It provides a tool-window coding agent that can inspect the current project, edit files, and run shell commands autonomously.

## Features

- Streaming chat through OmniRoute's OpenAI-compatible `/v1/chat/completions` API.
- OmniRoute auto-routing by default (`model: "auto"`), with optional model/route override.
- Project-scoped tools:
  - `list_files`
  - `read_file`
  - `search_text`
  - `write_file`
  - `edit_file`
  - `delete_file`
  - `run_command`
  - `get_project_context`
- Autonomous mode with a first-run warning, activity log, and Stop button.
- API key storage in IntelliJ Password Safe.

## Safety model

Autonomous mode is powerful. File tools are restricted to the current project root and reject `..` traversal, absolute paths outside the project, and symlink escapes. Shell commands run with the IDE user's normal operating-system permissions, so review the activity log and use Stop when needed.

You can disable autonomous mode or the command tool in **Settings | Tools | OmniRoute**.

## JetBrains AI Agents (ACP)

The plugin also includes an ACP v1 agent server so OmniRoute can appear in the JetBrains AI Chat agent selector alongside other agents.

### Assisted setup

1. Configure OmniRoute in **Settings | Tools | OmniRoute**.
2. Run **Tools | Register OmniRoute ACP Agent**.
3. Confirm the config update.
4. Restart the IDE.
5. Open AI Chat and select **OmniRoute** from the agent selector.

The setup action merges `~/.jetbrains/acp.json`, creates a timestamped backup, and writes the API key from Password Safe to `~/.omniroute/acp-api-key` with owner-only permissions where supported.

### Manual setup

Add this under `agent_servers` in `~/.jetbrains/acp.json`:

```json
{
  "agent_servers": {
    "OmniRoute": {
      "command": "/path/to/java",
      "args": [
        "-cp",
        "/path/to/omniroute-jetbrains/lib/*:/path/to/omniroute-jetbrains/acp-lib/*",
        "dev.omniroute.jetbrains.acp.AcpMain"
      ],
      "env": {
        "OMNIROUTE_BASE_URL": "http://localhost:20128/v1",
        "OMNIROUTE_MODEL": "auto",
        "OMNIROUTE_API_KEY_FILE": "/home/you/.omniroute/acp-api-key"
      }
    }
  }
}
```

Use the IDE's bundled Java for `command` when possible. The plugin's `lib` directory is inside the installed plugin directory.

### ACP model selector

Air/AI Chat can show a model selector for OmniRoute. The ACP server exposes OmniRoute models as a session config option with `category: "model"`; the list comes from `/v1/models`, and the default comes from `OMNIROUTE_MODEL` or plugin settings.

### ACP thinking selector

Air/AI Chat can also show a Thinking selector. The ACP server exposes `category: "thought_level"` with values `Default`, `Low`, `Medium`, and `High`. `Default` omits `reasoning_effort`; other values are sent as `reasoning_effort` and may be clamped or rejected by the upstream provider.

### ACP MVP limits

- ACP mode writes directly to the filesystem inside the session project root.
- ACP terminal embedding is not implemented yet.
- ACP per-tool permission prompts are not used; the agent follows the autonomous mode selected for this plugin.

## Requirements

- IntelliJ-based IDE 2024.3 or newer.
- A self-hosted OmniRoute server.
- An OmniRoute API key created in the OmniRoute dashboard.

## Configuration

Open **Settings | Tools | OmniRoute** and set:

- **OmniRoute base URL**: default `http://localhost:20128/v1`
- **API key**: stored in IntelliJ Password Safe
- **Default model/route**: default `auto`
- Timeouts, max agent steps, output limits, autonomous mode, and command tool toggles

OmniRoute routing examples:

- `auto` — let OmniRoute choose.
- `auto/coding` — coding-oriented automatic route.
- `provider/model` — explicit provider model, for example `openai/gpt-5.4`.
- Named OmniRoute combo — use the combo name as the model.

## Build

```bash
./gradlew test
./gradlew verifyPlugin
./gradlew buildPlugin
```

The installable plugin ZIP is written to `build/distributions/`.

## Run a sandbox IDE

```bash
./gradlew runIde
```

Then open the **OmniRoute** tool window, configure the server/API key, and send a prompt.

## Notes

- The plugin depends only on `com.intellij.modules.platform` and avoids IDEA-only APIs.
- Existing files are edited through IntelliJ Documents where possible so editor state and undo behave normally.
- New files and external file writes are refreshed into the IDE VFS.
- Tool output and command output are capped before being sent back to OmniRoute.
