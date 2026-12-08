package dev.omniroute.jetbrains.settings

import com.intellij.openapi.options.Configurable
import com.intellij.openapi.options.ConfigurationException
import com.intellij.util.ui.FormBuilder
import com.intellij.util.ui.JBUI
import javax.swing.JCheckBox
import javax.swing.JComponent
import javax.swing.JPanel
import javax.swing.JPasswordField
import javax.swing.JTextField

class OmniRouteConfigurable : Configurable {
    private val settings: OmniRouteSettings
        get() = OmniRouteSettings.getInstance()

    private var baseUrlField = JTextField()
    private var apiKeyField = JPasswordField()
    private var defaultModelField = JTextField()
    private var requestTimeoutField = JTextField()
    private var maxStepsField = JTextField()
    private var commandTimeoutField = JTextField()
    private var outputLimitField = JTextField()
    private var autonomousModeCheckBox = JCheckBox("Enable autonomous project edits and commands")
    private var commandToolCheckBox = JCheckBox("Allow the agent to run shell commands")
    private var panel: JPanel? = null

    override fun getDisplayName(): String = "OmniRoute"

    override fun createComponent(): JComponent {
        val created = FormBuilder.createFormBuilder()
            .addLabeledComponent("OmniRoute base URL:", baseUrlField)
            .addLabeledComponent("API key:", apiKeyField)
            .addLabeledComponent("Default model/route:", defaultModelField)
            .addLabeledComponent("Request timeout (seconds):", requestTimeoutField)
            .addLabeledComponent("Max agent steps:", maxStepsField)
            .addLabeledComponent("Command timeout (seconds):", commandTimeoutField)
            .addLabeledComponent("Tool output limit (characters):", outputLimitField)
            .addComponent(autonomousModeCheckBox)
            .addComponent(commandToolCheckBox)
            .addComponentFillVertically(JPanel(), 0)
            .panel
        created.border = JBUI.Borders.empty(8)
        panel = created
        reset()
        return created
    }

    override fun isModified(): Boolean {
        val state = settings.state
        return baseUrlField.text != state.baseUrl ||
            String(apiKeyField.password) != (OmniRouteCredentials.getApiKey().orEmpty()) ||
            defaultModelField.text != state.defaultModel ||
            requestTimeoutField.text != state.requestTimeoutSeconds.toString() ||
            maxStepsField.text != state.maxAgentSteps.toString() ||
            commandTimeoutField.text != state.commandTimeoutSeconds.toString() ||
            outputLimitField.text != state.outputLimitChars.toString() ||
            autonomousModeCheckBox.isSelected != state.autonomousMode ||
            commandToolCheckBox.isSelected != state.commandToolEnabled
    }

    override fun apply() {
        val state = settings.state
        state.baseUrl = baseUrlField.text.trim().ifBlank { throw ConfigurationException("OmniRoute base URL is required") }
        state.defaultModel = defaultModelField.text.trim().ifBlank { "auto" }
        state.requestTimeoutSeconds = parsePositiveInt(requestTimeoutField.text, "Request timeout")
        state.maxAgentSteps = parsePositiveInt(maxStepsField.text, "Max agent steps")
        state.commandTimeoutSeconds = parsePositiveInt(commandTimeoutField.text, "Command timeout")
        state.outputLimitChars = parsePositiveInt(outputLimitField.text, "Tool output limit")
        state.autonomousMode = autonomousModeCheckBox.isSelected
        state.commandToolEnabled = commandToolCheckBox.isSelected
        OmniRouteCredentials.setApiKey(String(apiKeyField.password))
    }

    override fun reset() {
        val state = settings.state
        baseUrlField.text = state.baseUrl
        apiKeyField.text = OmniRouteCredentials.getApiKey().orEmpty()
        defaultModelField.text = state.defaultModel
        requestTimeoutField.text = state.requestTimeoutSeconds.toString()
        maxStepsField.text = state.maxAgentSteps.toString()
        commandTimeoutField.text = state.commandTimeoutSeconds.toString()
        outputLimitField.text = state.outputLimitChars.toString()
        autonomousModeCheckBox.isSelected = state.autonomousMode
        commandToolCheckBox.isSelected = state.commandToolEnabled
    }

    override fun disposeUIResources() {
        panel = null
    }

    private fun parsePositiveInt(value: String, label: String): Int {
        val parsed = value.trim().toIntOrNull() ?: throw ConfigurationException("$label must be a whole number")
        if (parsed <= 0) throw ConfigurationException("$label must be greater than zero")
        return parsed
    }
}
