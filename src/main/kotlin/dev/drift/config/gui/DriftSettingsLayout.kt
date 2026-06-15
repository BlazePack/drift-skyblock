package dev.drift.config.gui

/**
 * Layout metrics from Lovable [DriftSettings.tsx] (Tailwind → pixels at 1:1).
 */
object DriftSettingsLayout {
    val sectionTitles = listOf(
        "Display",
        "Automation",
        "Strategy",
        "Enchant Metadata",
        "Status",
    )

    const val TITLE = "Drift · Lowballing"
    const val SUBTITLE = "SkyBlock trading assistant"

    const val FOOTER_LEFT = "Click toggles · +/− stepper · ‹ › cycle enum"
    const val FOOTER_RIGHT = "ESC to close"

    /** Section body when no settings are registered yet. */
    const val EMPTY_SECTION_BODY = 8

    /** Status section inner area (badge row placeholder). */
    const val STATUS_BODY = 34

    fun sectionHeight(rowCount: Int, isStatus: Boolean = false): Int {
        if (isStatus) {
            return DriftTheme.SECTION_HEADER_H + DriftTheme.SECTION_PAD + STATUS_BODY + DriftTheme.SECTION_PAD
        }
        val body = if (rowCount == 0) EMPTY_SECTION_BODY else rowCount * DriftTheme.ROW_H
        return DriftTheme.SECTION_HEADER_H + DriftTheme.SECTION_PAD * 2 + body
    }

    fun panelHeight(): Int {
        var h = DriftTheme.HEADER_H + DriftTheme.CONTENT_PAD * 2 + DriftTheme.FOOTER_H
        for ((index, _) in sectionTitles.withIndex()) {
            h += sectionHeight(0, isStatus = index == sectionTitles.lastIndex)
            if (index < sectionTitles.lastIndex) h += DriftTheme.SECTION_GAP
        }
        return h
    }
}
