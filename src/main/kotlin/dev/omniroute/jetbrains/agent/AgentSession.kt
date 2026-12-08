package dev.omniroute.jetbrains.agent

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.project.Project
import dev.omniroute.jetbrains.agent.tools.DeleteFileTool
import dev.omniroute.jetbrains.agent.tools.EditFileTool
import dev.omniroute.jetbrains.agent.tools.ListFilesTool
import dev.omniroute.jetbrains.agent.tools.ProjectContextTool
import dev.omniroute.jetbrains.agent.tools.ReadFileTool
import dev.omniroute.jetbrains.agent.tools.RunCommandTool
import dev.omniroute.jetbrains.agent.tools.SearchTextTool
import dev.omniroute.jetbrains.agent.tools.WriteFileTool
import dev.omniroute.jetbrains.agent.tools.IdeFileMutations
import dev.omniroute.jetbrains.api.ChatMessage
import dev.omniroute.jetbrains.api.IdeOmniRouteClientFactory
import dev.omniroute.jetbrains.settings.OmniRouteSettings
import dev.omniroute.jetbrains.util.ProjectPathGuard
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.nio.file.Paths
import java.util.concurrent.CopyOnWriteArrayList

class AgentSession(
    private val project: Project,
    private val scope: CoroutineScope,
) {
    private val listeners = CopyOnWriteArrayList<(AgentEvent) -> Unit>()
    private val messages = mutableListOf<ChatMessage>()
    private var currentJob: Job? = null

    val journal = ChangeJournal()

    fun addListener(listener: (AgentEvent) -> Unit) {
        listeners += listener
    }

    fun removeListener(listener: (AgentEvent) -> Unit) {
        listeners -= listener
    }

    fun isRunning(): Boolean = currentJob?.isActive == true

    fun send(userText: String, model: String): Boolean {
        if (project.isDisposed) return false
        if (isRunning()) {
            emit(AgentEvent.Failed("The agent is already running. Stop it before starting another request."))
            return false
        }
        val settings = OmniRouteSettings.getInstance().state
        if (!settings.autonomousMode) {
            emit(AgentEvent.Failed("Autonomous mode is disabled in Settings | Tools | OmniRoute."))
            return false
        }

        currentJob = scope.launch(Dispatchers.Default) {
            try {
                ensureSystemMessage()
                val context = createContext(settings)
                val registry = AgentToolRegistry(
                    listOf(
                        ListFilesTool(),
                        ReadFileTool(),
                        SearchTextTool(),
                        WriteFileTool(),
                        EditFileTool(),
                        DeleteFileTool(),
                        RunCommandTool(),
                        ProjectContextTool(),
                    ),
                )
                AgentLoop(
                    api = IdeOmniRouteClientFactory.create(),
                    registry = registry,
                    context = context,
                    maxSteps = settings.maxAgentSteps,
                ).run(messages, userText, model.ifBlank { settings.defaultModel }, null, ::emit)
            } catch (cancelled: CancellationException) {
                emit(AgentEvent.Stopped)
                throw cancelled
            } catch (error: Throwable) {
                emit(AgentEvent.Failed(error.message ?: error.javaClass.simpleName))
            }
        }
        return true
    }

    fun cancel() {
        currentJob?.cancel()
    }

    fun clearConversation() {
        messages.clear()
        emit(AgentEvent.Status("Conversation cleared."))
    }

    private fun emit(event: AgentEvent) {
        listeners.forEach { listener -> listener(event) }
    }

    private fun ensureSystemMessage() {
        if (messages.firstOrNull()?.role == "system") return
        messages.add(0, ChatMessage(role = "system", content = systemPrompt()))
    }

    private fun createContext(settings: OmniRouteSettings.State): AgentContext {
        val root = Paths.get(project.basePath ?: System.getProperty("user.dir"))
        val guard = ProjectPathGuard(root)
        return AgentContext(
            project = project,
            projectRoot = guard.rootPath(),
            pathGuard = guard,
            journal = journal,
            config = settings.toConfig(),
            fileMutations = IdeFileMutations(project),
        )
    }

    private fun systemPrompt(): String {
        val root = project.basePath ?: System.getProperty("user.dir")
        val currentFile = currentFilePath()
        return """
You are OmniRoute Agent running inside a JetBrains IDE.

Project root: $root
${currentFile?.let { "Current editor file: $it" } ?: "No editor file is currently selected."}

Use the provided tools to inspect the project, make focused code changes, and run commands when useful. Work autonomously until the user's request is complete.

Rules:
- All file paths must stay inside the project root.
- Read relevant files before editing them.
- Prefer edit_file for small exact changes; use write_file only when creating a file or replacing most of it.
- Run commands only when they help implement or verify the task.
- Never print API keys, tokens, passwords, or private credentials.
- Keep final answers concise and mention changed files plus verification results.
""".trimIndent()
        }

    private fun currentFilePath(): String? = ApplicationManager.getApplication().runReadAction<String?> {
        FileEditorManager.getInstance(project).selectedTextEditor?.virtualFile?.path
    }
}
