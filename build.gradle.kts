plugins {
    id("java")
    id("org.jetbrains.kotlin.jvm") version "1.9.25"
    id("org.jetbrains.intellij.platform") version "2.5.0"
}

group = providers.gradleProperty("pluginGroup").get()
version = providers.gradleProperty("pluginVersion").get()

repositories {
    mavenCentral()
    intellijPlatform {
        defaultRepositories()
    }
}

dependencies {
    intellijPlatform {
        phpstorm(providers.gradleProperty("platformVersion").get())
        bundledPlugin("com.jetbrains.php")

        // Verifier dependencies — used by the verifyPlugin task
        pluginVerifier()
    }

    implementation("com.google.code.gson:gson:2.10.1")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    testImplementation("junit:junit:4.13.2")
}

kotlin {
    jvmToolchain(17)
}

intellijPlatform {
    pluginConfiguration {
        name = providers.gradleProperty("pluginName")
        version = providers.gradleProperty("pluginVersion")

        ideaVersion {
            sinceBuild = "241"
            untilBuild = "252.*"
        }

        description = """
            <h2>Composer Visual Manager for PhpStorm</h2>
            <p>A visual interface for managing PHP Composer dependencies directly from PhpStorm.</p>
            <ul>
                <li><b>Full dependency table</b> — View all packages with installed/latest versions, update type, security status</li>
                <li><b>Install from anywhere</b> — Packagist, GitHub, or local paths with advanced options</li>
                <li><b>One-click updates</b> — Update individual packages or everything at once</li>
                <li><b>Security auditing</b> — Detect vulnerabilities with composer audit integration</li>
                <li><b>Framework-aware</b> — Auto-detects Laravel, Symfony, WordPress, and more</li>
                <li><b>Project health</b> — Validate composer.json, diagnose issues, check lock file sync</li>
                <li><b>Scripts manager</b> — Run, add, and edit scripts with quick setup for popular tools</li>
                <li><b>License compliance</b> — Spot restrictive licenses across all dependencies</li>
            </ul>
        """.trimIndent()

        changeNotes = """
            <h3>1.1.2</h3>
            <ul>
                <li>Replace deprecated <code>TextFieldWithBrowseButton.addBrowseFolderListener(title, description, project, descriptor)</code> with the modern <code>TextBrowseFolderListener</code> + descriptor-with-title pattern (was scheduled for removal in 2024.3+)</li>
                <li>Replace deprecated <code>ProcessAdapter</code> with <code>ProcessListener</code> (it gained default methods, so the adapter base class is no longer needed)</li>
                <li>Verified Compatible against IntelliJ IDEA 2024.1 through 2025.2 with zero deprecation warnings</li>
            </ul>
            <h3>1.1.1</h3>
            <ul>
                <li>Fix plugin descriptor — remove obsolete <code>com.jetbrains.php.composer</code> dependency (Composer support is now part of the main PHP plugin in PhpStorm 2024.x+)</li>
                <li>Update build to target PhpStorm 2024.2.5 while keeping runtime compatibility back to 2024.1</li>
            </ul>
            <h3>1.0.0</h3>
            <ul>
                <li>Initial release</li>
                <li>Dependency management with install, update, remove, rollback</li>
                <li>Packagist, GitHub, and local path installation</li>
                <li>Security auditing</li>
                <li>Framework detection (Laravel, Symfony, WordPress, and more)</li>
                <li>Scripts management with quick tool setup</li>
                <li>Autoload configuration</li>
                <li>Platform requirements management</li>
                <li>License compliance checking</li>
                <li>Repository and suggests management</li>
            </ul>
        """.trimIndent()

        vendor {
            name = "Yousef Kadah"
            url = "https://github.com/yousefkadah"
        }
    }

    signing {
        // Configure signing credentials for JetBrains Marketplace publishing
        // certificateChain = providers.environmentVariable("CERTIFICATE_CHAIN")
        // privateKey = providers.environmentVariable("PRIVATE_KEY")
        // password = providers.environmentVariable("PRIVATE_KEY_PASSWORD")
    }

    publishing {
        // token = providers.environmentVariable("PUBLISH_TOKEN")
    }

    pluginVerification {
        ides {
            ide(org.jetbrains.intellij.platform.gradle.IntelliJPlatformType.IntellijIdeaUltimate, "2024.1.7")
            ide(org.jetbrains.intellij.platform.gradle.IntelliJPlatformType.IntellijIdeaUltimate, "2024.2.6")
            ide(org.jetbrains.intellij.platform.gradle.IntelliJPlatformType.IntellijIdeaUltimate, "2024.3.7.1")
            ide(org.jetbrains.intellij.platform.gradle.IntelliJPlatformType.IntellijIdeaUltimate, "2025.1.7.1")
            ide(org.jetbrains.intellij.platform.gradle.IntelliJPlatformType.IntellijIdeaUltimate, "2025.2.6.2")
        }
    }
}

tasks {
    wrapper {
        gradleVersion = "8.10"
    }

    test {
        useJUnit()
    }
}
