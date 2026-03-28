package com.yousefkadah.composermanager.services

import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.intellij.openapi.diagnostic.Logger
import com.intellij.openapi.project.Project
import com.yousefkadah.composermanager.model.*
import java.io.File

class ComposerService(private val project: Project) {

    private val logger = Logger.getInstance(ComposerService::class.java)
    private val gson = Gson()
    private val commandRunner = CommandRunnerService(project)

    // ==================== Package Management ====================

    fun getPackages(): List<ComposerPackage> {
        val composerJson = readComposerJson() ?: return emptyList()
        val composerLock = readComposerLock()
        val packagistApi = project.getService(PackagistApiService::class.java)

        val packages = mutableListOf<ComposerPackage>()

        // Parse require packages
        val require = composerJson.getAsJsonObject("require")
        require?.entrySet()?.forEach { (name, constraint) ->
            if (name == "php" || name.startsWith("ext-")) return@forEach
            val pkg = buildPackage(name, constraint.asString, PackageType.REQUIRE, composerLock, packagistApi)
            packages.add(pkg)
        }

        // Parse require-dev packages
        val requireDev = composerJson.getAsJsonObject("require-dev")
        requireDev?.entrySet()?.forEach { (name, constraint) ->
            if (name == "php" || name.startsWith("ext-")) return@forEach
            val pkg = buildPackage(name, constraint.asString, PackageType.REQUIRE_DEV, composerLock, packagistApi)
            packages.add(pkg)
        }

        return packages.sortedBy { it.name }
    }

    private fun buildPackage(
        name: String,
        constraint: String,
        type: PackageType,
        composerLock: JsonObject?,
        packagistApi: PackagistApiService
    ): ComposerPackage {
        val installedVersion = getInstalledVersion(name, composerLock) ?: ""
        val packageInfo = packagistApi.getPackageInfo(name)
        val latestVersion = packageInfo?.latestVersion ?: ""
        val updateType = determineUpdateType(installedVersion, latestVersion)

        return ComposerPackage(
            name = name,
            constraint = constraint,
            installedVersion = installedVersion,
            latestVersion = latestVersion,
            type = type,
            isOutdated = updateType != UpdateType.NONE && latestVersion.isNotEmpty(),
            updateType = updateType,
            lastUpdate = packageInfo?.lastUpdate ?: "",
            phpVersion = packageInfo?.phpVersion ?: "",
            license = packageInfo?.license ?: emptyList()
        )
    }

    private fun getInstalledVersion(name: String, composerLock: JsonObject?): String? {
        if (composerLock == null) return null

        val sections = listOf("packages", "packages-dev")
        for (section in sections) {
            val packages = composerLock.getAsJsonArray(section) ?: continue
            for (pkg in packages) {
                val obj = pkg.asJsonObject
                if (obj.get("name")?.asString == name) {
                    return obj.get("version")?.asString?.removePrefix("v")
                }
            }
        }
        return null
    }

    private fun determineUpdateType(installed: String, latest: String): UpdateType {
        if (installed.isEmpty() || latest.isEmpty()) return UpdateType.NONE

        val installedParts = parseVersion(installed)
        val latestParts = parseVersion(latest)

        if (installedParts == null || latestParts == null) return UpdateType.NONE

        return when {
            latestParts[0] > installedParts[0] -> UpdateType.MAJOR
            latestParts[1] > installedParts[1] -> UpdateType.MINOR
            latestParts[2] > installedParts[2] -> UpdateType.PATCH
            else -> UpdateType.NONE
        }
    }

    private fun parseVersion(version: String): List<Int>? {
        val cleaned = version.removePrefix("v").split("-")[0]
        val parts = cleaned.split(".")
        return try {
            listOf(
                parts.getOrNull(0)?.toIntOrNull() ?: 0,
                parts.getOrNull(1)?.toIntOrNull() ?: 0,
                parts.getOrNull(2)?.toIntOrNull() ?: 0
            )
        } catch (_: Exception) {
            null
        }
    }

    fun installPackage(options: InstallOptions): CommandResult {
        val args = mutableListOf("require")

        val packageSpec = if (options.version != null) {
            "${options.packageName}:${options.version}"
        } else {
            options.packageName
        }
        args.add(packageSpec)

        if (options.isDev) args.add("--dev")
        if (options.preferSource) args.add("--prefer-source")
        if (options.preferDist) args.add("--prefer-dist")
        if (options.noUpdate) args.add("--no-update")
        if (options.noInstall) args.add("--no-install")
        if (options.sortPackages) args.add("--sort-packages")
        if (options.withAllDependencies) args.add("--with-all-dependencies")

        return commandRunner.runComposerCommand(args)
    }

    fun uninstallPackage(packageName: String): CommandResult {
        return commandRunner.runComposerCommand(listOf("remove", packageName))
    }

    fun updatePackage(packageName: String): CommandResult {
        return commandRunner.runComposerCommand(listOf("update", packageName, "--with-all-dependencies"))
    }

    fun updateAll(): CommandResult {
        return commandRunner.runComposerCommand(listOf("update"))
    }

    fun rollbackPackage(packageName: String, version: String): CommandResult {
        return commandRunner.runComposerCommand(listOf("require", "$packageName:$version"))
    }

    // ==================== Security ====================

    fun audit(): List<SecurityAdvisory> {
        val result = commandRunner.runComposerCommand(listOf("audit", "--format=json"))
        if (result.stdout.isBlank()) return emptyList()

        return try {
            val json = JsonParser.parseString(result.stdout).asJsonObject
            val advisories = json.getAsJsonObject("advisories") ?: return emptyList()

            advisories.entrySet().flatMap { (packageName, advisoryArray) ->
                advisoryArray.asJsonArray.map { element ->
                    val obj = element.asJsonObject
                    SecurityAdvisory(
                        advisoryId = obj.get("advisoryId")?.asString ?: "",
                        packageName = packageName,
                        title = obj.get("title")?.asString ?: "",
                        cve = obj.get("cve")?.asString,
                        affectedVersions = obj.get("affectedVersions")?.asString ?: "",
                        link = obj.get("link")?.asString ?: "",
                        reportedAt = obj.get("reportedAt")?.asString ?: ""
                    )
                }
            }
        } catch (e: Exception) {
            logger.error("Failed to parse audit results", e)
            emptyList()
        }
    }

    // ==================== Scripts ====================

    fun getScripts(): List<ComposerScript> {
        val composerJson = readComposerJson() ?: return emptyList()
        val scripts = composerJson.getAsJsonObject("scripts") ?: return emptyList()

        val eventNames = setOf(
            "pre-install-cmd", "post-install-cmd",
            "pre-update-cmd", "post-update-cmd",
            "pre-autoload-dump", "post-autoload-dump",
            "post-root-package-install", "post-create-project-cmd",
            "pre-archive-cmd", "post-archive-cmd",
            "pre-command-run"
        )

        return scripts.entrySet().map { (name, value) ->
            val command = when {
                value.isJsonArray -> value.asJsonArray.joinToString(" && ") { it.asString }
                value.isJsonPrimitive -> value.asString
                else -> value.toString()
            }
            ComposerScript(
                name = name,
                command = command,
                isEvent = name in eventNames
            )
        }
    }

    fun addScript(name: String, command: String): Boolean {
        return modifyComposerJson { json ->
            val scripts = json.getAsJsonObject("scripts") ?: JsonObject().also { json.add("scripts", it) }
            scripts.addProperty(name, command)
        }
    }

    fun removeScript(name: String): Boolean {
        return modifyComposerJson { json ->
            json.getAsJsonObject("scripts")?.remove(name)
        }
    }

    fun editScript(name: String, command: String): Boolean {
        return modifyComposerJson { json ->
            json.getAsJsonObject("scripts")?.addProperty(name, command)
        }
    }

    fun runScript(name: String): CommandResult {
        return commandRunner.runComposerCommand(listOf("run-script", name))
    }

    fun getScriptSuggestions(): List<ScriptSuggestion> {
        return listOf(
            ScriptSuggestion("PHPStan", "phpstan/phpstan", mapOf("analyse" to "vendor/bin/phpstan analyse"), "Static analysis tool"),
            ScriptSuggestion("Rector", "rector/rector", mapOf("refactor" to "vendor/bin/rector process", "refactor:dry" to "vendor/bin/rector process --dry-run"), "Automated refactoring"),
            ScriptSuggestion("Laravel Pint", "laravel/pint", mapOf("lint" to "vendor/bin/pint", "lint:test" to "vendor/bin/pint --test"), "Code style fixer for Laravel"),
            ScriptSuggestion("Pest", "pestphp/pest", mapOf("test" to "vendor/bin/pest", "test:coverage" to "vendor/bin/pest --coverage"), "Testing framework"),
            ScriptSuggestion("PHPUnit", "phpunit/phpunit", mapOf("test" to "vendor/bin/phpunit", "test:coverage" to "vendor/bin/phpunit --coverage-html coverage"), "Unit testing"),
            ScriptSuggestion("PHP-CS-Fixer", "friendsofphp/php-cs-fixer", mapOf("cs:fix" to "vendor/bin/php-cs-fixer fix", "cs:check" to "vendor/bin/php-cs-fixer fix --dry-run"), "Code standard fixer"),
            ScriptSuggestion("PHPMD", "phpmd/phpmd", mapOf("md" to "vendor/bin/phpmd src text cleancode,codesize,controversial,design,naming,unusedcode"), "Mess detector"),
            ScriptSuggestion("Psalm", "vimeo/psalm", mapOf("psalm" to "vendor/bin/psalm", "psalm:fix" to "vendor/bin/psalm --alter --issues=all"), "Static analysis")
        )
    }

    // ==================== Autoload ====================

    fun getAutoloadConfig(): AutoloadConfig {
        val composerJson = readComposerJson() ?: return AutoloadConfig()

        fun parseAutoloadSection(key: String): Map<AutoloadType, List<AutoloadEntry>> {
            val section = composerJson.getAsJsonObject(key) ?: return emptyMap()
            val result = mutableMapOf<AutoloadType, List<AutoloadEntry>>()

            for (type in AutoloadType.entries) {
                val entries = mutableListOf<AutoloadEntry>()
                val typeObj = section.get(type.label)

                when {
                    typeObj == null -> {}
                    typeObj.isJsonObject -> {
                        typeObj.asJsonObject.entrySet().forEach { (ns, path) ->
                            entries.add(AutoloadEntry(ns, path.asString, type))
                        }
                    }
                    typeObj.isJsonArray -> {
                        typeObj.asJsonArray.forEach { path ->
                            entries.add(AutoloadEntry("", path.asString, type))
                        }
                    }
                }

                if (entries.isNotEmpty()) {
                    result[type] = entries
                }
            }
            return result
        }

        return AutoloadConfig(
            autoload = parseAutoloadSection("autoload"),
            autoloadDev = parseAutoloadSection("autoload-dev")
        )
    }

    fun addAutoloadEntry(namespace: String, path: String, type: AutoloadType, isDev: Boolean): Boolean {
        return modifyComposerJson { json ->
            val sectionKey = if (isDev) "autoload-dev" else "autoload"
            val section = json.getAsJsonObject(sectionKey) ?: JsonObject().also { json.add(sectionKey, it) }

            when (type) {
                AutoloadType.PSR4, AutoloadType.PSR0 -> {
                    val typeObj = section.getAsJsonObject(type.label) ?: JsonObject().also { section.add(type.label, it) }
                    typeObj.addProperty(namespace, path)
                }
                AutoloadType.CLASSMAP, AutoloadType.FILES -> {
                    val arr = section.getAsJsonArray(type.label) ?: com.google.gson.JsonArray().also { section.add(type.label, it) }
                    arr.add(path)
                }
            }
        }
    }

    fun removeAutoloadEntry(namespace: String, path: String, type: AutoloadType, isDev: Boolean): Boolean {
        return modifyComposerJson { json ->
            val sectionKey = if (isDev) "autoload-dev" else "autoload"
            val section = json.getAsJsonObject(sectionKey) ?: return@modifyComposerJson

            when (type) {
                AutoloadType.PSR4, AutoloadType.PSR0 -> {
                    section.getAsJsonObject(type.label)?.remove(namespace)
                }
                AutoloadType.CLASSMAP, AutoloadType.FILES -> {
                    val arr = section.getAsJsonArray(type.label)
                    arr?.let {
                        val newArr = com.google.gson.JsonArray()
                        it.forEach { elem -> if (elem.asString != path) newArr.add(elem) }
                        section.add(type.label, newArr)
                    }
                }
            }
        }
    }

    fun dumpAutoload(optimize: Boolean = false, authoritative: Boolean = false, apcu: Boolean = false): CommandResult {
        val args = mutableListOf("dump-autoload")
        if (optimize) args.add("--optimize")
        if (authoritative) args.add("--classmap-authoritative")
        if (apcu) args.add("--apcu")
        return commandRunner.runComposerCommand(args)
    }

    // ==================== Platform ====================

    fun getPlatformRequirements(): List<PlatformRequirement> {
        val composerJson = readComposerJson() ?: return emptyList()
        val require = composerJson.getAsJsonObject("require") ?: return emptyList()

        val requirements = mutableListOf<PlatformRequirement>()

        require.entrySet().forEach { (name, constraint) ->
            if (name == "php" || name.startsWith("ext-")) {
                requirements.add(PlatformRequirement(name = name, constraint = constraint.asString))
            }
        }

        return requirements
    }

    fun checkPlatformRequirements(): List<PlatformRequirement> {
        val result = commandRunner.runComposerCommand(listOf("check-platform-reqs", "--format=json"))
        if (result.stdout.isBlank()) return getPlatformRequirements()

        return try {
            val json = JsonParser.parseString(result.stdout).asJsonArray
            json.map { element ->
                val obj = element.asJsonObject
                val status = when (obj.get("status")?.asString) {
                    "success" -> PlatformStatus.OK
                    "failed" -> PlatformStatus.MISSING
                    "mismatch" -> PlatformStatus.MISMATCH
                    else -> PlatformStatus.OK
                }
                PlatformRequirement(
                    name = obj.get("name")?.asString ?: "",
                    constraint = obj.get("version")?.asString ?: "",
                    status = status,
                    currentVersion = obj.get("installed")?.asString ?: ""
                )
            }
        } catch (_: Exception) {
            getPlatformRequirements()
        }
    }

    fun addPlatformRequirement(name: String, constraint: String): Boolean {
        return modifyComposerJson { json ->
            val require = json.getAsJsonObject("require") ?: JsonObject().also { json.add("require", it) }
            require.addProperty(name, constraint)
        }
    }

    fun removePlatformRequirement(name: String): Boolean {
        return modifyComposerJson { json ->
            json.getAsJsonObject("require")?.remove(name)
        }
    }

    // ==================== Health ====================

    fun validate(): HealthCheck {
        val result = commandRunner.runComposerCommand(listOf("validate"))
        val status = when {
            result.isSuccess -> HealthStatus.OK
            result.output.contains("warning", ignoreCase = true) -> HealthStatus.WARNING
            else -> HealthStatus.ERROR
        }
        return HealthCheck(
            type = HealthCheckType.VALIDATE,
            status = status,
            messages = result.output.lines().filter { it.isNotBlank() }
        )
    }

    fun diagnose(): HealthCheck {
        val result = commandRunner.runComposerCommand(listOf("diagnose"))
        val status = when {
            result.isSuccess -> HealthStatus.OK
            result.output.contains("WARNING", ignoreCase = true) -> HealthStatus.WARNING
            else -> HealthStatus.ERROR
        }
        return HealthCheck(
            type = HealthCheckType.DIAGNOSE,
            status = status,
            messages = result.output.lines().filter { it.isNotBlank() }
        )
    }

    // ==================== Framework Detection ====================

    fun detectFramework(): FrameworkInfo? {
        val composerJson = readComposerJson() ?: return null
        val require = composerJson.getAsJsonObject("require") ?: return null
        val packages = require.keySet()

        return when {
            "laravel/framework" in packages -> buildLaravelInfo(require)
            "symfony/framework-bundle" in packages -> buildSymfonyInfo(require)
            "roots/wordpress" in packages || "johnpbloch/wordpress" in packages -> buildWordPressInfo()
            "yiisoft/yii2" in packages -> buildYiiInfo()
            "cakephp/cakephp" in packages -> buildCakePHPInfo()
            "codeigniter4/framework" in packages -> buildCodeIgniterInfo()
            "slim/slim" in packages -> buildSlimInfo()
            else -> null
        }
    }

    private fun buildLaravelInfo(require: JsonObject): FrameworkInfo {
        val version = require.get("laravel/framework")?.asString ?: ""
        return FrameworkInfo(
            name = "Laravel",
            version = version,
            detected = true,
            quickActions = listOf(
                FrameworkCommand("Serve", "php artisan serve", "Server"),
                FrameworkCommand("Migrate", "php artisan migrate", "Database"),
                FrameworkCommand("Seed", "php artisan db:seed", "Database"),
                FrameworkCommand("Fresh Migrate", "php artisan migrate:fresh --seed", "Database"),
                FrameworkCommand("Clear Cache", "php artisan cache:clear", "Cache"),
                FrameworkCommand("Optimize", "php artisan optimize", "Cache"),
                FrameworkCommand("Queue Work", "php artisan queue:work", "Queue"),
                FrameworkCommand("Tinker", "php artisan tinker", "Console")
            ),
            commands = listOf(
                FrameworkCommand("make:model", "php artisan make:model", "Make", "Create a new Eloquent model"),
                FrameworkCommand("make:controller", "php artisan make:controller", "Make", "Create a new controller"),
                FrameworkCommand("make:migration", "php artisan make:migration", "Make", "Create a new migration"),
                FrameworkCommand("make:seeder", "php artisan make:seeder", "Make", "Create a new seeder"),
                FrameworkCommand("make:factory", "php artisan make:factory", "Make", "Create a new factory"),
                FrameworkCommand("make:middleware", "php artisan make:middleware", "Make", "Create a new middleware"),
                FrameworkCommand("make:request", "php artisan make:request", "Make", "Create a new form request"),
                FrameworkCommand("make:resource", "php artisan make:resource", "Make", "Create a new API resource"),
                FrameworkCommand("make:event", "php artisan make:event", "Make", "Create a new event"),
                FrameworkCommand("make:listener", "php artisan make:listener", "Make", "Create a new listener"),
                FrameworkCommand("make:job", "php artisan make:job", "Make", "Create a new job"),
                FrameworkCommand("make:mail", "php artisan make:mail", "Make", "Create a new mail"),
                FrameworkCommand("make:notification", "php artisan make:notification", "Make", "Create a new notification"),
                FrameworkCommand("make:policy", "php artisan make:policy", "Make", "Create a new policy"),
                FrameworkCommand("make:provider", "php artisan make:provider", "Make", "Create a new service provider"),
                FrameworkCommand("make:command", "php artisan make:command", "Make", "Create a new Artisan command"),
                FrameworkCommand("make:test", "php artisan make:test", "Make", "Create a new test"),
                FrameworkCommand("migrate:rollback", "php artisan migrate:rollback", "Database", "Rollback last migration"),
                FrameworkCommand("migrate:status", "php artisan migrate:status", "Database", "Show migration status"),
                FrameworkCommand("route:list", "php artisan route:list", "Debug", "List all routes"),
                FrameworkCommand("config:cache", "php artisan config:cache", "Cache", "Cache configuration"),
                FrameworkCommand("config:clear", "php artisan config:clear", "Cache", "Clear configuration cache"),
                FrameworkCommand("view:cache", "php artisan view:cache", "Cache", "Cache views"),
                FrameworkCommand("view:clear", "php artisan view:clear", "Cache", "Clear view cache"),
                FrameworkCommand("cache:clear", "php artisan cache:clear", "Cache", "Clear application cache"),
                FrameworkCommand("queue:restart", "php artisan queue:restart", "Queue", "Restart queue workers"),
                FrameworkCommand("queue:failed", "php artisan queue:failed", "Queue", "List failed jobs"),
                FrameworkCommand("storage:link", "php artisan storage:link", "Setup", "Create storage symlink")
            )
        )
    }

    private fun buildSymfonyInfo(require: JsonObject): FrameworkInfo {
        val version = require.get("symfony/framework-bundle")?.asString ?: ""
        return FrameworkInfo(
            name = "Symfony",
            version = version,
            detected = true,
            quickActions = listOf(
                FrameworkCommand("Serve", "symfony server:start", "Server"),
                FrameworkCommand("Migrate", "php bin/console doctrine:migrations:migrate", "Database"),
                FrameworkCommand("Clear Cache", "php bin/console cache:clear", "Cache"),
                FrameworkCommand("Debug Router", "php bin/console debug:router", "Debug"),
                FrameworkCommand("Diff Migration", "php bin/console doctrine:migrations:diff", "Database"),
                FrameworkCommand("Warmup Cache", "php bin/console cache:warmup", "Cache")
            ),
            commands = listOf(
                FrameworkCommand("make:controller", "php bin/console make:controller", "Make", "Create a new controller"),
                FrameworkCommand("make:entity", "php bin/console make:entity", "Make", "Create a new entity"),
                FrameworkCommand("make:form", "php bin/console make:form", "Make", "Create a new form"),
                FrameworkCommand("make:migration", "php bin/console make:migration", "Make", "Create a migration"),
                FrameworkCommand("make:command", "php bin/console make:command", "Make", "Create a new command"),
                FrameworkCommand("make:subscriber", "php bin/console make:subscriber", "Make", "Create an event subscriber"),
                FrameworkCommand("make:twig-extension", "php bin/console make:twig-extension", "Make", "Create a Twig extension"),
                FrameworkCommand("make:voter", "php bin/console make:voter", "Make", "Create a new voter"),
                FrameworkCommand("debug:container", "php bin/console debug:container", "Debug", "List services"),
                FrameworkCommand("debug:event-dispatcher", "php bin/console debug:event-dispatcher", "Debug", "List event listeners"),
                FrameworkCommand("doctrine:schema:update", "php bin/console doctrine:schema:update --force", "Database", "Update schema"),
                FrameworkCommand("messenger:consume", "php bin/console messenger:consume", "Messenger", "Consume messages"),
                FrameworkCommand("messenger:failed:show", "php bin/console messenger:failed:show", "Messenger", "Show failed messages"),
                FrameworkCommand("assets:install", "php bin/console assets:install", "Assets", "Install assets"),
                FrameworkCommand("translation:extract", "php bin/console translation:extract", "Translation", "Extract translations")
            )
        )
    }

    private fun buildWordPressInfo(): FrameworkInfo {
        return FrameworkInfo(
            name = "WordPress",
            detected = true,
            quickActions = listOf(
                FrameworkCommand("Serve", "wp server", "Server"),
                FrameworkCommand("Core Update", "wp core update", "Core"),
                FrameworkCommand("Plugin List", "wp plugin list", "Plugins"),
                FrameworkCommand("Theme List", "wp theme list", "Themes")
            ),
            commands = listOf(
                FrameworkCommand("plugin:install", "wp plugin install", "Plugins", "Install a plugin"),
                FrameworkCommand("plugin:activate", "wp plugin activate", "Plugins", "Activate a plugin"),
                FrameworkCommand("theme:install", "wp theme install", "Themes", "Install a theme"),
                FrameworkCommand("theme:activate", "wp theme activate", "Themes", "Activate a theme"),
                FrameworkCommand("db:export", "wp db export", "Database", "Export database"),
                FrameworkCommand("db:import", "wp db import", "Database", "Import database"),
                FrameworkCommand("cache:flush", "wp cache flush", "Cache", "Flush cache"),
                FrameworkCommand("rewrite:flush", "wp rewrite flush", "Rewrite", "Flush rewrite rules")
            )
        )
    }

    private fun buildYiiInfo(): FrameworkInfo {
        return FrameworkInfo(
            name = "Yii",
            detected = true,
            quickActions = listOf(
                FrameworkCommand("Serve", "php yii serve", "Server"),
                FrameworkCommand("Migrate", "php yii migrate", "Database")
            ),
            commands = listOf(
                FrameworkCommand("migrate:create", "php yii migrate/create", "Database", "Create migration"),
                FrameworkCommand("migrate:down", "php yii migrate/down", "Database", "Revert migration"),
                FrameworkCommand("cache:flush-all", "php yii cache/flush-all", "Cache", "Flush all caches"),
                FrameworkCommand("gii", "php yii gii", "Generator", "Code generator")
            )
        )
    }

    private fun buildCakePHPInfo(): FrameworkInfo {
        return FrameworkInfo(
            name = "CakePHP",
            detected = true,
            quickActions = listOf(
                FrameworkCommand("Serve", "bin/cake server", "Server"),
                FrameworkCommand("Migrate", "bin/cake migrations migrate", "Database")
            ),
            commands = listOf(
                FrameworkCommand("bake:model", "bin/cake bake model", "Bake", "Bake a model"),
                FrameworkCommand("bake:controller", "bin/cake bake controller", "Bake", "Bake a controller"),
                FrameworkCommand("bake:template", "bin/cake bake template", "Bake", "Bake templates"),
                FrameworkCommand("cache:clear_all", "bin/cake cache clear_all", "Cache", "Clear all caches"),
                FrameworkCommand("routes", "bin/cake routes", "Debug", "List routes")
            )
        )
    }

    private fun buildCodeIgniterInfo(): FrameworkInfo {
        return FrameworkInfo(
            name = "CodeIgniter",
            detected = true,
            quickActions = listOf(
                FrameworkCommand("Serve", "php spark serve", "Server"),
                FrameworkCommand("Migrate", "php spark migrate", "Database")
            ),
            commands = listOf(
                FrameworkCommand("make:controller", "php spark make:controller", "Make", "Create a controller"),
                FrameworkCommand("make:model", "php spark make:model", "Make", "Create a model"),
                FrameworkCommand("make:migration", "php spark make:migration", "Make", "Create a migration"),
                FrameworkCommand("make:seeder", "php spark make:seeder", "Make", "Create a seeder"),
                FrameworkCommand("db:seed", "php spark db:seed", "Database", "Run seeders"),
                FrameworkCommand("routes", "php spark routes", "Debug", "List routes")
            )
        )
    }

    private fun buildSlimInfo(): FrameworkInfo {
        return FrameworkInfo(
            name = "Slim",
            detected = true,
            quickActions = listOf(
                FrameworkCommand("Serve", "php -S localhost:8080 -t public", "Server")
            ),
            commands = emptyList()
        )
    }

    fun runFrameworkCommand(command: String): CommandResult {
        val parts = command.split(" ")
        val process = ProcessBuilder(parts)
            .directory(File(project.basePath ?: "."))
            .redirectErrorStream(true)
            .start()

        val output = process.inputStream.bufferedReader().readText()
        val exitCode = process.waitFor()

        return CommandResult(exitCode, output, "")
    }

    // ==================== Licenses ====================

    fun getLicenses(): List<LicenseEntry> {
        val result = commandRunner.runComposerCommand(listOf("licenses", "--format=json"))
        if (result.stdout.isBlank()) return emptyList()

        val restrictiveLicenses = setOf("GPL", "GPL-2.0", "GPL-3.0", "AGPL", "AGPL-3.0", "SSPL", "EUPL")

        return try {
            val json = JsonParser.parseString(result.stdout).asJsonObject
            val deps = json.getAsJsonObject("dependencies") ?: return emptyList()

            deps.entrySet().map { (name, info) ->
                val obj = info.asJsonObject
                val licenseArr = obj.getAsJsonArray("license")
                val licenses = licenseArr?.map { it.asString } ?: emptyList()

                LicenseEntry(
                    packageName = name,
                    license = licenses,
                    isRestrictive = licenses.any { lic ->
                        restrictiveLicenses.any { restricted -> lic.contains(restricted, ignoreCase = true) }
                    }
                )
            }
        } catch (e: Exception) {
            logger.error("Failed to parse licenses", e)
            emptyList()
        }
    }

    // ==================== Repositories ====================

    fun getRepositories(): List<ComposerRepository> {
        val composerJson = readComposerJson() ?: return emptyList()
        val repos = composerJson.getAsJsonArray("repositories") ?: return emptyList()

        return repos.mapNotNull { element ->
            try {
                val obj = element.asJsonObject
                ComposerRepository(
                    type = obj.get("type")?.asString ?: "",
                    url = obj.get("url")?.asString ?: ""
                )
            } catch (_: Exception) {
                null
            }
        }
    }

    fun addRepository(type: String, url: String): Boolean {
        return modifyComposerJson { json ->
            val repos = json.getAsJsonArray("repositories") ?: com.google.gson.JsonArray().also { json.add("repositories", it) }
            val repo = JsonObject()
            repo.addProperty("type", type)
            repo.addProperty("url", url)
            repos.add(repo)
        }
    }

    fun removeRepository(url: String): Boolean {
        return modifyComposerJson { json ->
            val repos = json.getAsJsonArray("repositories") ?: return@modifyComposerJson
            val newRepos = com.google.gson.JsonArray()
            repos.forEach { element ->
                val obj = element.asJsonObject
                if (obj.get("url")?.asString != url) {
                    newRepos.add(element)
                }
            }
            json.add("repositories", newRepos)
        }
    }

    // ==================== Suggests ====================

    fun getSuggests(): List<SuggestedPackage> {
        val composerJson = readComposerJson() ?: return emptyList()
        val suggests = composerJson.getAsJsonObject("suggest") ?: return emptyList()
        val installedPackages = getInstalledPackageNames()

        return suggests.entrySet().map { (name, reason) ->
            SuggestedPackage(
                name = name,
                reason = reason.asString,
                isInstalled = name in installedPackages
            )
        }
    }

    private fun getInstalledPackageNames(): Set<String> {
        val composerJson = readComposerJson() ?: return emptySet()
        val names = mutableSetOf<String>()

        composerJson.getAsJsonObject("require")?.keySet()?.let { names.addAll(it) }
        composerJson.getAsJsonObject("require-dev")?.keySet()?.let { names.addAll(it) }

        return names
    }

    // ==================== Stability ====================

    fun getStabilityConfig(): StabilityConfig {
        val composerJson = readComposerJson() ?: return StabilityConfig()
        return StabilityConfig(
            minimumStability = composerJson.get("minimum-stability")?.asString ?: "stable",
            preferStable = composerJson.get("prefer-stable")?.asBoolean ?: true
        )
    }

    fun setStability(minimumStability: String, preferStable: Boolean): Boolean {
        return modifyComposerJson { json ->
            json.addProperty("minimum-stability", minimumStability)
            json.addProperty("prefer-stable", preferStable)
        }
    }

    // ==================== Why / Why-Not ====================

    fun why(packageName: String): CommandResult {
        return commandRunner.runComposerCommand(listOf("why", packageName))
    }

    fun whyNot(packageName: String, version: String): CommandResult {
        return commandRunner.runComposerCommand(listOf("why-not", packageName, version))
    }

    // ==================== Bump ====================

    fun bump(dryRun: Boolean = false): CommandResult {
        val args = mutableListOf("bump")
        if (dryRun) args.add("--dry-run")
        return commandRunner.runComposerCommand(args)
    }

    // ==================== Laravel Extras ====================

    fun getLaravelExtra(): LaravelExtra {
        val composerJson = readComposerJson() ?: return LaravelExtra()
        val extra = composerJson.getAsJsonObject("extra") ?: return LaravelExtra()
        val laravel = extra.getAsJsonObject("laravel") ?: return LaravelExtra()

        val dontDiscover = laravel.getAsJsonArray("dont-discover")?.map { it.asString } ?: emptyList()
        val providers = laravel.getAsJsonArray("providers")?.map { it.asString } ?: emptyList()

        val aliasesObj = laravel.getAsJsonObject("aliases")
        val aliases = aliasesObj?.entrySet()?.associate { it.key to it.value.asString } ?: emptyMap()

        return LaravelExtra(
            dontDiscover = dontDiscover,
            providers = providers,
            aliases = aliases
        )
    }

    fun addDontDiscover(packageName: String): Boolean {
        return modifyLaravelExtra { laravel ->
            val arr = laravel.getAsJsonArray("dont-discover") ?: com.google.gson.JsonArray().also { laravel.add("dont-discover", it) }
            arr.add(packageName)
        }
    }

    fun removeDontDiscover(packageName: String): Boolean {
        return modifyLaravelExtra { laravel ->
            val arr = laravel.getAsJsonArray("dont-discover") ?: return@modifyLaravelExtra
            val newArr = com.google.gson.JsonArray()
            arr.forEach { if (it.asString != packageName) newArr.add(it) }
            laravel.add("dont-discover", newArr)
        }
    }

    fun addLaravelProvider(provider: String): Boolean {
        return modifyLaravelExtra { laravel ->
            val arr = laravel.getAsJsonArray("providers") ?: com.google.gson.JsonArray().also { laravel.add("providers", it) }
            arr.add(provider)
        }
    }

    fun removeLaravelProvider(provider: String): Boolean {
        return modifyLaravelExtra { laravel ->
            val arr = laravel.getAsJsonArray("providers") ?: return@modifyLaravelExtra
            val newArr = com.google.gson.JsonArray()
            arr.forEach { if (it.asString != provider) newArr.add(it) }
            laravel.add("providers", newArr)
        }
    }

    fun addLaravelAlias(alias: String, className: String): Boolean {
        return modifyLaravelExtra { laravel ->
            val aliases = laravel.getAsJsonObject("aliases") ?: JsonObject().also { laravel.add("aliases", it) }
            aliases.addProperty(alias, className)
        }
    }

    fun removeLaravelAlias(alias: String): Boolean {
        return modifyLaravelExtra { laravel ->
            laravel.getAsJsonObject("aliases")?.remove(alias)
        }
    }

    private fun modifyLaravelExtra(action: (JsonObject) -> Unit): Boolean {
        return modifyComposerJson { json ->
            val extra = json.getAsJsonObject("extra") ?: JsonObject().also { json.add("extra", it) }
            val laravel = extra.getAsJsonObject("laravel") ?: JsonObject().also { extra.add("laravel", it) }
            action(laravel)
        }
    }

    // ==================== Utility ====================

    fun getComposerJsonPath(): String? {
        val basePath = project.basePath ?: return null
        val file = File(basePath, "composer.json")
        return if (file.exists()) file.absolutePath else null
    }

    fun hasComposerJson(): Boolean {
        return getComposerJsonPath() != null
    }

    fun isComposerAvailable(): Boolean {
        return commandRunner.isComposerAvailable()
    }

    private fun readComposerJson(): JsonObject? {
        val path = getComposerJsonPath() ?: return null
        return try {
            val content = File(path).readText()
            JsonParser.parseString(content).asJsonObject
        } catch (e: Exception) {
            logger.error("Failed to read composer.json", e)
            null
        }
    }

    private fun readComposerLock(): JsonObject? {
        val basePath = project.basePath ?: return null
        val file = File(basePath, "composer.lock")
        if (!file.exists()) return null

        return try {
            val content = file.readText()
            JsonParser.parseString(content).asJsonObject
        } catch (e: Exception) {
            logger.error("Failed to read composer.lock", e)
            null
        }
    }

    private fun modifyComposerJson(action: (JsonObject) -> Unit): Boolean {
        val path = getComposerJsonPath() ?: return false
        return try {
            val content = File(path).readText()
            val json = JsonParser.parseString(content).asJsonObject
            action(json)
            File(path).writeText(gson.toJson(json))
            true
        } catch (e: Exception) {
            logger.error("Failed to modify composer.json", e)
            false
        }
    }
}
