package com.yousefkadah.composermanager.services

import com.google.gson.Gson
import com.google.gson.JsonObject
import com.intellij.openapi.diagnostic.Logger
import com.intellij.openapi.project.Project
import com.yousefkadah.composermanager.model.PackagistSearchResult
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

class PackagistApiService(private val project: Project) {

    private val logger = Logger.getInstance(PackagistApiService::class.java)
    private val gson = Gson()
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    companion object {
        private const val SEARCH_URL = "https://packagist.org/search.json"
        private const val PACKAGE_URL = "https://repo.packagist.org/p2"
    }

    fun search(query: String, page: Int = 1): List<PackagistSearchResult> {
        if (query.isBlank()) return emptyList()

        val url = "$SEARCH_URL?q=${query.trim()}&per_page=15&page=$page"

        return try {
            val request = Request.Builder().url(url).build()
            val response = client.newCall(request).execute()

            if (!response.isSuccessful) {
                logger.warn("Packagist search failed: ${response.code}")
                return emptyList()
            }

            val body = response.body?.string() ?: return emptyList()
            val json = gson.fromJson(body, JsonObject::class.java)
            val results = json.getAsJsonArray("results") ?: return emptyList()

            results.map { element ->
                val obj = element.asJsonObject
                PackagistSearchResult(
                    name = obj.get("name")?.asString ?: "",
                    description = obj.get("description")?.asString ?: "",
                    url = obj.get("url")?.asString ?: "",
                    downloads = obj.get("downloads")?.asLong ?: 0,
                    favers = obj.get("favers")?.asLong ?: 0,
                    repository = obj.get("repository")?.asString ?: ""
                )
            }
        } catch (e: Exception) {
            logger.error("Packagist search error", e)
            emptyList()
        }
    }

    fun getPackageInfo(packageName: String): PackageInfo? {
        val cacheService = project.getService(CacheService::class.java)
        val cached = cacheService.get<PackageInfo>("pkg:$packageName")
        if (cached != null) return cached

        val url = "$PACKAGE_URL/$packageName.json"

        return try {
            val request = Request.Builder().url(url).build()
            val response = client.newCall(request).execute()

            if (!response.isSuccessful) {
                logger.warn("Package info fetch failed for $packageName: ${response.code}")
                return null
            }

            val body = response.body?.string() ?: return null
            val json = gson.fromJson(body, JsonObject::class.java)
            val packages = json.getAsJsonObject("packages") ?: return null
            val versions = packages.getAsJsonArray(packageName) ?: return null

            var latestVersion = ""
            var lastUpdate = ""
            var phpVersion = ""
            var license = listOf<String>()

            for (versionElement in versions) {
                val versionObj = versionElement.asJsonObject
                val versionStr = versionObj.get("version")?.asString ?: continue
                val normalizedVersion = versionObj.get("version_normalized")?.asString ?: ""

                // Skip dev versions
                if (versionStr.contains("dev") || normalizedVersion.contains("dev")) continue
                if (versionStr.contains("alpha") || versionStr.contains("beta") || versionStr.contains("RC")) continue

                if (latestVersion.isEmpty()) {
                    latestVersion = versionStr
                    lastUpdate = versionObj.get("time")?.asString?.take(10) ?: ""

                    val requireObj = versionObj.getAsJsonObject("require")
                    phpVersion = requireObj?.get("php")?.asString ?: ""

                    val licenseArray = versionObj.getAsJsonArray("license")
                    license = licenseArray?.map { it.asString } ?: emptyList()
                }
                break
            }

            val info = PackageInfo(
                latestVersion = latestVersion,
                lastUpdate = lastUpdate,
                phpVersion = phpVersion,
                license = license
            )

            cacheService.set("pkg:$packageName", info)
            info
        } catch (e: Exception) {
            logger.error("Failed to get package info for $packageName", e)
            null
        }
    }

    data class PackageInfo(
        val latestVersion: String = "",
        val lastUpdate: String = "",
        val phpVersion: String = "",
        val license: List<String> = emptyList()
    )
}
