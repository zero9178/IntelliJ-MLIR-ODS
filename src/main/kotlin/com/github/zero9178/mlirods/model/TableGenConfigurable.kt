package com.github.zero9178.mlirods.model

import com.github.zero9178.mlirods.MyBundle
import com.intellij.openapi.components.service
import com.intellij.openapi.options.BoundSearchableConfigurable
import com.intellij.openapi.options.UnnamedConfigurable
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.ComboBox
import com.intellij.openapi.ui.DialogPanel
import com.intellij.ui.dsl.builder.AlignX
import com.intellij.ui.dsl.builder.bindItem
import com.intellij.ui.dsl.builder.panel
import com.intellij.ui.dsl.listCellRenderer.textListCellRenderer
import com.intellij.ui.layout.selectedValueIs

/**
 * Settings page selecting the [TableGenCompilationCommandsProvider] of a project. The settings the selected provider
 * offers, if any, are shown below the selection.
 */
internal class TableGenConfigurable(private val project: Project) : BoundSearchableConfigurable(
    MyBundle.message("tableGen.settings.displayName"), "", "com.github.zero9178.mlirods.settings"
) {
    private var myProviderConfigurables = emptyList<UnnamedConfigurable>()

    override fun createPanel(): DialogPanel {
        val settings = project.service<CompilationCommandsSettings>()
        val providers = CompilationCommands.getProviders()
        val configurables = providers.mapNotNull { provider ->
            provider.createConfigurable(project)?.let { provider to it }
        }
        myProviderConfigurables = configurables.map { it.second }

        return panel {
            lateinit var selection: ComboBox<TableGenCompilationCommandsProvider?>
            row(MyBundle.message("tableGen.settings.provider")) {
                // Null stands for choosing automatically, as does having selected a provider that is not available.
                selection = comboBox(listOf(null) + providers, textListCellRenderer {
                    it?.displayName ?: MyBundle.message("tableGen.settings.provider.automatic")
                }).bindItem(
                    { providers.find { it.id == settings.providerId } },
                    { settings.providerId = it?.id }
                ).comment(MyBundle.message("tableGen.settings.provider.comment")).component
            }

            configurables.forEach { (provider, configurable) ->
                row {
                    cell(configurable.createComponent()!!)
                        .align(AlignX.FILL)
                        .onIsModified { configurable.isModified }
                        .onApply { configurable.apply() }
                        .onReset { configurable.reset() }
                }.visibleIf(selection.selectedValueIs(provider))
            }
        }
    }

    override fun disposeUIResources() {
        super.disposeUIResources()
        myProviderConfigurables.forEach { it.disposeUIResources() }
        myProviderConfigurables = emptyList()
    }
}
