package com.yousefkadah.composermanager.model

data class ComposerPackage(
    val name: String,
    val description: String = "",
    val installedVersion: String = "",
    val latestVersion: String = "",
    val constraint: String = "",
    val type: PackageType = PackageType.REQUIRE,
    val isOutdated: Boolean = false,
    val updateType: UpdateType = UpdateType.NONE,
    val isDeprecated: Boolean = false,
    val replacementPackage: String? = null,
    val securityAdvisories: List<SecurityAdvisory> = emptyList(),
    val lastUpdate: String = "",
    val phpVersion: String = "",
    val license: List<String> = emptyList(),
    val isIgnored: Boolean = false,
    val ignoreReason: String? = null,
    val pinnedVersion: String? = null
)

enum class PackageType(val label: String) {
    REQUIRE("require"),
    REQUIRE_DEV("require-dev")
}

enum class UpdateType(val label: String) {
    MAJOR("major"),
    MINOR("minor"),
    PATCH("patch"),
    NONE("none")
}

data class SecurityAdvisory(
    val advisoryId: String = "",
    val packageName: String = "",
    val title: String = "",
    val cve: String? = null,
    val affectedVersions: String = "",
    val link: String = "",
    val reportedAt: String = ""
)

data class PackagistSearchResult(
    val name: String = "",
    val description: String = "",
    val url: String = "",
    val downloads: Long = 0,
    val favers: Long = 0,
    val repository: String = ""
)

data class ComposerScript(
    val name: String,
    val command: String,
    val isEvent: Boolean = false
)

data class ScriptSuggestion(
    val toolName: String,
    val packageName: String,
    val scripts: Map<String, String>,
    val description: String
)

data class AutoloadEntry(
    val namespace: String,
    val path: String,
    val type: AutoloadType
)

enum class AutoloadType(val label: String) {
    PSR4("psr-4"),
    PSR0("psr-0"),
    CLASSMAP("classmap"),
    FILES("files")
}

data class AutoloadConfig(
    val autoload: Map<AutoloadType, List<AutoloadEntry>> = emptyMap(),
    val autoloadDev: Map<AutoloadType, List<AutoloadEntry>> = emptyMap()
)

data class PlatformRequirement(
    val name: String,
    val constraint: String,
    val status: PlatformStatus = PlatformStatus.OK,
    val currentVersion: String = ""
)

enum class PlatformStatus(val label: String) {
    OK("ok"),
    MISSING("missing"),
    MISMATCH("mismatch")
}

data class HealthCheck(
    val type: HealthCheckType,
    val status: HealthStatus,
    val messages: List<String> = emptyList()
)

enum class HealthCheckType(val label: String) {
    VALIDATE("validate"),
    DIAGNOSE("diagnose")
}

enum class HealthStatus(val label: String) {
    OK("ok"),
    WARNING("warning"),
    ERROR("error")
}

data class FrameworkInfo(
    val name: String,
    val version: String = "",
    val detected: Boolean = false,
    val commands: List<FrameworkCommand> = emptyList(),
    val quickActions: List<FrameworkCommand> = emptyList()
)

data class FrameworkCommand(
    val name: String,
    val command: String,
    val category: String = "",
    val description: String = ""
)

data class LicenseEntry(
    val packageName: String,
    val license: List<String>,
    val isRestrictive: Boolean = false
)

data class ComposerRepository(
    val type: String,
    val url: String,
    val options: Map<String, Any> = emptyMap()
)

data class SuggestedPackage(
    val name: String,
    val reason: String = "",
    val isInstalled: Boolean = false
)

data class LaravelExtra(
    val dontDiscover: List<String> = emptyList(),
    val providers: List<String> = emptyList(),
    val aliases: Map<String, String> = emptyMap()
)

data class StabilityConfig(
    val minimumStability: String = "stable",
    val preferStable: Boolean = true
)

data class InstallOptions(
    val packageName: String,
    val version: String? = null,
    val isDev: Boolean = false,
    val preferSource: Boolean = false,
    val preferDist: Boolean = false,
    val noUpdate: Boolean = false,
    val noInstall: Boolean = false,
    val sortPackages: Boolean = false,
    val withAllDependencies: Boolean = false
)

data class CommandResult(
    val exitCode: Int,
    val stdout: String,
    val stderr: String
) {
    val isSuccess: Boolean get() = exitCode == 0
    val output: String get() = stdout.ifEmpty { stderr }
}

data class IgnoredPackage(
    val name: String,
    val reason: String? = null,
    val pinnedVersion: String? = null
)
