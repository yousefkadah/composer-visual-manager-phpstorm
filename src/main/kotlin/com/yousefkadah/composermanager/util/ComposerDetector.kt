package com.yousefkadah.composermanager.util

import com.intellij.openapi.project.Project
import java.io.File

object ComposerDetector {

    fun findComposerJson(project: Project): File? {
        val basePath = project.basePath ?: return null
        val file = File(basePath, "composer.json")
        return if (file.exists()) file else null
    }

    fun findComposerLock(project: Project): File? {
        val basePath = project.basePath ?: return null
        val file = File(basePath, "composer.lock")
        return if (file.exists()) file else null
    }

    fun hasComposerJson(project: Project): Boolean {
        return findComposerJson(project) != null
    }

    fun findAllComposerJsonFiles(project: Project): List<File> {
        val basePath = project.basePath ?: return emptyList()
        val results = mutableListOf<File>()

        fun search(dir: File, depth: Int = 0) {
            if (depth > 3) return // Don't go too deep
            val composerJson = File(dir, "composer.json")
            if (composerJson.exists()) {
                results.add(composerJson)
            }
            dir.listFiles()?.filter { it.isDirectory && !it.name.startsWith(".") && it.name != "vendor" && it.name != "node_modules" }
                ?.forEach { search(it, depth + 1) }
        }

        search(File(basePath))
        return results
    }
}
