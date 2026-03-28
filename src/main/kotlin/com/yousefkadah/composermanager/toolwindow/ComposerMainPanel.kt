package com.yousefkadah.composermanager.toolwindow

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.project.Project
import com.intellij.ui.components.JBTabbedPane
import com.yousefkadah.composermanager.services.ComposerService
import com.yousefkadah.composermanager.ui.panels.*
import javax.swing.JComponent
import javax.swing.JPanel
import java.awt.BorderLayout

class ComposerMainPanel(private val project: Project) {

    private val composerService = project.getService(ComposerService::class.java)
    private val tabbedPane = JBTabbedPane()
    private val rootPanel = JPanel(BorderLayout())

    // Panels
    private lateinit var dependencyPanel: DependencyTablePanel
    private lateinit var searchPanel: SearchPanel
    private lateinit var scriptsPanel: ScriptsPanel
    private lateinit var autoloadPanel: AutoloadPanel
    private lateinit var platformPanel: PlatformPanel
    private lateinit var healthPanel: HealthPanel
    private lateinit var frameworkPanel: FrameworkPanel
    private lateinit var licensesPanel: LicensesPanel
    private lateinit var repositoriesPanel: RepositoriesPanel
    private lateinit var suggestsPanel: SuggestsPanel

    init {
        initPanels()
        buildUI()
    }

    private fun initPanels() {
        dependencyPanel = DependencyTablePanel(project)
        searchPanel = SearchPanel(project) { dependencyPanel.refresh() }
        scriptsPanel = ScriptsPanel(project)
        autoloadPanel = AutoloadPanel(project)
        platformPanel = PlatformPanel(project)
        healthPanel = HealthPanel(project)
        frameworkPanel = FrameworkPanel(project)
        licensesPanel = LicensesPanel(project)
        repositoriesPanel = RepositoriesPanel(project)
        suggestsPanel = SuggestsPanel(project) { dependencyPanel.refresh() }
    }

    private fun buildUI() {
        tabbedPane.addTab("Dependencies", dependencyPanel.getContent())
        tabbedPane.addTab("Install", searchPanel.getContent())
        tabbedPane.addTab("Scripts", scriptsPanel.getContent())
        tabbedPane.addTab("Autoload", autoloadPanel.getContent())
        tabbedPane.addTab("Platform", platformPanel.getContent())
        tabbedPane.addTab("Health", healthPanel.getContent())
        tabbedPane.addTab("Framework", frameworkPanel.getContent())
        tabbedPane.addTab("Licenses", licensesPanel.getContent())
        tabbedPane.addTab("Repositories", repositoriesPanel.getContent())
        tabbedPane.addTab("Suggests", suggestsPanel.getContent())

        // Add Laravel extra tab if Laravel is detected
        val framework = composerService.detectFramework()
        if (framework?.name == "Laravel") {
            val laravelPanel = LaravelExtraPanel(project)
            tabbedPane.addTab("Laravel", laravelPanel.getContent())
        }

        // Lazy load data when tab is selected
        tabbedPane.addChangeListener {
            val selectedIndex = tabbedPane.selectedIndex
            when (tabbedPane.getTitleAt(selectedIndex)) {
                "Dependencies" -> dependencyPanel.refresh()
                "Scripts" -> scriptsPanel.refresh()
                "Autoload" -> autoloadPanel.refresh()
                "Platform" -> platformPanel.refresh()
                "Health" -> {} // Manual refresh only
                "Framework" -> frameworkPanel.refresh()
                "Licenses" -> licensesPanel.refresh()
                "Repositories" -> repositoriesPanel.refresh()
                "Suggests" -> suggestsPanel.refresh()
            }
        }

        rootPanel.add(tabbedPane, BorderLayout.CENTER)

        // Load initial data
        ApplicationManager.getApplication().executeOnPooledThread {
            dependencyPanel.refresh()
        }
    }

    fun getContent(): JComponent = rootPanel

    fun refresh() {
        dependencyPanel.refresh()
    }
}
