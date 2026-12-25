package com.github.zero9178.mlirods

import com.intellij.driver.client.Remote
import com.intellij.ide.starter.di.di
import com.intellij.ide.starter.ide.IDETestContext
import com.intellij.ide.starter.ide.setProjectTrusted
import com.intellij.ide.starter.models.IdeInfo
import com.intellij.ide.starter.models.TestCase
import com.intellij.ide.starter.path.GlobalPaths
import com.intellij.ide.starter.project.LocalProjectInfo
import com.intellij.ide.starter.runner.Starter
import com.intellij.openapi.util.SystemInfo
import org.kodein.di.DI
import org.kodein.di.bindSingleton
import java.nio.file.Path
import kotlin.io.path.Path

@Remote("com.github.zero9178.mlirods.integration.ProjectOpener", plugin = TEST_PLUGIN_ID)
internal interface ProjectOpener {
    fun open(path: String): Boolean
}

@Remote("com.github.zero9178.mlirods.integration.CompilationCommandsAccess", plugin = TEST_PLUGIN_ID)
internal interface CompilationCommandsAccess {
    fun useFile(path: String)

    fun getIncludePaths(path: String): String
}

private val initializePaths by lazy {
    // The framework places the IDE and everything a run produces below a directory called 'out' within the directory
    // given here. It defaults to the root of the repository, where the IDE this plugin is developed in would go on to
    // index all of it.
    di = DI {
        extend(di)
        bindSingleton<GlobalPaths>(overrides = true) {
            object : GlobalPaths(Path(System.getProperty("integration.test.dir"))) {}
        }
    }
}

/**
 * Returns the context to run [ide] with this plugin, and the one supporting the tests, installed. [name] identifies the
 * test and [projectHome] is the directory of the project it is going to open.
 *
 * Tests interacting with the user interface have to pass the [display] to show it on.
 */
internal fun newIdeContext(name: String, ide: IdeInfo, projectHome: Path, display: TestDisplay? = null): IDETestContext {
    initializePaths
    val testCase = TestCase(ide, LocalProjectInfo(projectHome)).withVersion(System.getProperty("platform.version"))
    return Starter.newContext(name, testCase).apply {
        pluginConfigurator.installPluginFromPath(Path(System.getProperty("path.to.build.plugin")))
        pluginConfigurator.installPluginFromDir(Path(System.getProperty("integration.test.plugin")))
        setProjectTrusted()
        // The plugin does not need anything a subscription is required for. Not having the IDE load these features also
        // makes the tests independent of whether the machine has a license.
        disableUltimateModule()
        // An IDE with a user interface otherwise starts a trial for new users. Doing so loads all plugins requiring a
        // subscription while the test is already running, which closes any dialog it is interacting with.
        removeMigrateConfigAndCreateStubFile()
        // Existing users are greeted by a modal dialog offering a tour of the user interface instead.
        applyVMOptionsPatch { addSystemProperty("ide.experimental.ui.onboarding", false) }
        // The welcome screen is otherwise a project of its own, leaving more than one project open.
        applyVMOptionsPatch { addSystemProperty("idea.welcome.screen.non.modal.enabled", false) }
        // Without any user interface by default. Showing it is of use when debugging the test.
        if (display == null && System.getProperty("integration.test.headless").toBoolean())
            applyVMOptionsPatch { inHeadlessMode() }
        // The display is one of an X server, which the IDE would not use if the user's session is a Wayland one.
        if (display != null && SystemInfo.isLinux) applyVMOptionsPatch {
            addSystemProperty("awt.toolkit.name", "XToolkit")
            // Java otherwise simulates input through the desktop portal of the Wayland session, which first asks the user
            // for permission, rather than through the X server. Unlike being unset, being empty overrides the session's.
            withEnv("WAYLAND_DISPLAY", "")
            display.name?.let { withEnv("DISPLAY", it) }
        }
    }
}
