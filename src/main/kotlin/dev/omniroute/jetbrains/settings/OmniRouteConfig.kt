package dev.omniroute.jetbrains.settings

data class OmniRouteConfig(
    val baseUrl: String = "http://localhost:20128/v1",
    val defaultModel: String = "auto",
    val requestTimeoutSeconds: Int = 60,
    val maxAgentSteps: Int = 25,
    val commandTimeoutSeconds: Int = 120,
    val outputLimitChars: Int = 20_000,
    val autonomousMode: Boolean = true,
    val commandToolEnabled: Boolean = true,
)
