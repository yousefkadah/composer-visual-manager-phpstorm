package com.yousefkadah.composermanager.ui.panels

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.fileChooser.FileChooserDescriptorFactory
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.ComboBox
import com.intellij.openapi.ui.TextBrowseFolderListener
import com.intellij.openapi.ui.TextFieldWithBrowseButton
import com.intellij.ui.SearchTextField
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBList
import com.intellij.ui.components.JBScrollPane
import com.yousefkadah.composermanager.model.InstallOptions
import com.yousefkadah.composermanager.model.PackagistSearchResult
import com.yousefkadah.composermanager.services.ComposerService
import com.yousefkadah.composermanager.services.PackagistApiService
import java.awt.*
import javax.swing.*
import javax.swing.Timer

class SearchPanel(
    private val project: Project,
    private val onInstalled: () -> Unit
) {

    private val composerService = project.getService(ComposerService::class.java)
    private val packagistApi = project.getService(PackagistApiService::class.java)
    private val rootPanel = JPanel(BorderLayout(0, 8))
    private val statusLabel = JBLabel(" ")

    // Source selection
    private val sourceCombo = ComboBox(arrayOf("Packagist", "GitHub / VCS", "Local Path"))

    // Packagist search
    private val searchField = SearchTextField()
    private val resultsList = JBList<PackagistSearchResult>()
    private val resultsModel = DefaultListModel<PackagistSearchResult>()
    private var searchTimer: Timer? = null

    // GitHub fields
    private val githubUrlField = JTextField()

    // Local path field
    private val localPathField = TextFieldWithBrowseButton()

    // Install options
    private val versionField = JTextField()
    private val devCheckbox = JCheckBox("Dev dependency")
    private val preferSourceCheckbox = JCheckBox("Prefer source")
    private val preferDistCheckbox = JCheckBox("Prefer dist")
    private val noUpdateCheckbox = JCheckBox("No update")
    private val noInstallCheckbox = JCheckBox("No install")
    private val sortPackagesCheckbox = JCheckBox("Sort packages")
    private val withDepsCheckbox = JCheckBox("With all dependencies")

    // Cards panel for switching source UIs
    private val cardsPanel = JPanel(CardLayout())

    init {
        buildUI()
        setupListeners()
    }

    private fun buildUI() {
        rootPanel.border = BorderFactory.createEmptyBorder(8, 8, 8, 8)

        // Source selection
        val sourcePanel = JPanel(FlowLayout(FlowLayout.LEFT))
        sourcePanel.add(JBLabel("Install from:"))
        sourcePanel.add(sourceCombo)
        rootPanel.add(sourcePanel, BorderLayout.NORTH)

        // Content area
        val contentPanel = JPanel(BorderLayout(0, 8))

        // --- Packagist Card ---
        val packagistPanel = JPanel(BorderLayout(0, 8))
        searchField.preferredSize = Dimension(400, 30)
        val searchBar = JPanel(FlowLayout(FlowLayout.LEFT))
        searchBar.add(JBLabel("Search:"))
        searchBar.add(searchField)
        packagistPanel.add(searchBar, BorderLayout.NORTH)

        resultsList.model = resultsModel
        resultsList.cellRenderer = PackagistResultRenderer()
        resultsList.selectionMode = ListSelectionModel.SINGLE_SELECTION
        packagistPanel.add(JBScrollPane(resultsList), BorderLayout.CENTER)
        cardsPanel.add(packagistPanel, "Packagist")

        // --- GitHub Card ---
        val githubPanel = JPanel(BorderLayout(0, 8))
        val githubForm = JPanel(GridBagLayout())
        val gbc = GridBagConstraints().apply {
            fill = GridBagConstraints.HORIZONTAL
            insets = Insets(4, 4, 4, 4)
        }
        gbc.gridx = 0; gbc.gridy = 0; gbc.weightx = 0.0
        githubForm.add(JBLabel("Repository URL:"), gbc)
        gbc.gridx = 1; gbc.weightx = 1.0
        githubForm.add(githubUrlField, gbc)
        githubPanel.add(githubForm, BorderLayout.NORTH)
        githubPanel.add(JBLabel("<html><i>Enter a Git repository URL (e.g., https://github.com/vendor/package)</i></html>"), BorderLayout.CENTER)
        cardsPanel.add(githubPanel, "GitHub / VCS")

        // --- Local Path Card ---
        val localPanel = JPanel(BorderLayout(0, 8))
        val localForm = JPanel(GridBagLayout())
        val lbc = GridBagConstraints().apply {
            fill = GridBagConstraints.HORIZONTAL
            insets = Insets(4, 4, 4, 4)
        }
        lbc.gridx = 0; lbc.gridy = 0; lbc.weightx = 0.0
        localForm.add(JBLabel("Path:"), lbc)
        lbc.gridx = 1; lbc.weightx = 1.0
        val pathDescriptor = FileChooserDescriptorFactory.createSingleFolderDescriptor()
            .withTitle("Select Package Directory")
            .withDescription("Choose a directory containing a composer.json")
        localPathField.addBrowseFolderListener(TextBrowseFolderListener(pathDescriptor, project))
        localForm.add(localPathField, lbc)
        localPanel.add(localForm, BorderLayout.NORTH)
        cardsPanel.add(localPanel, "Local Path")

        contentPanel.add(cardsPanel, BorderLayout.CENTER)

        // Options panel
        val optionsPanel = JPanel()
        optionsPanel.layout = BoxLayout(optionsPanel, BoxLayout.Y_AXIS)
        optionsPanel.border = BorderFactory.createTitledBorder("Install Options")

        val versionPanel = JPanel(FlowLayout(FlowLayout.LEFT))
        versionPanel.add(JBLabel("Version:"))
        versionField.preferredSize = Dimension(150, 28)
        versionPanel.add(versionField)
        versionPanel.add(JBLabel("(leave empty for latest)"))
        optionsPanel.add(versionPanel)

        val checkboxPanel = JPanel(FlowLayout(FlowLayout.LEFT))
        checkboxPanel.add(devCheckbox)
        checkboxPanel.add(preferSourceCheckbox)
        checkboxPanel.add(preferDistCheckbox)
        checkboxPanel.add(sortPackagesCheckbox)
        optionsPanel.add(checkboxPanel)

        val checkboxPanel2 = JPanel(FlowLayout(FlowLayout.LEFT))
        checkboxPanel2.add(noUpdateCheckbox)
        checkboxPanel2.add(noInstallCheckbox)
        checkboxPanel2.add(withDepsCheckbox)
        optionsPanel.add(checkboxPanel2)

        // Install button
        val installBtn = JButton("Install Package")
        installBtn.addActionListener { installPackage() }
        val btnPanel = JPanel(FlowLayout(FlowLayout.LEFT))
        btnPanel.add(installBtn)
        btnPanel.add(statusLabel)
        optionsPanel.add(btnPanel)

        contentPanel.add(optionsPanel, BorderLayout.SOUTH)
        rootPanel.add(contentPanel, BorderLayout.CENTER)
    }

    private fun setupListeners() {
        sourceCombo.addActionListener {
            val layout = cardsPanel.layout as CardLayout
            layout.show(cardsPanel, sourceCombo.selectedItem as String)
        }

        // Debounced search
        searchField.addDocumentListener(object : com.intellij.ui.DocumentAdapter() {
            override fun textChanged(e: javax.swing.event.DocumentEvent) {
                searchTimer?.stop()
                searchTimer = Timer(300) { performSearch() }
                searchTimer?.isRepeats = false
                searchTimer?.start()
            }
        })
    }

    private fun performSearch() {
        val query = searchField.text.trim()
        if (query.length < 2) return

        statusLabel.text = "Searching..."
        ApplicationManager.getApplication().executeOnPooledThread {
            val results = packagistApi.search(query)
            ApplicationManager.getApplication().invokeLater {
                resultsModel.clear()
                results.forEach { resultsModel.addElement(it) }
                statusLabel.text = "${results.size} results found"
            }
        }
    }

    private fun installPackage() {
        val source = sourceCombo.selectedItem as String
        val packageName = when (source) {
            "Packagist" -> resultsList.selectedValue?.name
            "GitHub / VCS" -> githubUrlField.text.trim()
            "Local Path" -> localPathField.text.trim()
            else -> null
        }

        if (packageName.isNullOrBlank()) {
            statusLabel.text = "Please select or enter a package to install."
            return
        }

        val options = InstallOptions(
            packageName = packageName,
            version = versionField.text.trim().ifEmpty { null },
            isDev = devCheckbox.isSelected,
            preferSource = preferSourceCheckbox.isSelected,
            preferDist = preferDistCheckbox.isSelected,
            noUpdate = noUpdateCheckbox.isSelected,
            noInstall = noInstallCheckbox.isSelected,
            sortPackages = sortPackagesCheckbox.isSelected,
            withAllDependencies = withDepsCheckbox.isSelected
        )

        statusLabel.text = "Installing $packageName..."
        ApplicationManager.getApplication().executeOnPooledThread {
            val result = composerService.installPackage(options)
            ApplicationManager.getApplication().invokeLater {
                if (result.isSuccess) {
                    statusLabel.text = "Successfully installed $packageName"
                    onInstalled()
                } else {
                    statusLabel.text = "Failed: ${result.stderr.take(100)}"
                }
            }
        }
    }

    fun getContent(): JComponent = rootPanel

    // ==================== List Cell Renderer ====================

    private class PackagistResultRenderer : DefaultListCellRenderer() {
        override fun getListCellRendererComponent(
            list: JList<*>,
            value: Any?,
            index: Int,
            isSelected: Boolean,
            cellHasFocus: Boolean
        ): Component {
            super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus)

            if (value is PackagistSearchResult) {
                val downloads = formatNumber(value.downloads)
                text = "<html><b>${value.name}</b><br/>" +
                        "<font color='gray'>${value.description.take(100)}</font><br/>" +
                        "<font color='#888888'>Downloads: $downloads | Stars: ${value.favers}</font></html>"
                border = BorderFactory.createEmptyBorder(4, 4, 4, 4)
            }

            return this
        }

        private fun formatNumber(n: Long): String {
            return when {
                n >= 1_000_000 -> "${n / 1_000_000}M"
                n >= 1_000 -> "${n / 1_000}K"
                else -> n.toString()
            }
        }
    }
}
