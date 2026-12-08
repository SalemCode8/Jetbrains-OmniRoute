package dev.omniroute.jetbrains.settings

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.components.PersistentStateComponent
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.State
import com.intellij.openapi.components.Storage
import com.intellij.util.xmlb.XmlSerializerUtil

@Service
@State(name = "OmniRouteSettings", storages = [Storage("omniroute.xml")])
class OmniRouteSettings : PersistentStateComponent<OmniRouteSettings.State> {

    data class State(
        var baseUrl: String = "http://localhost:20128/v1",
        var defaultModel: String = "auto",
        var requestTimeoutSeconds: Int = 60,
        var maxAgentSteps: Int = 25,
        var commandTimeoutSeconds: Int = 120,
        var outputLimitChars: Int = 20_000,
        var autonomousMode: Boolean = true,
        var commandToolEnabled: Boolean = true,
        var autonomousWarningAccepted: Boolean = false,
    ) {
        fun toConfig(): OmniRouteConfig = OmniRouteConfig(
            baseUrl = baseUrl,
            defaultModel = defaultModel,
            requestTimeoutSeconds = requestTimeoutSeconds,
            maxAgentSteps = maxAgentSteps,
            commandTimeoutSeconds = commandTimeoutSeconds,
            outputLimitChars = outputLimitChars,
            autonomousMode = autonomousMode,
            commandToolEnabled = commandToolEnabled,
        )
    }

    private var state = State()

    override fun getState(): State = state

    override fun loadState(state: State) {
        XmlSerializerUtil.copyBean(state, this.state)
    }

    companion object {
        @JvmStatic
        fun getInstance(): OmniRouteSettings = ApplicationManager.getApplication().getService(OmniRouteSettings::class.java)
    }
}
