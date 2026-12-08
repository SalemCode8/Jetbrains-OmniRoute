package dev.omniroute.jetbrains.api

import dev.omniroute.jetbrains.settings.OmniRouteCredentials
import dev.omniroute.jetbrains.settings.OmniRouteSettings

object IdeOmniRouteClientFactory {
    fun create(): OmniRouteClient {
        val state = OmniRouteSettings.getInstance().state
        return OmniRouteClient(
            config = state.toConfig(),
            apiKey = OmniRouteCredentials.getApiKey(),
        )
    }
}
