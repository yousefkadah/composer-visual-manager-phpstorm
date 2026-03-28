package com.yousefkadah.composermanager.ui.panels

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.Messages
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBList
import com.intellij.ui.components.JBScrollPane
import com.yousefkadah.composermanager.model.LaravelExtra
import com.yousefkadah.composermanager.services.ComposerService
import java.awt.*
import javax.swing.*

class LaravelExtraPanel(private val project: Project) {

    private val composerService = project.getService(ComposerService::class.java)
    private val rootPanel = JPanel(BorderLayout(0, 8))
    private val statusLabel = JBLabel(" ")

    // Don't Discover
    private val dontDiscoverModel = DefaultListModel<String>()
    private val dontDiscoverList = JBList(dontDiscoverModel)

    // Providers
    private val providersModel = DefaultListModel<String>()
    private val providersList = JBList(providersModel)

    // Aliases
    private val aliasesModel = DefaultListModel<String>()
    private val aliasesList = JBList(aliasesModel)

    private var laravelExtra: LaravelExtra? = null

    init {
        buildUI()
    }

    private fun buildUI() {
        rootPanel.border = BorderFactory.createEmptyBorder(8, 8, 8, 8)

        val mainPanel = JPanel()
        mainPanel.layout = BoxLayout(mainPanel, BoxLayout.Y_AXIS)

        // Don't Discover Section
        val dontDiscoverPanel = JPanel(BorderLayout(0, 4))
        dontDiscoverPanel.border = BorderFactory.createTitledBorder("Don't Discover Packages")

        val ddToolbar = JPanel(FlowLayout(FlowLayout.LEFT, 4, 2))
        val addDDBtn = JButton("Add")
        addDDBtn.addActionListener { addDontDiscover() }
        ddToolbar.add(addDDBtn)
        val removeDDBtn = JButton("Remove")
        removeDDBtn.addActionListener { removeDontDiscover() }
        ddToolbar.add(removeDDBtn)
        dontDiscoverPanel.add(ddToolbar, BorderLayout.NORTH)

        dontDiscoverList.selectionMode = ListSelectionModel.SINGLE_SELECTION
        val ddScroll = JBScrollPane(dontDiscoverList)
        ddScroll.preferredSize = Dimension(0, 100)
        dontDiscoverPanel.add(ddScroll, BorderLayout.CENTER)
        mainPanel.add(dontDiscoverPanel)

        mainPanel.add(Box.createVerticalStrut(8))

        // Providers Section
        val providersPanel = JPanel(BorderLayout(0, 4))
        providersPanel.border = BorderFactory.createTitledBorder("Service Providers")

        val provToolbar = JPanel(FlowLayout(FlowLayout.LEFT, 4, 2))
        val addProvBtn = JButton("Add")
        addProvBtn.addActionListener { addProvider() }
        provToolbar.add(addProvBtn)
        val removeProvBtn = JButton("Remove")
        removeProvBtn.addActionListener { removeProvider() }
        provToolbar.add(removeProvBtn)
        providersPanel.add(provToolbar, BorderLayout.NORTH)

        providersList.selectionMode = ListSelectionModel.SINGLE_SELECTION
        val provScroll = JBScrollPane(providersList)
        provScroll.preferredSize = Dimension(0, 100)
        providersPanel.add(provScroll, BorderLayout.CENTER)
        mainPanel.add(providersPanel)

        mainPanel.add(Box.createVerticalStrut(8))

        // Aliases Section
        val aliasesPanel = JPanel(BorderLayout(0, 4))
        aliasesPanel.border = BorderFactory.createTitledBorder("Aliases")

        val aliasToolbar = JPanel(FlowLayout(FlowLayout.LEFT, 4, 2))
        val addAliasBtn = JButton("Add")
        addAliasBtn.addActionListener { addAlias() }
        aliasToolbar.add(addAliasBtn)
        val removeAliasBtn = JButton("Remove")
        removeAliasBtn.addActionListener { removeAlias() }
        aliasToolbar.add(removeAliasBtn)
        aliasesPanel.add(aliasToolbar, BorderLayout.NORTH)

        aliasesList.selectionMode = ListSelectionModel.SINGLE_SELECTION
        val aliasScroll = JBScrollPane(aliasesList)
        aliasScroll.preferredSize = Dimension(0, 100)
        aliasesPanel.add(aliasScroll, BorderLayout.CENTER)
        mainPanel.add(aliasesPanel)

        // Refresh button
        val refreshPanel = JPanel(FlowLayout(FlowLayout.LEFT))
        val refreshBtn = JButton("Refresh")
        refreshBtn.addActionListener { refresh() }
        refreshPanel.add(refreshBtn)
        mainPanel.add(refreshPanel)

        rootPanel.add(JBScrollPane(mainPanel), BorderLayout.CENTER)
        rootPanel.add(statusLabel, BorderLayout.SOUTH)

        // Initial load
        refresh()
    }

    private fun addDontDiscover() {
        val pkg = Messages.showInputDialog(project, "Package name to exclude from auto-discovery:", "Add Don't Discover", null) ?: return
        if (composerService.addDontDiscover(pkg)) {
            statusLabel.text = "'$pkg' added to don't-discover"
            refresh()
        }
    }

    private fun removeDontDiscover() {
        val selected = dontDiscoverList.selectedValue ?: return
        if (composerService.removeDontDiscover(selected)) {
            statusLabel.text = "'$selected' removed from don't-discover"
            refresh()
        }
    }

    private fun addProvider() {
        val provider = Messages.showInputDialog(project, "Service provider class:", "Add Provider", null) ?: return
        if (composerService.addLaravelProvider(provider)) {
            statusLabel.text = "Provider added"
            refresh()
        }
    }

    private fun removeProvider() {
        val selected = providersList.selectedValue ?: return
        if (composerService.removeLaravelProvider(selected)) {
            statusLabel.text = "Provider removed"
            refresh()
        }
    }

    private fun addAlias() {
        val alias = Messages.showInputDialog(project, "Alias name (e.g., Auth):", "Add Alias", null) ?: return
        val className = Messages.showInputDialog(project, "Class name:", "Add Alias: $alias", null) ?: return
        if (composerService.addLaravelAlias(alias, className)) {
            statusLabel.text = "Alias '$alias' added"
            refresh()
        }
    }

    private fun removeAlias() {
        val selected = aliasesList.selectedValue ?: return
        val alias = selected.split(" -> ").firstOrNull() ?: return
        if (composerService.removeLaravelAlias(alias)) {
            statusLabel.text = "Alias '$alias' removed"
            refresh()
        }
    }

    fun refresh() {
        ApplicationManager.getApplication().executeOnPooledThread {
            val extra = composerService.getLaravelExtra()
            ApplicationManager.getApplication().invokeLater {
                laravelExtra = extra

                dontDiscoverModel.clear()
                extra.dontDiscover.forEach { dontDiscoverModel.addElement(it) }

                providersModel.clear()
                extra.providers.forEach { providersModel.addElement(it) }

                aliasesModel.clear()
                extra.aliases.forEach { (alias, className) ->
                    aliasesModel.addElement("$alias -> $className")
                }

                statusLabel.text = "${extra.dontDiscover.size} don't-discover | ${extra.providers.size} providers | ${extra.aliases.size} aliases"
            }
        }
    }

    fun getContent(): JComponent = rootPanel
}
