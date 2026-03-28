package com.yousefkadah.composermanager.actions

import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.wm.ToolWindowManager
import com.yousefkadah.composermanager.services.ComposerService

class OpenComposerManagerAction : AnAction() {

    override fun actionPerformed(e: AnActionEvent) {
        val project = e.project ?: return
        val toolWindow = ToolWindowManager.getInstance(project).getToolWindow("Composer Manager")
        toolWindow?.show()
    }

    override fun update(e: AnActionEvent) {
        val project = e.project
        if (project == null) {
            e.presentation.isEnabledAndVisible = false
            return
        }

        val composerService = project.getService(ComposerService::class.java)
        e.presentation.isEnabledAndVisible = composerService.hasComposerJson()
    }
}
