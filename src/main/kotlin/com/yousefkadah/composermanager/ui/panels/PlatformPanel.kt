package com.yousefkadah.composermanager.ui.panels

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.Messages
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBScrollPane
import com.intellij.ui.table.JBTable
import com.yousefkadah.composermanager.model.PlatformRequirement
import com.yousefkadah.composermanager.model.PlatformStatus
import com.yousefkadah.composermanager.services.ComposerService
import java.awt.*
import javax.swing.*
import javax.swing.table.AbstractTableModel
import javax.swing.table.DefaultTableCellRenderer

class PlatformPanel(private val project: Project) {

    private val composerService = project.getService(ComposerService::class.java)
    private val rootPanel = JPanel(BorderLayout(0, 8))
    private val tableModel = PlatformTableModel()
    private val table = JBTable(tableModel)
    private val statusLabel = JBLabel(" ")

    companion object {
        val COMMON_EXTENSIONS = listOf(
            "ext-mbstring", "ext-json", "ext-openssl", "ext-pdo",
            "ext-curl", "ext-gd", "ext-xml", "ext-zip", "ext-intl", "ext-redis"
        )
    }

    init {
        buildUI()
    }

    private fun buildUI() {
        rootPanel.border = BorderFactory.createEmptyBorder(8, 8, 8, 8)

        // Toolbar
        val toolbar = JPanel(FlowLayout(FlowLayout.LEFT, 8, 4))

        val addBtn = JButton("Add Requirement")
        addBtn.addActionListener { addRequirement() }
        toolbar.add(addBtn)

        val removeBtn = JButton("Remove Selected")
        removeBtn.addActionListener { removeSelected() }
        toolbar.add(removeBtn)

        val checkBtn = JButton("Check Requirements")
        checkBtn.addActionListener { checkRequirements() }
        toolbar.add(checkBtn)

        val refreshBtn = JButton("Refresh")
        refreshBtn.addActionListener { refresh() }
        toolbar.add(refreshBtn)

        rootPanel.add(toolbar, BorderLayout.NORTH)

        // Table
        table.rowHeight = 24
        table.setShowGrid(true)
        table.setDefaultRenderer(Any::class.java, PlatformCellRenderer())

        val mainContent = JPanel(BorderLayout(0, 8))
        mainContent.add(JBScrollPane(table), BorderLayout.CENTER)

        // Quick add extensions
        val quickPanel = JPanel()
        quickPanel.layout = BoxLayout(quickPanel, BoxLayout.Y_AXIS)
        quickPanel.border = BorderFactory.createTitledBorder("Quick Add Common Extensions")

        val extensionsPanel = JPanel(FlowLayout(FlowLayout.LEFT, 4, 4))
        for (ext in COMMON_EXTENSIONS) {
            val btn = JButton(ext.removePrefix("ext-"))
            btn.addActionListener { quickAddExtension(ext) }
            extensionsPanel.add(btn)
        }
        quickPanel.add(extensionsPanel)
        mainContent.add(quickPanel, BorderLayout.SOUTH)

        rootPanel.add(mainContent, BorderLayout.CENTER)
        rootPanel.add(statusLabel, BorderLayout.SOUTH)
    }

    private fun addRequirement() {
        val name = Messages.showInputDialog(
            project, "Requirement name (e.g., php, ext-mbstring):", "Add Platform Requirement", null
        ) ?: return

        val constraint = Messages.showInputDialog(
            project, "Version constraint (e.g., ^8.1, *):", "Add Platform Requirement", null
        ) ?: return

        if (composerService.addPlatformRequirement(name, constraint)) {
            statusLabel.text = "Requirement '$name' added"
            refresh()
        }
    }

    private fun removeSelected() {
        val row = table.selectedRow
        if (row < 0) return
        val name = tableModel.getRequirementAt(row)?.name ?: return

        if (composerService.removePlatformRequirement(name)) {
            statusLabel.text = "Requirement '$name' removed"
            refresh()
        }
    }

    private fun quickAddExtension(ext: String) {
        if (composerService.addPlatformRequirement(ext, "*")) {
            statusLabel.text = "'$ext' added"
            refresh()
        }
    }

    private fun checkRequirements() {
        statusLabel.text = "Checking platform requirements..."
        ApplicationManager.getApplication().executeOnPooledThread {
            val requirements = composerService.checkPlatformRequirements()
            ApplicationManager.getApplication().invokeLater {
                tableModel.setRequirements(requirements)
                val issues = requirements.count { it.status != PlatformStatus.OK }
                statusLabel.text = "${requirements.size} requirements | $issues issues"
            }
        }
    }

    fun refresh() {
        ApplicationManager.getApplication().executeOnPooledThread {
            val requirements = composerService.getPlatformRequirements()
            ApplicationManager.getApplication().invokeLater {
                tableModel.setRequirements(requirements)
                statusLabel.text = "${requirements.size} platform requirements"
            }
        }
    }

    fun getContent(): JComponent = rootPanel

    private class PlatformTableModel : AbstractTableModel() {
        private var requirements = listOf<PlatformRequirement>()
        private val columns = arrayOf("Name", "Constraint", "Status", "Current Version")

        fun setRequirements(requirements: List<PlatformRequirement>) {
            this.requirements = requirements
            fireTableDataChanged()
        }

        fun getRequirementAt(row: Int): PlatformRequirement? {
            return requirements.getOrNull(row)
        }

        override fun getRowCount() = requirements.size
        override fun getColumnCount() = columns.size
        override fun getColumnName(column: Int) = columns[column]

        override fun getValueAt(rowIndex: Int, columnIndex: Int): Any {
            val req = requirements[rowIndex]
            return when (columnIndex) {
                0 -> req.name
                1 -> req.constraint
                2 -> req.status.label
                3 -> req.currentVersion
                else -> ""
            }
        }
    }

    private class PlatformCellRenderer : DefaultTableCellRenderer() {
        override fun getTableCellRendererComponent(
            table: JTable, value: Any?, isSelected: Boolean, hasFocus: Boolean, row: Int, column: Int
        ): Component {
            val comp = super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column)
            if (!isSelected && column == 2) {
                foreground = when (value?.toString()) {
                    "ok" -> Color(50, 170, 50)
                    "missing" -> Color(220, 50, 50)
                    "mismatch" -> Color(200, 170, 0)
                    else -> table.foreground
                }
            }
            return comp
        }
    }
}
