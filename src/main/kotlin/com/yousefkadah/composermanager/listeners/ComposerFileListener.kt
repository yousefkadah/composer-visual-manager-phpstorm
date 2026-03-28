package com.yousefkadah.composermanager.listeners

import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.newvfs.BulkFileListener
import com.intellij.openapi.vfs.newvfs.events.VFileEvent
import com.intellij.openapi.wm.ToolWindowManager
import com.yousefkadah.composermanager.services.CacheService

class ComposerFileListener(private val project: Project) : BulkFileListener {

    override fun after(events: MutableList<out VFileEvent>) {
        val hasComposerChange = events.any { event ->
            val name = event.file?.name ?: event.path.substringAfterLast("/")
            name == "composer.json" || name == "composer.lock"
        }

        if (hasComposerChange) {
            // Invalidate cache on file change
            val cacheService = project.getService(CacheService::class.java)
            cacheService.invalidateAll()

            // Refresh tool window if open
            val toolWindow = ToolWindowManager.getInstance(project).getToolWindow("Composer Manager")
            if (toolWindow?.isVisible == true) {
                // The tool window content will refresh when packages are re-requested
                toolWindow.contentManager.contents.firstOrNull()?.let {
                    // Trigger a re-render
                    it.component.repaint()
                }
            }
        }
    }
}
