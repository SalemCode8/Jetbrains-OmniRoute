package dev.omniroute.jetbrains.ui

import com.intellij.openapi.Disposable
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.Messages
import com.intellij.util.ui.JBUI
import dev.omniroute.jetbrains.agent.AgentEvent
import dev.omniroute.jetbrains.agent.AgentSessionService
import dev.omniroute.jetbrains.agent.limitChars
import dev.omniroute.jetbrains.api.IdeOmniRouteClientFactory
import dev.omniroute.jetbrains.settings.OmniRouteSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.awt.BorderLayout
import java.awt.FlowLayout
import javax.swing.JButton
import javax.swing.JComboBox
import javax.swing.JLabel
import javax.swing.JPanel
import javax.swing.JScrollPane
import javax.swing.JSplitPane
import javax.swing.JTextArea
import javax.swing.SwingUtilities

class ChatPanel(private val project: Project) : JPanel(BorderLayout()), Disposable {
    private val session = AgentSessionService.getInstance(project).session
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val transcript = JTextArea()
    private val activityLog = JTextArea()
    private val composer = JTextArea(4, 40)
    private val modelCombo = JComboBox(arrayOf("auto"))
    private val refreshButton = JButton("Refresh models")
    private val clearButton = JButton("Clear")
    private val sendButton = JButton("Send")
    private val stopButton = JButton("Stop")
    private val statusLabel = JLabel("Ready")

    private val listener: (AgentEvent) -> Unit = { event -> onUi { handleEvent(event) } }

    init {
        transcript.isEditable = false
        transcript.lineWrap = true
        transcript.wrapStyleWord = true
        activityLog.isEditable = false
        activityLog.lineWrap = true
        activityLog.wrapStyleWord = true
        composer.lineWrap = true
        composer.wrapStyleWord = true
        modelCombo.isEditable = true
        stopButton.isEnabled = false

        val toolbar = JPanel(FlowLayout(FlowLayout.LEFT, 6, 4))
        toolbar.add(JLabel("Model/route:"))
        toolbar.add(modelCombo)
        toolbar.add(refreshButton)
        toolbar.add(clearButton)
        toolbar.add(statusLabel)

        val split = JSplitPane(
            JSplitPane.VERTICAL_SPLIT,
            JScrollPane(transcript),
            JScrollPane(activityLog),
        )
        split.resizeWeight = 0.75
        split.border = null

        val buttons = JPanel(FlowLayout(FlowLayout.RIGHT, 6, 4))
        buttons.add(sendButton)
        buttons.add(stopButton)
        val composerPanel = JPanel(BorderLayout())
        composerPanel.border = JBUI.Borders.empty(6)
        composerPanel.add(JScrollPane(composer), BorderLayout.CENTER)
        composerPanel.add(buttons, BorderLayout.EAST)

        add(toolbar, BorderLayout.NORTH)
        add(split, BorderLayout.CENTER)
        add(composerPanel, BorderLayout.SOUTH)

        sendButton.addActionListener { sendCurrentPrompt() }
        stopButton.addActionListener {
            session.cancel()
            statusLabel.text = "Stopping…"
        }
        clearButton.addActionListener {
            transcript.text = ""
            activityLog.text = ""
            session.clearConversation()
        }
        refreshButton.addActionListener { refreshModels() }

        session.addListener(listener)
        refreshModels()
    }

    override fun dispose() {
        session.removeListener(listener)
        scope.cancel()
    }

    private fun sendCurrentPrompt() {
        val prompt = composer.text.trim()
        if (prompt.isEmpty()) return
        if (!ensureAutonomousModeAccepted()) return

        val model = (modelCombo.editor.item as? String)?.trim().orEmpty().ifBlank { "auto" }
        composer.text = ""
        transcript.append("\nYou:\n$prompt\n\nAssistant:\n")
        transcript.caretPosition = transcript.document.length
        val started = session.send(prompt, model)
        if (started) {
            setRunning(true)
            statusLabel.text = "Running"
        }
    }

    private fun ensureAutonomousModeAccepted(): Boolean {
        val settings = OmniRouteSettings.getInstance()
        if (settings.state.autonomousWarningAccepted) return true
        val answer = Messages.showYesNoDialog(
            project,
            "OmniRoute Agent can edit project files and run shell commands without per-action approval.\n\n" +
                "Commands run with your IDE user's operating-system permissions. File tools are limited to the current project.\n\n" +
                "Enable autonomous mode?",
            "OmniRoute Autonomous Mode",
            "Enable",
            "Cancel",
            Messages.getWarningIcon(),
        )
        if (answer == Messages.YES) {
            settings.state.autonomousWarningAccepted = true
            return true
        }
        return false
    }

    private fun refreshModels() {
        val previous = (modelCombo.editor.item as? String)?.trim().orEmpty().ifBlank { "auto" }
        statusLabel.text = "Loading models…"
        scope.launch {
            try {
                val models = IdeOmniRouteClientFactory.create().listModels()
                onUi {
                    modelCombo.removeAllItems()
                    modelCombo.addItem("auto")
                    models.filter { it != "auto" }.forEach { modelCombo.addItem(it) }
                    modelCombo.selectedItem = previous
                    statusLabel.text = "Ready"
                }
            } catch (error: Throwable) {
                onUi {
                    statusLabel.text = "Model list unavailable"
                    appendActivity("Could not load models: ${error.message ?: error.javaClass.simpleName}")
                }
            }
        }
    }

    private fun handleEvent(event: AgentEvent) {
        when (event) {
            is AgentEvent.Status -> statusLabel.text = event.message
            is AgentEvent.AssistantDelta -> {
                transcript.append(event.text)
                transcript.caretPosition = transcript.document.length
            }
            is AgentEvent.ToolStarted -> {
                transcript.append("\n[tool] ${event.name}\n")
                appendActivity("→ ${event.name} ${event.arguments.limitChars(1_000)}")
            }
            is AgentEvent.ToolFinished -> {
                val state = if (event.ok) "ok" else "failed"
                transcript.append("[tool $state] ${event.name}\n")
                appendActivity("← ${event.name} [$state] ${event.content.limitChars(2_000)}")
            }
            is AgentEvent.Failed -> {
                transcript.append("\nError: ${event.message}\n")
                appendActivity("Error: ${event.message}")
                statusLabel.text = "Failed"
                setRunning(false)
            }
            AgentEvent.Stopped -> {
                transcript.append("\nStopped.\n")
                appendActivity("Stopped by user.")
                statusLabel.text = "Stopped"
                setRunning(false)
            }
            AgentEvent.Finished -> {
                transcript.append("\n")
                transcript.caretPosition = transcript.document.length
                statusLabel.text = "Ready"
                setRunning(false)
            }
        }
    }

    private fun setRunning(running: Boolean) {
        sendButton.isEnabled = !running
        stopButton.isEnabled = running
        refreshButton.isEnabled = !running
    }

    private fun appendActivity(text: String) {
        activityLog.append(text)
        activityLog.append("\n")
        activityLog.caretPosition = activityLog.document.length
    }

    private fun onUi(block: () -> Unit) {
        if (SwingUtilities.isEventDispatchThread()) block() else SwingUtilities.invokeLater(block)
    }
}
