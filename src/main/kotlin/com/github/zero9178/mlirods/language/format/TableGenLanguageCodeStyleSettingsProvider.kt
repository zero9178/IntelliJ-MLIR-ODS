package com.github.zero9178.mlirods.language.format

import com.github.zero9178.mlirods.language.TableGenLanguage
import com.intellij.application.options.CodeStyleAbstractConfigurable
import com.intellij.application.options.CodeStyleAbstractPanel
import com.intellij.application.options.IndentOptionsEditor
import com.intellij.application.options.SmartIndentOptionsEditor
import com.intellij.application.options.TabbedLanguageCodeStylePanel
import com.intellij.psi.codeStyle.*

private const val CODE_SAMPLE = $$"""
    include "mlir/IR/OpBase.td"

    class Base<string mnemonic, list<Trait> traits = []>
        : Op<Test_Dialect, mnemonic, traits>;

    def AddOp : Base<"add", [Pure]> {
      let arguments = (ins AnyTensor:$lhs, AnyTensor:$rhs);
    }
""".trimIndent()

/**
 * Only indents can be configured. Everything else the formatter does follows the style of MLIR.
 */
internal class TableGenLanguageCodeStyleSettingsProvider : LanguageCodeStyleSettingsProvider() {
    override fun getLanguage() = TableGenLanguage.INSTANCE

    override fun getCodeSample(settingsType: SettingsType) = CODE_SAMPLE

    override fun customizeDefaults(
        commonSettings: CommonCodeStyleSettings, indentOptions: CommonCodeStyleSettings.IndentOptions
    ) {
        indentOptions.INDENT_SIZE = 2
        indentOptions.CONTINUATION_INDENT_SIZE = 4
        indentOptions.TAB_SIZE = 2
    }

    override fun getIndentOptionsEditor(): IndentOptionsEditor = SmartIndentOptionsEditor()

    override fun createConfigurable(
        baseSettings: CodeStyleSettings, modelSettings: CodeStyleSettings
    ): CodeStyleConfigurable =
        object : CodeStyleAbstractConfigurable(baseSettings, modelSettings, configurableDisplayName) {
            override fun createPanel(settings: CodeStyleSettings): CodeStyleAbstractPanel =
                object : TabbedLanguageCodeStylePanel(TableGenLanguage.INSTANCE, currentSettings, settings) {
                    override fun initTabs(settings: CodeStyleSettings) = addIndentOptionsTab(settings)
                }
        }
}
