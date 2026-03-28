package com.yousefkadah.composermanager.ui.panels

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.project.Project
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBScrollPane
import com.intellij.ui.table.JBTable
import com.yousefkadah.composermanager.model.InstallOptions
import com.yousefkadah.composermanager.model.SuggestedPackage
import com.yousefkadah.composermanager.services.ComposerService
import java.awt.*
import javax.swing.*
import javax.swing.table.AbstractTableModel
import javax.swing.table.DefaultTableCellRenderer

class SuggestsPanel(
    private val project: Project,
    private val onInstalled: () -> Unit
) {

    private val composerService = project.getService(ComposerService::class.java)
    private val rootPanel = JPanel(BorderLayout(0, 8))
    private val tableModel = SuggestsTableModel()
    private val table = JBTable(tableModel)
    private val statusLabel = JBLabel(" ")

    init {
        buildUI()
    }

    private fun buildUI() {
        rootPanel.border = BorderFactory.createEmptyBorder(8, 8, 8, 8)

        // Toolbar
        val toolbar = JPanel(FlowLayout(FlowLayout.LEFT, 8, 4))

        val installBtn = JButton("Install Selected")
        installBtn.addActionListener { installSelected() }
        toolbar.add(installBtn)

        val refreshBtn = JButton("Refresh")
        refreshBtn.addActionListener { refresh() }
        toolbar.add(refreshBtn)

        rootPanel.add(toolbar, BorderLayout.NORTH)

        // Table
        table.rowHeight = 28
        table.setShowGrid(true)
        table.setDefaultRenderer(Any::class.java, SuggestsCellRenderer())
        rootPanel.add(JBScrollPane(table), BorderLayout.CENTER)
        rootPanel.add(statusLabel, BorderLayout.SOUTH)
    }

    private fun installSelected() {
        val row = table.selectedRow
        if (row < 0) return
        val pkg = tableModel.getSuggestAt(row) ?: return

        if (pkg.isInstalled) {
            statusLabel.text = "${pkg.name} is already installed"
            return
        }

        statusLabel.text = "Installing ${pkg.name}..."
        ApplicationManager.getApplication().executeOnPooledThread {
            val result = composerService.installPackage(InstallOptions(packageName = pkg.name))
            ApplicationManager.getApplication().invokeLater {
                if (result.isSuccess) {
                    statusLabel.text = "${pkg.name} installed successfully"
                    onInstalled()
                    refresh()
                } else {
                    statusLabel.text = "Failed to install ${pkg.name}"
                }
            }
        }
    }

    fun refresh() {
        ApplicationManager.getApplication().executeOnPooledThread {
            val suggests = composerService.getSuggests()
            ApplicationManager.getApplication().invokeLater {
                tableModel.setSuggests(suggests)
                statusLabel.text = "${suggests.size} suggested packages"
            }
        }
    }

    fun getContent(): JComponent = rootPanel

    private class SuggestsTableModel : AbstractTableModel() {
        private var suggests = listOf<SuggestedPackage>()
        private val columns = arrayOf("Package", "Reason", "Status")

        fun setSuggests(suggests: List<SuggestedPackage>) {
            this.suggests = suggests
            fireTableDataChanged()
        }

        fun getSuggestAt(row: Int): SuggestedPackage? = suggests.getOrNull(row)

        override fun getRowCount() = suggests.size
        override fun getColumnCount() = columns.size
        override fun getColumnName(column: Int) = columns[column]

        override fun getValueAt(rowIndex: Int, columnIndex: Int): Any {
            val pkg = suggests[rowIndex]
            return when (columnIndex) {
                0 -> pkg.name
                1 -> pkg.reason
                2 -> if (pkg.isInstalled) "Installed" else "Not Installed"
                else -> ""
            }
        }
    }

    private class SuggestsCellRenderer : DefaultTableCellRenderer() {
        override fun getTableCellRendererComponent(
            table: JTable, value: Any?, isSelected: Boolean, hasFocus: Boolean, row: Int, column: Int
        ): Component {
            val comp = super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column)
            if (!isSelected && column == 2) {
                foreground = when (value?.toString()) {
                    "Installed" -> Color(50, 170, 50)
                    else -> Color(150, 150, 150)
                }
            }
            if (column == 0) font = font.deriveFont(Font.BOLD)
            return comp
        }
    }
}
