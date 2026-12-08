package dev.omniroute.jetbrains.agent

data class ToolResult(
    val ok: Boolean,
    val content: String,
) {
    companion object {
        fun success(content: String): ToolResult = ToolResult(true, content)
        fun failure(content: String): ToolResult = ToolResult(false, content)
    }
}
