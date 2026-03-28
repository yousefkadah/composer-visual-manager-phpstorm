package com.yousefkadah.composermanager.ui.panels

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.ComboBox
import com.intellij.openapi.ui.Messages
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBScrollPane
import com.intellij.ui.table.JBTable
import com.yousefkadah.composermanager.model.AutoloadConfig
import com.yousefkadah.composermanager.model.AutoloadEntry
import com.yousefkadah.composermanager.model.AutoloadType
import com.yousefkadah.composermanager.services.ComposerService
import java.awt.*
import javax.swing.*
import javax.swing.table.AbstractTableModel

class AutoloadPanel(private val project: Project) {

    private val composerService = project.getService(ComposerService::class.java)
    private val rootPanel = JPanel(BorderLayout(0, 8))
    private val tableModel = AutoloadTableModel()
    private val table = JBTable(tableModel)
    private val statusLabel = JBLabel(" ")
    private var config: AutoloadConfig? = null

    init {
        buildUI()
    }

    private fun buildUI() {
        rootPanel.border = BorderFactory.createEmptyBorder(8, 8, 8, 8)

        // Toolbar
        val toolbar = JPanel(FlowLayout(FlowLayout.LEFT, 8, 4))

        val addBtn = JButton("Add Entry")
        addBtn.addActionListener { addEntry() }
        toolbar.add(addBtn)

        val removeBtn = JButton("Remove Selected")
        removeBtn.addActionListener { removeSelected() }
        toolbar.add(removeBtn)

        toolbar.add(Box.createHorizontalStrut(16))

        // Dump autoload buttons
        val dumpBtn = JButton("Dump Autoload")
        dumpBtn.addActionListener { dumpAutoload(false, false, false) }
        toolbar.add(dumpBtn)

        val dumpOptBtn = JButton("Dump (Optimized)")
        dumpOptBtn.addActionListener { dumpAutoload(true, false, false) }
        toolbar.add(dumpOptBtn)

        val dumpAuthBtn = JButton("Dump (Authoritative)")
        dumpAuthBtn.addActionListener { dumpAutoload(false, true, false) }
        toolbar.add(dumpAuthBtn)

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

    private fun addEntry() {
        val typeOptions = arrayOf("psr-4", "psr-0", "classmap", "files")
        val type = Messages.showEditableChooseDialog(
            "Select autoload type:", "Add Autoload Entry", null, typeOptions, "psr-4", null
        ) ?: return

        val autoloadType = AutoloadType.entries.find { it.label == type } ?: return

        val namespace = if (autoloadType in listOf(AutoloadType.PSR4, AutoloadType.PSR0)) {
            Messages.showInputDialog(project, "Namespace (e.g., App\\\\):", "Add Autoload Entry", null) ?: return
        } else ""

        val path = Messages.showInputDialog(project, "Path (e.g., src/):", "Add Autoload Entry", null) ?: return

        val isDev = Messages.showYesNoDialog(
            project, "Add to autoload-dev?", "Add Autoload Entry", Messages.getQuestionIcon()
        ) == Messages.YES

        if (composerService.addAutoloadEntry(namespace, path, autoloadType, isDev)) {
            statusLabel.text = "Entry added"
            refresh()
        } else {
            statusLabel.text = "Failed to add entry"
        }
    }

    private fun removeSelected() {
        val row = table.selectedRow
        if (row < 0) return

        val entries = getAllEntries()
        if (row >= entries.size) return
        val (entry, isDev) = entries[row]

        if (composerService.removeAutoloadEntry(entry.namespace, entry.path, entry.type, isDev)) {
            statusLabel.text = "Entry removed"
            refresh()
        }
    }

    private fun dumpAutoload(optimize: Boolean, authoritative: Boolean, apcu: Boolean) {
        statusLabel.text = "Dumping autoload..."
        ApplicationManager.getApplication().executeOnPooledThread {
            val result = composerService.dumpAutoload(optimize, authoritative, apcu)
            ApplicationManager.getApplication().invokeLater {
                statusLabel.text = if (result.isSuccess) "Autoload dumped successfully" else "Failed: ${result.stderr.take(100)}"
            }
        }
    }

    fun refresh() {
        ApplicationManager.getApplication().executeOnPooledThread {
            val cfg = composerService.getAutoloadConfig()
            ApplicationManager.getApplication().invokeLater {
                config = cfg
                tableModel.setEntries(getAllEntries())
                statusLabel.text = "${getAllEntries().size} autoload entries"
            }
        }
    }

    private fun getAllEntries(): List<Pair<AutoloadEntry, Boolean>> {
        val cfg = config ?: return emptyList()
        val entries = mutableListOf<Pair<AutoloadEntry, Boolean>>()

        cfg.autoload.values.flatten().forEach { entries.add(it to false) }
        cfg.autoloadDev.values.flatten().forEach { entries.add(it to true) }

        return entries
    }

    fun getContent(): JComponent = rootPanel

    private inner class AutoloadTableModel : AbstractTableModel() {
        private var entries = listOf<Pair<AutoloadEntry, Boolean>>()
        private val columns = arrayOf("Type", "Namespace", "Path", "Section")

        fun setEntries(entries: List<Pair<AutoloadEntry, Boolean>>) {
            this.entries = entries
            fireTableDataChanged()
        }

        override fun getRowCount() = entries.size
        override fun getColumnCount() = columns.size
        override fun getColumnName(column: Int) = columns[column]

        override fun getValueAt(rowIndex: Int, columnIndex: Int): Any {
            val (entry, isDev) = entries[rowIndex]
            return when (columnIndex) {
                0 -> entry.type.label
                1 -> entry.namespace
                2 -> entry.path
                3 -> if (isDev) "autoload-dev" else "autoload"
                else -> ""
            }
        }
    }
}
