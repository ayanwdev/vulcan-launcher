package dev.vulcanlauncher.settings

import android.view.View
import dev.vulcanlauncher.R
import dev.vulcanlauncher.SettingsActivity
import dev.vulcanlauncher.applyChoice
import dev.vulcanlauncher.model.choiceName
import dev.vulcanlauncher.model.choiceOf
import dev.vulcanlauncher.ui.text

/**
 * Search settings UI (docs/SETTINGS-PATTERNS.md): [searchEngineRow] is inline wrapping choice chips for all 7 search
 * engines, with AA-readable gating when Web search is turned off.
 */
fun SettingsActivity.searchEngineRow(): View {
    val c = choiceOf("searchEngine")!!
    val webOn = looks.on("webSearch")
    val options = c.values.indices.map { choiceName(c, it) }
    val chosen = c.values.indexOf(looks[c]).coerceAtLeast(0)
    val gateNote = if (!webOn) text(getString(R.string.search_engine_unused), 13f, m3.onSurfaceVariant) else null
    return wrappingChipsRow(
            title = getString(c.title),
            options = options,
            chosen = chosen,
            enabled = webOn,
            footer = gateNote,
        ) { i ->
            applyChoice(c, c.values[i])
            changed(c.reload)
        }
        .apply {
            if (!webOn) applyGatedRowStyle(this)
            tag = c.key
        }
}
