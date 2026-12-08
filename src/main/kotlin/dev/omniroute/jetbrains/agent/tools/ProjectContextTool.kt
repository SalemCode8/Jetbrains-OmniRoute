package dev.omniroute.jetbrains.agent.tools

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.fileEditor.FileEditorManager
import dev.omniroute.jetbrains.agent.AgentContext
import dev.omniroute.jetbrains.agent.AgentTool
import dev.omniroute.jetbrains.agent.ToolResult
import dev.omniroute.jetbrains.agent.objectSchema
import kotlinx.serialization.json.JsonObject

class ProjectContextTool : AgentTool {
    override val name = "get_project_context"
    override val description = "Get the current project root, open editor file, and selected text when available."
    override val parameters: JsonObject = objectSchema(emptyMap())

    override suspend fun execute(arguments: JsonObject, context: AgentContext): ToolResult {
        val project = context.requireProject()
        val snapshot = ApplicationManager.getApplication().runReadAction<EditorSnapshot?> {
            val editor = FileEditorManager.getInstance(project).selectedTextEditor
            val file = editor?.virtualFile
            val selection = editor?.selectionModel?.selectedText
            EditorSnapshot(file?.path, selection?.take(4_000))
        }
        val content = buildString {
            append("projectRoot: ").append(context.projectRoot).append('\n')
            if (snapshot?.filePath != null) append("currentFile: ").append(snapshot.filePath).append('\n')
            if (!snapshot?.selection.isNullOrBlank()) {
                append("selection:\n").append(snapshot?.selection).append('\n')
            }
        }
        return ToolResult.success(content)
    }

    private data class EditorSnapshot(
        val filePath: String?,
        val selection: String?,
    )
}
