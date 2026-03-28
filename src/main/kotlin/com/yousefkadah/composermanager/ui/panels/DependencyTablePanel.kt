package com.yousefkadah.composermanager.ui.panels

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.ComboBox
import com.intellij.openapi.ui.Messages
import com.intellij.ui.SearchTextField
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBScrollPane
import com.intellij.ui.table.JBTable
import com.yousefkadah.composermanager.model.ComposerPackage
import com.yousefkadah.composermanager.model.PackageType
import com.yousefkadah.composermanager.model.UpdateType
import com.yousefkadah.composermanager.services.ComposerService
import java.awt.*
import javax.swing.*
import javax.swing.table.AbstractTableModel
import javax.swing.table.DefaultTableCellRenderer

class DependencyTablePanel(private val project: Project) {

    private val composerService = project.getService(ComposerService::class.java)
    private val rootPanel = JPanel(BorderLayout(0, 8))
    private val tableModel = PackageTableModel()
    private val table = JBTable(tableModel)
    private val statusLabel = JBLabel("Loading...")
    private val searchField = SearchTextField()
    private val filterCombo = ComboBox(arrayOf("All", "require", "require-dev"))
    private val viewCombo = ComboBox(arrayOf("All Packages", "Outdated Only"))

    private var allPackages = listOf<ComposerPackage>()
    private var filteredPackages = listOf<ComposerPackage>()

    init {
        buildUI()
        setupListeners()
    }

    private fun buildUI() {
        // Top toolbar
        val toolbar = JPanel(FlowLayout(FlowLayout.LEFT, 8, 4))

        toolbar.add(JBLabel("Filter:"))
        toolbar.add(filterCombo)
        toolbar.add(Box.createHorizontalStrut(8))
        toolbar.add(JBLabel("View:"))
        toolbar.add(viewCombo)
        toolbar.add(Box.createHorizontalStrut(8))
        searchField.preferredSize = Dimension(200, 30)
        toolbar.add(searchField)

        // Action buttons
        val updateAllBtn = JButton("Update All")
        updateAllBtn.addActionListener { updateAllPackages() }
        toolbar.add(Box.createHorizontalStrut(16))
        toolbar.add(updateAllBtn)

        val refreshBtn = JButton("Refresh")
        refreshBtn.addActionListener { refresh() }
        toolbar.add(refreshBtn)

        rootPanel.add(toolbar, BorderLayout.NORTH)

        // Table
        table.setShowGrid(true)
        table.rowHeight = 28
        table.autoResizeMode = JTable.AUTO_RESIZE_ALL_COLUMNS
        table.fillsViewportHeight = true
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION)

        // Custom cell renderers
        table.setDefaultRenderer(Any::class.java, PackageCellRenderer())

        // Column widths
        val columnModel = table.columnModel
        if (columnModel.columnCount >= 7) {
            columnModel.getColumn(0).preferredWidth = 200  // Name
            columnModel.getColumn(1).preferredWidth = 100  // Constraint
            columnModel.getColumn(2).preferredWidth = 80   // Installed
            columnModel.getColumn(3).preferredWidth = 80   // Latest
            columnModel.getColumn(4).preferredWidth = 80   // Type
            columnModel.getColumn(5).preferredWidth = 60   // Update
            columnModel.getColumn(6).preferredWidth = 70   // Security
            columnModel.getColumn(7).preferredWidth = 150  // Actions
        }

        // Add popup menu
        table.componentPopupMenu = createPopupMenu()

        val scrollPane = JBScrollPane(table)
        rootPanel.add(scrollPane, BorderLayout.CENTER)

        // Status bar
        val statusBar = JPanel(FlowLayout(FlowLayout.LEFT))
        statusBar.add(statusLabel)
        rootPanel.add(statusBar, BorderLayout.SOUTH)
    }

    private fun setupListeners() {
        searchField.addDocumentListener(object : com.intellij.ui.DocumentAdapter() {
            override fun textChanged(e: javax.swing.event.DocumentEvent) {
                applyFilters()
            }
        })

        filterCombo.addActionListener { applyFilters() }
        viewCombo.addActionListener { applyFilters() }
    }

    private fun createPopupMenu(): JPopupMenu {
        val menu = JPopupMenu()

        val updateItem = JMenuItem("Update Package")
        updateItem.addActionListener { updateSelectedPackage() }
        menu.add(updateItem)

        val uninstallItem = JMenuItem("Uninstall Package")
        uninstallItem.addActionListener { uninstallSelectedPackage() }
        menu.add(uninstallItem)

        menu.addSeparator()

        val whyItem = JMenuItem("Why is this installed?")
        whyItem.addActionListener { whySelectedPackage() }
        menu.add(whyItem)

        val rollbackItem = JMenuItem("Rollback to version...")
        rollbackItem.addActionListener { rollbackSelectedPackage() }
        menu.add(rollbackItem)

        return menu
    }

    private fun applyFilters() {
        val searchText = searchField.text.lowercase()
        val filterType = filterCombo.selectedItem as String
        val viewMode = viewCombo.selectedItem as String

        filteredPackages = allPackages.filter { pkg ->
            val matchesSearch = searchText.isEmpty() || pkg.name.lowercase().contains(searchText)
            val matchesFilter = when (filterType) {
                "require" -> pkg.type == PackageType.REQUIRE
                "require-dev" -> pkg.type == PackageType.REQUIRE_DEV
                else -> true
            }
            val matchesView = when (viewMode) {
                "Outdated Only" -> pkg.isOutdated
                else -> true
            }
            matchesSearch && matchesFilter && matchesView
        }

        tableModel.setPackages(filteredPackages)
        updateStatus()
    }

    private fun updateStatus() {
        val outdated = allPackages.count { it.isOutdated }
        val total = allPackages.size
        val showing = filteredPackages.size
        statusLabel.text = "$showing packages shown | $total total | $outdated outdated"
    }

    fun refresh() {
        statusLabel.text = "Loading packages..."
        ApplicationManager.getApplication().executeOnPooledThread {
            try {
                val packages = composerService.getPackages()
                ApplicationManager.getApplication().invokeLater {
                    allPackages = packages
                    applyFilters()
                }
            } catch (e: Exception) {
                ApplicationManager.getApplication().invokeLater {
                    statusLabel.text = "Error loading packages: ${e.message}"
                }
            }
        }
    }

    private fun getSelectedPackage(): ComposerPackage? {
        val row = table.selectedRow
        if (row < 0 || row >= filteredPackages.size) return null
        return filteredPackages[row]
    }

    private fun updateSelectedPackage() {
        val pkg = getSelectedPackage() ?: return
        runBackgroundTask("Updating ${pkg.name}...") {
            composerService.updatePackage(pkg.name)
            refresh()
        }
    }

    private fun uninstallSelectedPackage() {
        val pkg = getSelectedPackage() ?: return
        val confirmed = Messages.showYesNoDialog(
            project,
            "Are you sure you want to uninstall ${pkg.name}?",
            "Uninstall Package",
            Messages.getQuestionIcon()
        )
        if (confirmed == Messages.YES) {
            runBackgroundTask("Uninstalling ${pkg.name}...") {
                composerService.uninstallPackage(pkg.name)
                refresh()
            }
        }
    }

    private fun whySelectedPackage() {
        val pkg = getSelectedPackage() ?: return
        runBackgroundTask("Checking why ${pkg.name} is installed...") {
            val result = composerService.why(pkg.name)
            ApplicationManager.getApplication().invokeLater {
                Messages.showInfoMessage(project, result.output, "Why: ${pkg.name}")
            }
        }
    }

    private fun rollbackSelectedPackage() {
        val pkg = getSelectedPackage() ?: return
        val version = Messages.showInputDialog(
            project,
            "Enter version to rollback to:",
            "Rollback ${pkg.name}",
            Messages.getQuestionIcon(),
            pkg.installedVersion,
            null
        ) ?: return

        runBackgroundTask("Rolling back ${pkg.name} to $version...") {
            composerService.rollbackPackage(pkg.name, version)
            refresh()
        }
    }

    private fun updateAllPackages() {
        runBackgroundTask("Updating all packages...") {
            composerService.updateAll()
            refresh()
        }
    }

    private fun runBackgroundTask(message: String, task: () -> Unit) {
        statusLabel.text = message
        ApplicationManager.getApplication().executeOnPooledThread {
            try {
                task()
            } catch (e: Exception) {
                ApplicationManager.getApplication().invokeLater {
                    statusLabel.text = "Error: ${e.message}"
                }
            }
        }
    }

    fun getContent(): JComponent = rootPanel

    // ==================== Table Model ====================

    private class PackageTableModel : AbstractTableModel() {
        private var packages = listOf<ComposerPackage>()
        private val columns = arrayOf("Package", "Constraint", "Installed", "Latest", "Type", "Update", "Security", "Actions")

        fun setPackages(packages: List<ComposerPackage>) {
            this.packages = packages
            fireTableDataChanged()
        }

        override fun getRowCount() = packages.size
        override fun getColumnCount() = columns.size
        override fun getColumnName(column: Int) = columns[column]

        override fun getValueAt(rowIndex: Int, columnIndex: Int): Any {
            val pkg = packages[rowIndex]
            return when (columnIndex) {
                0 -> pkg.name
                1 -> pkg.constraint
                2 -> pkg.installedVersion
                3 -> pkg.latestVersion
                4 -> pkg.type.label
                5 -> pkg.updateType.label
                6 -> if (pkg.securityAdvisories.isNotEmpty()) "Vulnerable" else "OK"
                7 -> if (pkg.isOutdated) "Update" else ""
                else -> ""
            }
        }

        override fun isCellEditable(rowIndex: Int, columnIndex: Int) = false
    }

    // ==================== Cell Renderer ====================

    private class PackageCellRenderer : DefaultTableCellRenderer() {
        override fun getTableCellRendererComponent(
            table: JTable,
            value: Any?,
            isSelected: Boolean,
            hasFocus: Boolean,
            row: Int,
            column: Int
        ): Component {
            val comp = super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column)

            if (!isSelected) {
                val text = value?.toString() ?: ""
                foreground = when {
                    // Update type colors
                    column == 5 && text == "major" -> Color(220, 50, 50)
                    column == 5 && text == "minor" -> Color(200, 170, 0)
                    column == 5 && text == "patch" -> Color(50, 170, 50)
                    // Security column
                    column == 6 && text == "Vulnerable" -> Color(220, 50, 50)
                    column == 6 && text == "OK" -> Color(50, 170, 50)
                    // Type column
                    column == 4 && text == "require-dev" -> Color(150, 150, 150)
                    else -> table.foreground
                }
            }

            // Bold for package name
            if (column == 0) {
                font = font.deriveFont(Font.BOLD)
            }

            return comp
        }
    }
}
