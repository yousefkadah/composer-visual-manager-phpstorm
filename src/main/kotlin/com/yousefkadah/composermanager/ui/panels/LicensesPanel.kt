package com.yousefkadah.composermanager.ui.panels

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.project.Project
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBScrollPane
import com.intellij.ui.table.JBTable
import com.yousefkadah.composermanager.model.LicenseEntry
import com.yousefkadah.composermanager.services.ComposerService
import java.awt.*
import javax.swing.*
import javax.swing.table.AbstractTableModel
import javax.swing.table.DefaultTableCellRenderer

class LicensesPanel(private val project: Project) {

    private val composerService = project.getService(ComposerService::class.java)
    private val rootPanel = JPanel(BorderLayout(0, 8))
    private val tableModel = LicenseTableModel()
    private val table = JBTable(tableModel)
    private val statusLabel = JBLabel(" ")

    init {
        buildUI()
    }

    private fun buildUI() {
        rootPanel.border = BorderFactory.createEmptyBorder(8, 8, 8, 8)

        // Toolbar
        val toolbar = JPanel(FlowLayout(FlowLayout.LEFT, 8, 4))
        val refreshBtn = JButton("Refresh Licenses")
        refreshBtn.addActionListener { refresh() }
        toolbar.add(refreshBtn)
        rootPanel.add(toolbar, BorderLayout.NORTH)

        // Table
        table.rowHeight = 24
        table.setShowGrid(true)
        table.setDefaultRenderer(Any::class.java, LicenseCellRenderer())
        rootPanel.add(JBScrollPane(table), BorderLayout.CENTER)
        rootPanel.add(statusLabel, BorderLayout.SOUTH)
    }

    fun refresh() {
        statusLabel.text = "Loading licenses..."
        ApplicationManager.getApplication().executeOnPooledThread {
            val licenses = composerService.getLicenses()
            ApplicationManager.getApplication().invokeLater {
                tableModel.setLicenses(licenses)
                val restrictive = licenses.count { it.isRestrictive }
                statusLabel.text = "${licenses.size} packages | $restrictive with restrictive licenses"
            }
        }
    }

    fun getContent(): JComponent = rootPanel

    private class LicenseTableModel : AbstractTableModel() {
        private var licenses = listOf<LicenseEntry>()
        private val columns = arrayOf("Package", "License", "Restrictive")

        fun setLicenses(licenses: List<LicenseEntry>) {
            this.licenses = licenses
            fireTableDataChanged()
        }

        override fun getRowCount() = licenses.size
        override fun getColumnCount() = columns.size
        override fun getColumnName(column: Int) = columns[column]

        override fun getValueAt(rowIndex: Int, columnIndex: Int): Any {
            val entry = licenses[rowIndex]
            return when (columnIndex) {
                0 -> entry.packageName
                1 -> entry.license.joinToString(", ")
                2 -> if (entry.isRestrictive) "WARNING" else "OK"
                else -> ""
            }
        }
    }

    private class LicenseCellRenderer : DefaultTableCellRenderer() {
        override fun getTableCellRendererComponent(
            table: JTable, value: Any?, isSelected: Boolean, hasFocus: Boolean, row: Int, column: Int
        ): Component {
            val comp = super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column)
            if (!isSelected && column == 2) {
                val text = value?.toString() ?: ""
                foreground = when (text) {
                    "WARNING" -> Color(220, 50, 50)
                    "OK" -> Color(50, 170, 50)
                    else -> table.foreground
                }
                font = if (text == "WARNING") font.deriveFont(Font.BOLD) else font
            }
            return comp
        }
    }
}
