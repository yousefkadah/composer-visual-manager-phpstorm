package com.yousefkadah.composermanager.ui.panels

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.ComboBox
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBScrollPane
import com.yousefkadah.composermanager.model.FrameworkCommand
import com.yousefkadah.composermanager.model.FrameworkInfo
import com.yousefkadah.composermanager.services.ComposerService
import java.awt.*
import javax.swing.*

class FrameworkPanel(private val project: Project) {

    private val composerService = project.getService(ComposerService::class.java)
    private val rootPanel = JPanel(BorderLayout(0, 8))
    private val frameworkLabel = JBLabel("Detecting framework...")
    private val quickActionsPanel = JPanel(FlowLayout(FlowLayout.LEFT, 4, 4))
    private val commandsPanel = JPanel()
    private val outputArea = JTextArea()
    private val categoryFilter = ComboBox(arrayOf("All"))
    private val statusLabel = JBLabel(" ")

    private var frameworkInfo: FrameworkInfo? = null

    init {
        buildUI()
    }

    private fun buildUI() {
        rootPanel.border = BorderFactory.createEmptyBorder(8, 8, 8, 8)

        // Header
        val headerPanel = JPanel(BorderLayout())
        frameworkLabel.font = frameworkLabel.font.deriveFont(Font.BOLD, 16f)
        headerPanel.add(frameworkLabel, BorderLayout.WEST)

        val refreshBtn = JButton("Refresh")
        refreshBtn.addActionListener { refresh() }
        headerPanel.add(refreshBtn, BorderLayout.EAST)
        rootPanel.add(headerPanel, BorderLayout.NORTH)

        // Content
        val contentPanel = JPanel()
        contentPanel.layout = BoxLayout(contentPanel, BoxLayout.Y_AXIS)

        // Quick actions
        val quickPanel = JPanel(BorderLayout())
        quickPanel.border = BorderFactory.createTitledBorder("Quick Actions")
        quickPanel.add(quickActionsPanel, BorderLayout.CENTER)
        contentPanel.add(quickPanel)

        // Commands filter
        val filterPanel = JPanel(FlowLayout(FlowLayout.LEFT))
        filterPanel.add(JBLabel("Category:"))
        categoryFilter.addActionListener { filterCommands() }
        filterPanel.add(categoryFilter)
        contentPanel.add(filterPanel)

        // Commands
        commandsPanel.layout = BoxLayout(commandsPanel, BoxLayout.Y_AXIS)
        val commandsScroll = JBScrollPane(commandsPanel)
        commandsScroll.preferredSize = Dimension(0, 200)
        contentPanel.add(commandsScroll)

        // Output
        val outputPanel = JPanel(BorderLayout())
        outputPanel.border = BorderFactory.createTitledBorder("Command Output")
        outputArea.isEditable = false
        outputArea.font = Font(Font.MONOSPACED, Font.PLAIN, 12)
        outputArea.lineWrap = true
        outputPanel.add(JBScrollPane(outputArea), BorderLayout.CENTER)
        outputPanel.preferredSize = Dimension(0, 150)
        contentPanel.add(outputPanel)

        val scrollPane = JBScrollPane(contentPanel)
        rootPanel.add(scrollPane, BorderLayout.CENTER)
        rootPanel.add(statusLabel, BorderLayout.SOUTH)
    }

    fun refresh() {
        frameworkLabel.text = "Detecting framework..."
        ApplicationManager.getApplication().executeOnPooledThread {
            val info = composerService.detectFramework()
            ApplicationManager.getApplication().invokeLater {
                frameworkInfo = info
                if (info != null) {
                    frameworkLabel.text = "${info.name} ${info.version}"
                    buildQuickActions(info)
                    buildCategories(info)
                    filterCommands()
                    statusLabel.text = "${info.commands.size} commands available"
                } else {
                    frameworkLabel.text = "No framework detected"
                    quickActionsPanel.removeAll()
                    commandsPanel.removeAll()
                    statusLabel.text = "No PHP framework found in dependencies"
                }
            }
        }
    }

    private fun buildQuickActions(info: FrameworkInfo) {
        quickActionsPanel.removeAll()
        for (action in info.quickActions) {
            val btn = JButton(action.name)
            btn.toolTipText = action.command
            btn.addActionListener { runCommand(action) }
            quickActionsPanel.add(btn)
        }
        quickActionsPanel.revalidate()
    }

    private fun buildCategories(info: FrameworkInfo) {
        categoryFilter.removeAllItems()
        categoryFilter.addItem("All")
        val categories = info.commands.map { it.category }.distinct().sorted()
        categories.forEach { categoryFilter.addItem(it) }
    }

    private fun filterCommands() {
        val info = frameworkInfo ?: return
        val category = categoryFilter.selectedItem as? String ?: "All"

        commandsPanel.removeAll()

        val filtered = if (category == "All") info.commands else info.commands.filter { it.category == category }

        for (cmd in filtered) {
            val cmdPanel = JPanel(FlowLayout(FlowLayout.LEFT, 8, 2))
            val runBtn = JButton(cmd.name)
            runBtn.toolTipText = cmd.description
            runBtn.addActionListener { runCommand(cmd) }
            cmdPanel.add(runBtn)
            cmdPanel.add(JBLabel("<html><font color='gray'>${cmd.description}</font></html>"))
            commandsPanel.add(cmdPanel)
        }

        commandsPanel.revalidate()
        commandsPanel.repaint()
    }

    private fun runCommand(command: FrameworkCommand) {
        statusLabel.text = "Running: ${command.command}"
        outputArea.text = ""

        ApplicationManager.getApplication().executeOnPooledThread {
            val result = composerService.runFrameworkCommand(command.command)
            ApplicationManager.getApplication().invokeLater {
                outputArea.text = result.output
                statusLabel.text = if (result.isSuccess) "Command completed" else "Command failed (exit: ${result.exitCode})"
            }
        }
    }

    fun getContent(): JComponent = rootPanel
}
