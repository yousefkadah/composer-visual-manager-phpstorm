package com.yousefkadah.composermanager.ui.panels

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.ComboBox
import com.intellij.openapi.ui.Messages
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBScrollPane
import com.intellij.ui.table.JBTable
import com.yousefkadah.composermanager.model.ComposerRepository
import com.yousefkadah.composermanager.services.ComposerService
import java.awt.*
import javax.swing.*
import javax.swing.table.AbstractTableModel

class RepositoriesPanel(private val project: Project) {

    private val composerService = project.getService(ComposerService::class.java)
    private val rootPanel = JPanel(BorderLayout(0, 8))
    private val tableModel = RepositoryTableModel()
    private val table = JBTable(tableModel)
    private val statusLabel = JBLabel(" ")

    init {
        buildUI()
    }

    private fun buildUI() {
        rootPanel.border = BorderFactory.createEmptyBorder(8, 8, 8, 8)

        // Toolbar
        val toolbar = JPanel(FlowLayout(FlowLayout.LEFT, 8, 4))

        val addBtn = JButton("Add Repository")
        addBtn.addActionListener { addRepository() }
        toolbar.add(addBtn)

        val removeBtn = JButton("Remove Selected")
        removeBtn.addActionListener { removeSelected() }
        toolbar.add(removeBtn)

        val refreshBtn = JButton("Refresh")
        refreshBtn.addActionListener { refresh() }
        toolbar.add(refreshBtn)

        rootPanel.add(toolbar, BorderLayout.NORTH)

        // Table
        table.rowHeight = 24
        table.setShowGrid(true)
        rootPanel.add(JBScrollPane(table), BorderLayout.CENTER)
        rootPanel.add(statusLabel, BorderLayout.SOUTH)
    }

    private fun addRepository() {
        val types = arrayOf("vcs", "composer", "path", "artifact", "package")
        val type = Messages.showEditableChooseDialog(
            "Repository type:", "Add Repository", null, types, "vcs", null
        ) ?: return

        val url = Messages.showInputDialog(
            project, "Repository URL:", "Add Repository", null
        ) ?: return

        if (composerService.addRepository(type, url)) {
            statusLabel.text = "Repository added"
            refresh()
        } else {
            statusLabel.text = "Failed to add repository"
        }
    }

    private fun removeSelected() {
        val row = table.selectedRow
        if (row < 0) return
        val url = tableModel.getRepositoryAt(row)?.url ?: return

        val confirmed = Messages.showYesNoDialog(
            project, "Remove repository '$url'?", "Remove Repository", Messages.getWarningIcon()
        )
        if (confirmed == Messages.YES) {
            if (composerService.removeRepository(url)) {
                statusLabel.text = "Repository removed"
                refresh()
            }
        }
    }

    fun refresh() {
        ApplicationManager.getApplication().executeOnPooledThread {
            val repos = composerService.getRepositories()
            ApplicationManager.getApplication().invokeLater {
                tableModel.setRepositories(repos)
                statusLabel.text = "${repos.size} repositories"
            }
        }
    }

    fun getContent(): JComponent = rootPanel

    private class RepositoryTableModel : AbstractTableModel() {
        private var repositories = listOf<ComposerRepository>()
        private val columns = arrayOf("Type", "URL")

        fun setRepositories(repos: List<ComposerRepository>) {
            repositories = repos
            fireTableDataChanged()
        }

        fun getRepositoryAt(row: Int): ComposerRepository? = repositories.getOrNull(row)

        override fun getRowCount() = repositories.size
        override fun getColumnCount() = columns.size
        override fun getColumnName(column: Int) = columns[column]

        override fun getValueAt(rowIndex: Int, columnIndex: Int): Any {
            val repo = repositories[rowIndex]
            return when (columnIndex) {
                0 -> repo.type
                1 -> repo.url
                else -> ""
            }
        }
    }
}
