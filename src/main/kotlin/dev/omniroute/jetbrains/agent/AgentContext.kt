package dev.omniroute.jetbrains.agent

import dev.omniroute.jetbrains.settings.OmniRouteConfig
import dev.omniroute.jetbrains.util.ProjectPathGuard
import java.nio.file.Path

class AgentContext(
    val project: Any?,
    val projectRoot: Path,
    val pathGuard: ProjectPathGuard,
    val journal: ChangeJournal,
    val config: OmniRouteConfig,
    val fileMutations: FileMutations,
)
