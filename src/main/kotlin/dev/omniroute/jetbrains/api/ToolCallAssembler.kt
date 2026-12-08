package dev.omniroute.jetbrains.api

class ToolCallAssembler {
    private val builders = linkedMapOf<Int, Builder>()

    fun add(delta: ChunkToolCall) {
        val builder = builders.getOrPut(delta.index) { Builder() }
        if (!delta.id.isNullOrBlank()) builder.id = delta.id
        if (!delta.type.isNullOrBlank()) builder.type = delta.type
        delta.function?.name?.let { builder.name = it }
        delta.function?.arguments?.let { builder.arguments.append(it) }
    }

    fun build(): List<ToolCall> = builders.entries
        .sortedBy { it.key }
        .mapNotNull { (index, builder) ->
            val name = builder.name ?: return@mapNotNull null
            val id = builder.id ?: "call_$index"
            ToolCall(
                id = id,
                type = builder.type ?: "function",
                function = FunctionCall(name = name, arguments = builder.arguments.toString()),
            )
        }

    private class Builder {
        var id: String? = null
        var type: String? = null
        var name: String? = null
        val arguments: StringBuilder = StringBuilder()
    }
}
