package com.github.zero9178.mlirods

import com.intellij.openapi.util.SystemInfo
import org.junit.jupiter.api.Assumptions.assumeTrue
import java.io.File

/**
 * Display that tests interacting with the user interface of an IDE show it on.
 *
 * On Linux, this is an X server of its own, unless the user interface was requested to be visible within an X session.
 * The mouse and keyboard input simulated by the tests neither interferes with nor is affected by what the user is
 * doing, and works within a Wayland session, which does not let applications simulate input otherwise.
 *
 * [name] is the value of the 'DISPLAY' environment variable to run the IDE with, or null to use the display of the
 * user's session.
 */
internal class TestDisplay private constructor(val name: String?, private val server: Process?) : AutoCloseable {

    override fun close() {
        server?.destroy()
    }

    companion object {
        private const val RESOLUTION = "1920x1080"

        /**
         * Returns the display to use. It is never visible to the user unless requested. Skips the calling test if the
         * program providing the display is not installed, except for on CI, where the test silently no longer being run
         * would go unnoticed.
         */
        fun open(): TestDisplay {
            if (!SystemInfo.isLinux) return TestDisplay(null, null)

            val isHidden = System.getProperty("integration.test.headless").toBoolean()
            val isWayland = System.getenv("WAYLAND_DISPLAY") != null
            if (!isHidden && !isWayland && System.getenv("DISPLAY") != null) return TestDisplay(null, null)

            val server = if (isHidden || !isWayland)
                listOf("Xvfb", "-screen", "0", "${RESOLUTION}x24", "-nolisten", "tcp")
            else
                // Shows the display as a window within the Wayland session.
                listOf("Xwayland", "-geometry", RESOLUTION, "-nolisten", "tcp")
            if (!isInstalled(server.first())) {
                val message = "'${server.first()}' has to be installed to run tests of the user interface"
                check(System.getenv("CI") == null) { message }
                // Gradle does not output the reason of a test being skipped.
                println("Test skipped: $message")
                assumeTrue(false, message)
            }
            return start(server)
        }

        private fun isInstalled(program: String) = System.getenv("PATH").orEmpty().split(File.pathSeparator)
            .any { File(it, program).canExecute() }

        private fun start(command: List<String>): TestDisplay {
            // Has the server choose a free display and print its number once it accepts connections.
            val server = ProcessBuilder(command + listOf("-displayfd", "1"))
                .redirectError(ProcessBuilder.Redirect.INHERIT).start()
            val number = server.inputStream.bufferedReader().readLine()
                ?: error("'${command.first()}' exited with ${server.waitFor()} instead of opening a display")
            return TestDisplay(":$number", server)
        }
    }
}
