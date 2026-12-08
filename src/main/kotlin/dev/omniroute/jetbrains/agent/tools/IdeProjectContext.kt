package dev.omniroute.jetbrains.agent.tools

import com.intellij.openapi.project.Project
import dev.omniroute.jetbrains.agent.AgentContext

fun AgentContext.requireProject(): Project = project as? Project ?: error("This tool requires an IntelliJ project context")
