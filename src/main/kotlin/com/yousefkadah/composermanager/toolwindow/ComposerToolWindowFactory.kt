package com.yousefkadah.composermanager.toolwindow

import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.Project
import com.intellij.openapi.wm.ToolWindow
import com.intellij.openapi.wm.ToolWindowFactory
import com.intellij.ui.content.ContentFactory

class ComposerToolWindowFactory : ToolWindowFactory, DumbAware {

    override fun createToolWindowContent(project: Project, toolWindow: ToolWindow) {
        val composerPanel = ComposerMainPanel(project)
        val content = ContentFactory.getInstance().createContent(
            composerPanel.getContent(),
            "Packages",
            false
        )
        toolWindow.contentManager.addContent(content)
    }

    override fun shouldBeAvailable(project: Project): Boolean {
        val composerService = project.getService(com.yousefkadah.composermanager.services.ComposerService::class.java)
        return composerService.hasComposerJson()
    }
}
