package com.yousefkadah.composermanager.services

import com.intellij.execution.configurations.GeneralCommandLine
import com.intellij.execution.process.OSProcessHandler
import com.intellij.execution.process.ProcessAdapter
import com.intellij.execution.process.ProcessEvent
import com.intellij.execution.process.ProcessOutputTypes
import com.intellij.openapi.diagnostic.Logger
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.Key
import com.yousefkadah.composermanager.model.CommandResult
import java.io.File
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

class CommandRunnerService(private val project: Project) {

    private val logger = Logger.getInstance(CommandRunnerService::class.java)

    fun runComposerCommand(
        args: List<String>,
        workingDir: String? = null,
        timeoutSeconds: Long = 120
    ): CommandResult {
        val composerPath = findComposerPath() ?: return CommandResult(
            exitCode = 1,
            stdout = "",
            stderr = "Composer not found. Please install Composer or configure its path."
        )

        val dir = workingDir ?: project.basePath ?: return CommandResult(
            exitCode = 1,
            stdout = "",
            stderr = "No working directory available."
        )

        val fullArgs = mutableListOf(composerPath) + args + listOf("--no-interaction", "--no-ansi")

        val commandLine = GeneralCommandLine(fullArgs)
            .withWorkDirectory(File(dir))
            .withEnvironment(System.getenv())
            .withCharset(Charsets.UTF_8)

        logger.info("Running: ${commandLine.commandLineString}")

        val stdout = StringBuilder()
        val stderr = StringBuilder()

        return try {
            val handler = OSProcessHandler(commandLine)
            handler.addProcessListener(object : ProcessAdapter() {
                override fun onTextAvailable(event: ProcessEvent, outputType: Key<*>) {
                    when (outputType) {
                        ProcessOutputTypes.STDOUT -> stdout.append(event.text)
                        ProcessOutputTypes.STDERR -> stderr.append(event.text)
                    }
                }
            })

            handler.startNotify()
            handler.waitFor(timeoutSeconds * 1000)

            val exitCode = handler.exitCode ?: -1
            CommandResult(
                exitCode = exitCode,
                stdout = stdout.toString().trim(),
                stderr = stderr.toString().trim()
            )
        } catch (e: Exception) {
            logger.error("Failed to run composer command", e)
            CommandResult(
                exitCode = 1,
                stdout = "",
                stderr = "Failed to execute command: ${e.message}"
            )
        }
    }

    fun runComposerCommandAsync(
        args: List<String>,
        workingDir: String? = null,
        onOutput: ((String) -> Unit)? = null,
        onComplete: ((CommandResult) -> Unit)? = null
    ): CompletableFuture<CommandResult> {
        return CompletableFuture.supplyAsync {
            val composerPath = findComposerPath() ?: return@supplyAsync CommandResult(
                exitCode = 1,
                stdout = "",
                stderr = "Composer not found."
            )

            val dir = workingDir ?: project.basePath ?: return@supplyAsync CommandResult(
                exitCode = 1,
                stdout = "",
                stderr = "No working directory available."
            )

            val fullArgs = mutableListOf(composerPath) + args + listOf("--no-interaction", "--no-ansi")

            val commandLine = GeneralCommandLine(fullArgs)
                .withWorkDirectory(File(dir))
                .withEnvironment(System.getenv())
                .withCharset(Charsets.UTF_8)

            val stdout = StringBuilder()
            val stderr = StringBuilder()

            try {
                val handler = OSProcessHandler(commandLine)
                handler.addProcessListener(object : ProcessAdapter() {
                    override fun onTextAvailable(event: ProcessEvent, outputType: Key<*>) {
                        when (outputType) {
                            ProcessOutputTypes.STDOUT -> {
                                stdout.append(event.text)
                                onOutput?.invoke(event.text)
                            }
                            ProcessOutputTypes.STDERR -> {
                                stderr.append(event.text)
                            }
                        }
                    }

                    override fun processTerminated(event: ProcessEvent) {
                        val result = CommandResult(
                            exitCode = event.exitCode,
                            stdout = stdout.toString().trim(),
                            stderr = stderr.toString().trim()
                        )
                        onComplete?.invoke(result)
                    }
                })

                handler.startNotify()
                handler.waitFor(120_000)

                CommandResult(
                    exitCode = handler.exitCode ?: -1,
                    stdout = stdout.toString().trim(),
                    stderr = stderr.toString().trim()
                )
            } catch (e: Exception) {
                logger.error("Async composer command failed", e)
                val result = CommandResult(
                    exitCode = 1,
                    stdout = "",
                    stderr = "Failed: ${e.message}"
                )
                onComplete?.invoke(result)
                result
            }
        }
    }

    fun isComposerAvailable(): Boolean {
        return findComposerPath() != null
    }

    private fun findComposerPath(): String? {
        val paths = listOf("composer", "composer.phar")
        val systemPaths = System.getenv("PATH")?.split(File.pathSeparator) ?: emptyList()

        for (cmd in paths) {
            // Check if it's directly available
            try {
                val process = ProcessBuilder(cmd, "--version")
                    .redirectErrorStream(true)
                    .start()
                if (process.waitFor(5, TimeUnit.SECONDS) && process.exitValue() == 0) {
                    return cmd
                }
            } catch (_: Exception) {
            }

            // Check in system paths
            for (dir in systemPaths) {
                val file = File(dir, cmd)
                if (file.exists() && file.canExecute()) {
                    return file.absolutePath
                }
            }
        }

        // Check common locations
        val commonPaths = listOf(
            "/usr/local/bin/composer",
            "/usr/bin/composer",
            "/opt/homebrew/bin/composer",
            "${System.getProperty("user.home")}/.composer/vendor/bin/composer",
            "${System.getProperty("user.home")}/.config/composer/vendor/bin/composer"
        )

        for (path in commonPaths) {
            val file = File(path)
            if (file.exists() && file.canExecute()) {
                return file.absolutePath
            }
        }

        return null
    }
}
