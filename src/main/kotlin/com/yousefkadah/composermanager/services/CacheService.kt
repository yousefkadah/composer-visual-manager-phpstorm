package com.yousefkadah.composermanager.services

import com.intellij.openapi.diagnostic.Logger
import com.intellij.openapi.project.Project
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

class CacheService(private val project: Project) {

    private val logger = Logger.getInstance(CacheService::class.java)
    private val cache = ConcurrentHashMap<String, CacheEntry>()

    companion object {
        private const val TTL_MS = 24 * 60 * 60 * 1000L // 24 hours
        private const val MAX_ENTRIES = 500
    }

    data class CacheEntry(
        val value: Any,
        val timestamp: Long = System.currentTimeMillis()
    ) {
        fun isExpired(): Boolean = System.currentTimeMillis() - timestamp > TTL_MS
    }

    fun <T> get(key: String): T? {
        val fullKey = projectKey(key)
        val entry = cache[fullKey] ?: return null

        if (entry.isExpired()) {
            cache.remove(fullKey)
            return null
        }

        @Suppress("UNCHECKED_CAST")
        return entry.value as? T
    }

    fun set(key: String, value: Any) {
        evictIfNeeded()
        cache[projectKey(key)] = CacheEntry(value)
    }

    fun invalidate(key: String) {
        cache.remove(projectKey(key))
    }

    fun invalidateAll() {
        val prefix = projectPrefix()
        cache.keys.removeAll { it.startsWith(prefix) }
    }

    private fun evictIfNeeded() {
        if (cache.size >= MAX_ENTRIES) {
            // Remove expired entries first
            cache.entries.removeAll { it.value.isExpired() }

            // If still over limit, remove oldest entries (LRU)
            if (cache.size >= MAX_ENTRIES) {
                val sortedEntries = cache.entries.sortedBy { it.value.timestamp }
                val toRemove = sortedEntries.take(cache.size - MAX_ENTRIES + 50)
                toRemove.forEach { cache.remove(it.key) }
            }
        }
    }

    private fun projectKey(key: String): String {
        return "${projectPrefix()}:$key"
    }

    private fun projectPrefix(): String {
        val path = project.basePath ?: "default"
        return md5(path)
    }

    private fun md5(input: String): String {
        val digest = MessageDigest.getInstance("MD5")
        val bytes = digest.digest(input.toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
