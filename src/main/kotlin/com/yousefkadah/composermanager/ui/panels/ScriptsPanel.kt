package com.yousefkadah.composermanager.ui.panels

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.Messages
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBList
import com.intellij.ui.components.JBScrollPane
import com.yousefkadah.composermanager.model.ComposerScript
import com.yousefkadah.composermanager.model.ScriptSuggestion
import com.yousefkadah.composermanager.services.ComposerService
import java.awt.*
import javax.swing.*

class ScriptsPanel(private val project: Project) {

    private val composerService = project.getService(ComposerService::class.java)
    private val rootPanel = JPanel(BorderLayout(0, 8))
    private val scriptsModel = DefaultListModel<ComposerScript>()
    private val scriptsList = JBList(scriptsModel)
    private val statusLabel = JBLabel(" ")
    private val outputArea = JTextArea()

    init {
        buildUI()
    }

    private fun buildUI() {
        rootPanel.border = BorderFactory.createEmptyBorder(8, 8, 8, 8)

        // Toolbar
        val toolbar = JPanel(FlowLayout(FlowLayout.LEFT, 8, 4))
        val addBtn = JButton("Add Script")
        addBtn.addActionListener { addScript() }
        toolbar.add(addBtn)

        val runBtn = JButton("Run Selected")
        runBtn.addActionListener { runSelected() }
        toolbar.add(runBtn)

        val editBtn = JButton("Edit")
        editBtn.addActionListener { editSelected() }
        toolbar.add(editBtn)

        val deleteBtn = JButton("Delete")
        deleteBtn.addActionListener { deleteSelected() }
        toolbar.add(deleteBtn)

        val refreshBtn = JButton("Refresh")
        refreshBtn.addActionListener { refresh() }
        toolbar.add(refreshBtn)

        rootPanel.add(toolbar, BorderLayout.NORTH)

        // Split pane: scripts list + output
        val splitPane = JSplitPane(JSplitPane.VERTICAL_SPLIT)

        // Scripts list
        scriptsList.cellRenderer = ScriptCellRenderer()
        scriptsList.selectionMode = ListSelectionModel.SINGLE_SELECTION
        splitPane.topComponent = JBScrollPane(scriptsList)

        // Output area
        val outputPanel = JPanel(BorderLayout())
        outputPanel.border = BorderFactory.createTitledBorder("Output")
        outputArea.isEditable = false
        outputArea.font = Font(Font.MONOSPACED, Font.PLAIN, 12)
        outputPanel.add(JBScrollPane(outputArea), BorderLayout.CENTER)
        splitPane.bottomComponent = outputPanel
        splitPane.dividerLocation = 250

        // Main content with suggestions
        val mainContent = JPanel(BorderLayout(0, 8))
        mainContent.add(splitPane, BorderLayout.CENTER)

        // Quick setup suggestions
        val suggestionsPanel = buildSuggestionsPanel()
        mainContent.add(suggestionsPanel, BorderLayout.SOUTH)

        rootPanel.add(mainContent, BorderLayout.CENTER)
        rootPanel.add(statusLabel, BorderLayout.SOUTH)
    }

    private fun buildSuggestionsPanel(): JPanel {
        val panel = JPanel()
        panel.layout = BoxLayout(panel, BoxLayout.Y_AXIS)
        panel.border = BorderFactory.createTitledBorder("Quick Tool Setup")

        val suggestions = composerService.getScriptSuggestions()
        val buttonsPanel = JPanel(FlowLayout(FlowLayout.LEFT, 4, 4))

        for (suggestion in suggestions) {
            val btn = JButton(suggestion.toolName)
            btn.toolTipText = "${suggestion.description} (${suggestion.packageName})"
            btn.addActionListener { installSuggestion(suggestion) }
            buttonsPanel.add(btn)
        }

        panel.add(buttonsPanel)
        return panel
    }

    private fun installSuggestion(suggestion: ScriptSuggestion) {
        val confirmed = Messages.showYesNoDialog(
            project,
            "This will install ${suggestion.packageName} and add the following scripts:\n${
                suggestion.scripts.entries.joinToString("\n") { "  ${it.key}: ${it.value}" }
            }\n\nProceed?",
            "Setup ${suggestion.toolName}",
            Messages.getQuestionIcon()
        )

        if (confirmed != Messages.YES) return

        statusLabel.text = "Installing ${suggestion.toolName}..."
        ApplicationManager.getApplication().executeOnPooledThread {
            val installResult = composerService.installPackage(
                com.yousefkadah.composermanager.model.InstallOptions(
                    packageName = suggestion.packageName,
                    isDev = true
                )
            )

            if (installResult.isSuccess) {
                for ((name, command) in suggestion.scripts) {
                    composerService.addScript(name, command)
                }
                ApplicationManager.getApplication().invokeLater {
                    statusLabel.text = "${suggestion.toolName} installed successfully"
                    refresh()
                }
            } else {
                ApplicationManager.getApplication().invokeLater {
                    statusLabel.text = "Failed to install ${suggestion.toolName}"
                }
            }
        }
    }

    private fun addScript() {
        val name = Messages.showInputDialog(project, "Script name:", "Add Script", null) ?: return
        val command = Messages.showInputDialog(project, "Command:", "Add Script: $name", null) ?: return

        if (composerService.addScript(name, command)) {
            statusLabel.text = "Script '$name' added"
            refresh()
        } else {
            statusLabel.text = "Failed to add script"
        }
    }

    private fun runSelected() {
        val script = scriptsList.selectedValue ?: return
        statusLabel.text = "Running '${script.name}'..."
        outputArea.text = ""

        ApplicationManager.getApplication().executeOnPooledThread {
            val result = composerService.runScript(script.name)
            ApplicationManager.getApplication().invokeLater {
                outputArea.text = result.output
                statusLabel.text = if (result.isSuccess) "Script completed" else "Script failed (exit: ${result.exitCode})"
            }
        }
    }

    private fun editSelected() {
        val script = scriptsList.selectedValue ?: return
        val newCommand = Messages.showInputDialog(
            project, "Edit command:", "Edit Script: ${script.name}", null, script.command, null
        ) ?: return

        if (composerService.editScript(script.name, newCommand)) {
            statusLabel.text = "Script '${script.name}' updated"
            refresh()
        }
    }

    private fun deleteSelected() {
        val script = scriptsList.selectedValue ?: return
        val confirmed = Messages.showYesNoDialog(
            project, "Delete script '${script.name}'?", "Delete Script", Messages.getWarningIcon()
        )
        if (confirmed == Messages.YES) {
            if (composerService.removeScript(script.name)) {
                statusLabel.text = "Script '${script.name}' deleted"
                refresh()
            }
        }
    }

    fun refresh() {
        ApplicationManager.getApplication().executeOnPooledThread {
            val scripts = composerService.getScripts()
            ApplicationManager.getApplication().invokeLater {
                scriptsModel.clear()
                scripts.forEach { scriptsModel.addElement(it) }
                statusLabel.text = "${scripts.size} scripts"
            }
        }
    }

    fun getContent(): JComponent = rootPanel

    private class ScriptCellRenderer : DefaultListCellRenderer() {
        override fun getListCellRendererComponent(
            list: JList<*>, value: Any?, index: Int, isSelected: Boolean, cellHasFocus: Boolean
        ): Component {
            super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus)
            if (value is ComposerScript) {
                val eventTag = if (value.isEvent) " [event]" else ""
                text = "<html><b>${value.name}</b>$eventTag<br/><font color='gray'>${value.command}</font></html>"
                border = BorderFactory.createEmptyBorder(4, 4, 4, 4)
            }
            return this
        }
    }
}
