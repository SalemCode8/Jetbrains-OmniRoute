package dev.omniroute.jetbrains.agent

import com.intellij.openapi.Disposable
import com.intellij.openapi.components.Service
import com.intellij.openapi.project.Project
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

@Service(Service.Level.PROJECT)
class AgentSessionService(private val project: Project) : Disposable {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val session: AgentSession = AgentSession(project, scope)

    override fun dispose() {
        scope.cancel()
    }

    companion object {
        @JvmStatic
        fun getInstance(project: Project): AgentSessionService = project.getService(AgentSessionService::class.java)
    }
}
