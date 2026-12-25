package com.github.zero9178.mlirods

import com.intellij.driver.client.Driver
import com.intellij.driver.client.service
import com.intellij.driver.sdk.invokeAction
import com.intellij.driver.sdk.singleProject
import com.intellij.driver.sdk.ui.components.UiComponent
import com.intellij.driver.sdk.ui.components.common.ideFrame
import com.intellij.driver.sdk.ui.components.elements.accessibleComboBox
import com.intellij.driver.sdk.ui.components.elements.textField
import com.intellij.driver.sdk.ui.components.settings.settingsDialog
import com.intellij.driver.sdk.waitFor
import com.intellij.ide.starter.driver.engine.runIdeWithDriver
import com.intellij.ide.starter.models.IdeInfo
import com.intellij.ide.starter.runner.startIdeWithoutProject
import com.intellij.tools.ide.starter.product.idea.ultimate.IdeaUltimate
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import javax.swing.JComboBox
import javax.swing.JTextField
import kotlin.io.path.*
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * Tests that TableGen files are given the include paths of compilation commands specified by the user on the settings
 * page, in an IDE that has neither support for CMake nor for compilation databases.
 *
 * The providers for these are tested by the 'clionTest' task instead: CLion does not start without a license.
 */
@OptIn(ExperimentalPathApi::class)
class CompilationCommandsProviderTest {

    @Test
    fun userSpecifiedFile(): Unit = TestDisplay.open().use { display ->
        val directory = Path(System.getProperty("integration.test.dir")).resolve("projects/userSpecifiedFile")
        directory.deleteRecursively()
        val home = directory.resolve("project").createDirectories()
        val includes = home.resolve("include").createDirectories()
        val root = home.resolve("root.td").apply { writeText("class Root;\n") }
        // Neither has the default name nor is part of the project, as is the case for many build directories.
        val commands = directory.resolve("build").createDirectories().resolve("commands.yml")
        commands.writeText(
            """
            --- !FileInfo:
              filepath: "${root.invariantSeparatorsPathString}"
              includes: "${includes.invariantSeparatorsPathString}"

            """.trimIndent()
        )

        newIdeContext("userSpecifiedFile", IdeInfo.IdeaUltimate, home, display)
            .runIdeWithDriver(commandLine = ::startIdeWithoutProject, runTimeout = 10.minutes)
            .useDriverAndCloseIde {
                assertTrue(service<ProjectOpener>().open(home.pathString)) { "failed to open project" }

                val access = service<CompilationCommandsAccess>(singleProject())
                assertEquals("", access.getIncludePaths(root.pathString))

                inSettings {
                    provider.waitOneText("Detect automatically")
                    // Settings are only shown for the provider they belong to.
                    assertTrue(path.notPresent())
                    provider.selectItem("File")
                    assertTrue(path.getLocationOnScreen().y > provider.getLocationOnScreen().y)
                    path.text = commands.pathString
                }
                waitFor("'root.td' to have include paths", 3.minutes, 1.seconds) {
                    access.getIncludePaths(root.pathString) == includes.invariantSeparatorsPathString
                }

                inSettings {
                    provider.waitOneText("File")
                    assertEquals(commands.pathString, path.text)
                }
            }
    }

    /**
     * Performs [action] on the settings page of the plugin and confirms the settings.
     */
    private fun Driver.inSettings(action: UiComponent.() -> Unit) = ideFrame {
        // The project is otherwise taken from the focused window, of which there is none without a window manager.
        driver.invokeAction("ShowSettings", now = false, component = component)
        settingsDialog {
            openTreeSettingsSection("Languages & Frameworks", "TableGen")
            content(action)
            okButton.click()
            waitNotFound()
        }
    }

    private val UiComponent.provider
        get() = accessibleComboBox { and(byType(JComboBox::class.java), byAccessibleName("Compilation commands:")) }

    private val UiComponent.path
        get() = textField { and(byType(JTextField::class.java), byAccessibleName("Path:")) }
}
