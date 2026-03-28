package com.yousefkadah.composermanager.ui.panels

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.project.Project
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBScrollPane
import com.yousefkadah.composermanager.model.HealthCheck
import com.yousefkadah.composermanager.model.HealthStatus
import com.yousefkadah.composermanager.services.ComposerService
import java.awt.*
import javax.swing.*

class HealthPanel(private val project: Project) {

    private val composerService = project.getService(ComposerService::class.java)
    private val rootPanel = JPanel(BorderLayout(0, 8))
    private val outputArea = JTextArea()
    private val statusLabel = JBLabel(" ")
    private val validateStatusLabel = JBLabel("Not checked")
    private val diagnoseStatusLabel = JBLabel("Not checked")

    init {
        buildUI()
    }

    private fun buildUI() {
        rootPanel.border = BorderFactory.createEmptyBorder(8, 8, 8, 8)

        // Actions panel
        val actionsPanel = JPanel()
        actionsPanel.layout = BoxLayout(actionsPanel, BoxLayout.Y_AXIS)

        // Validate section
        val validatePanel = JPanel(FlowLayout(FlowLayout.LEFT, 8, 4))
        val validateBtn = JButton("Run Validate")
        validateBtn.addActionListener { runValidate() }
        validatePanel.add(validateBtn)
        validatePanel.add(JBLabel("Status:"))
        validatePanel.add(validateStatusLabel)
        actionsPanel.add(validatePanel)

        // Diagnose section
        val diagnosePanel = JPanel(FlowLayout(FlowLayout.LEFT, 8, 4))
        val diagnoseBtn = JButton("Run Diagnose")
        diagnoseBtn.addActionListener { runDiagnose() }
        diagnosePanel.add(diagnoseBtn)
        diagnosePanel.add(JBLabel("Status:"))
        diagnosePanel.add(diagnoseStatusLabel)
        actionsPanel.add(diagnosePanel)

        rootPanel.add(actionsPanel, BorderLayout.NORTH)

        // Output area
        val outputPanel = JPanel(BorderLayout())
        outputPanel.border = BorderFactory.createTitledBorder("Results")
        outputArea.isEditable = false
        outputArea.font = Font(Font.MONOSPACED, Font.PLAIN, 12)
        outputArea.lineWrap = true
        outputArea.wrapStyleWord = true
        outputPanel.add(JBScrollPane(outputArea), BorderLayout.CENTER)

        rootPanel.add(outputPanel, BorderLayout.CENTER)
        rootPanel.add(statusLabel, BorderLayout.SOUTH)
    }

    private fun runValidate() {
        validateStatusLabel.text = "Running..."
        outputArea.text = ""
        statusLabel.text = "Running composer validate..."

        ApplicationManager.getApplication().executeOnPooledThread {
            val result = composerService.validate()
            ApplicationManager.getApplication().invokeLater {
                displayResult(result)
                validateStatusLabel.text = statusText(result.status)
                validateStatusLabel.foreground = statusColor(result.status)
            }
        }
    }

    private fun runDiagnose() {
        diagnoseStatusLabel.text = "Running..."
        outputArea.text = ""
        statusLabel.text = "Running composer diagnose..."

        ApplicationManager.getApplication().executeOnPooledThread {
            val result = composerService.diagnose()
            ApplicationManager.getApplication().invokeLater {
                displayResult(result)
                diagnoseStatusLabel.text = statusText(result.status)
                diagnoseStatusLabel.foreground = statusColor(result.status)
            }
        }
    }

    private fun displayResult(check: HealthCheck) {
        outputArea.text = check.messages.joinToString("\n")
        statusLabel.text = "${check.type.label}: ${check.status.label}"
    }

    private fun statusText(status: HealthStatus): String {
        return when (status) {
            HealthStatus.OK -> "OK"
            HealthStatus.WARNING -> "Warning"
            HealthStatus.ERROR -> "Error"
        }
    }

    private fun statusColor(status: HealthStatus): Color {
        return when (status) {
            HealthStatus.OK -> Color(50, 170, 50)
            HealthStatus.WARNING -> Color(200, 170, 0)
            HealthStatus.ERROR -> Color(220, 50, 50)
        }
    }

    fun getContent(): JComponent = rootPanel
}
