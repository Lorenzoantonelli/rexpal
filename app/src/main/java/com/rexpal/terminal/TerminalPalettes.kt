package com.rexpal.terminal

data class TerminalPalette(
    val id: String,
    val name: String,
    val isDark: Boolean,
    val background: Int,
    val foreground: Int,
    val cursor: Int,
    val selectionBg: Int,
    val ansi16: IntArray,
) {
    fun hexColor(argb: Int): String = String.format("#%06X", argb and 0xFFFFFF)

    fun ansiHexList(): List<String> = ansi16.map { hexColor(it) }
}

object TerminalPalettes {
    const val MATCH_APP_ID = "match_app"

    private val slateDark = TerminalPalette(
        id = "match_dark",
        name = "Mineral Slate",
        isDark = true,
        background = 0xFF101318.toInt(),
        foreground = 0xFFE6ECF5.toInt(),
        cursor = 0xFF82B1FF.toInt(),
        selectionBg = 0x554D88FF,
        ansi16 = intArrayOf(
            0xFF1C212A.toInt(), 0xFFF87171.toInt(), 0xFF34D399.toInt(), 0xFFFBBF24.toInt(),
            0xFF60A5FA.toInt(), 0xFFC084FC.toInt(), 0xFF22D3EE.toInt(), 0xFFD2DCEB.toInt(),
            0xFF5A6577.toInt(), 0xFFFCA5A5.toInt(), 0xFF6EE7B7.toInt(), 0xFFFDE68A.toInt(),
            0xFF93C5FD.toInt(), 0xFFD8B4FE.toInt(), 0xFF67E8F9.toInt(), 0xFFF8FAFC.toInt(),
        ),
    )

    private val alabasterLight = TerminalPalette(
        id = "alabaster",
        name = "Alabaster Light",
        isDark = false,
        background = 0xFFFAFBFD.toInt(),
        foreground = 0xFF171C26.toInt(),
        cursor = 0xFF1A56DB.toInt(),
        selectionBg = 0x441A56DB,
        ansi16 = intArrayOf(
            0xFF1F2937.toInt(), 0xFFC53030.toInt(), 0xFF0F7B55.toInt(), 0xFFB45309.toInt(),
            0xFF1A56DB.toInt(), 0xFF7E22CE.toInt(), 0xFF0E7490.toInt(), 0xFF525E70.toInt(),
            0xFF6B7280.toInt(), 0xFFDC2626.toInt(), 0xFF059669.toInt(), 0xFFD97706.toInt(),
            0xFF2563EB.toInt(), 0xFF9333EA.toInt(), 0xFF0891B2.toInt(), 0xFF111827.toInt(),
        ),
    )

    val obsidian = TerminalPalette(
        id = "obsidian",
        name = "Obsidian",
        isDark = true,
        background = 0xFF090B0F.toInt(),
        foreground = 0xFFEBEEF5.toInt(),
        cursor = 0xFF8AB4F8.toInt(),
        selectionBg = 0x555686E1,
        ansi16 = intArrayOf(
            0xFF1A1E26.toInt(), 0xFFFF6B6B.toInt(), 0xFF4ADE80.toInt(), 0xFFFACC15.toInt(),
            0xFF60A5FA.toInt(), 0xFFD087FF.toInt(), 0xFF38BDF8.toInt(), 0xFFD4DAE6.toInt(),
            0xFF525C6D.toInt(), 0xFFFF8E8E.toInt(), 0xFF86EFAC.toInt(), 0xFFFDE047.toInt(),
            0xFF93C5FD.toInt(), 0xFFE2B8FF.toInt(), 0xFF7DD3FC.toInt(), 0xFFFFFFFF.toInt(),
        ),
    )

    val nordic = TerminalPalette(
        id = "nordic",
        name = "Nordic",
        isDark = true,
        background = 0xFF2E3440.toInt(),
        foreground = 0xFFD8DEE9.toInt(),
        cursor = 0xFF88C0D0.toInt(),
        selectionBg = 0x5588C0D0,
        ansi16 = intArrayOf(
            0xFF3B4252.toInt(), 0xFFBF616A.toInt(), 0xFFA3BE8C.toInt(), 0xFFEBCB8B.toInt(),
            0xFF81A1C1.toInt(), 0xFFB48EAD.toInt(), 0xFF88C0D0.toInt(), 0xFFE5E9F0.toInt(),
            0xFF4C566A.toInt(), 0xFFBF616A.toInt(), 0xFFA3BE8C.toInt(), 0xFFEBCB8B.toInt(),
            0xFF81A1C1.toInt(), 0xFFB48EAD.toInt(), 0xFF8FBCBB.toInt(), 0xFFECEFF4.toInt(),
        ),
    )

    val gruvboxDark = TerminalPalette(
        id = "gruvbox",
        name = "Gruvbox Dark",
        isDark = true,
        background = 0xFF1D2021.toInt(),
        foreground = 0xFFEBDBB2.toInt(),
        cursor = 0xFFFABD2F.toInt(),
        selectionBg = 0x55D79921,
        ansi16 = intArrayOf(
            0xFF282828.toInt(), 0xFFCC241D.toInt(), 0xFF98971A.toInt(), 0xFFD79921.toInt(),
            0xFF458588.toInt(), 0xFFB16286.toInt(), 0xFF689D6A.toInt(), 0xFFA89984.toInt(),
            0xFF928374.toInt(), 0xFFFB4934.toInt(), 0xFFB8BB26.toInt(), 0xFFFABD2F.toInt(),
            0xFF83A598.toInt(), 0xFFD3869B.toInt(), 0xFF8EC07C.toInt(), 0xFFEBDBB2.toInt(),
        ),
    )

    val catppuccinMocha = TerminalPalette(
        id = "catppuccin",
        name = "Catppuccin Mocha",
        isDark = true,
        background = 0xFF1E1E2E.toInt(),
        foreground = 0xFFCDD6F4.toInt(),
        cursor = 0xFFF5E0DC.toInt(),
        selectionBg = 0x5589B4FA,
        ansi16 = intArrayOf(
            0xFF45475A.toInt(), 0xFFF38BA8.toInt(), 0xFFA6E3A1.toInt(), 0xFFF9E2AF.toInt(),
            0xFF89B4FA.toInt(), 0xFFF5C2E7.toInt(), 0xFF94E2D5.toInt(), 0xFFBAC2DE.toInt(),
            0xFF585B70.toInt(), 0xFFF38BA8.toInt(), 0xFFA6E3A1.toInt(), 0xFFF9E2AF.toInt(),
            0xFF89B4FA.toInt(), 0xFFF5C2E7.toInt(), 0xFF94E2D5.toInt(), 0xFFA6ADC8.toInt(),
        ),
    )

    data class PaletteChoice(
        val id: String,
        val label: String,
        val preview: TerminalPalette,
    )

    fun choices(appIsDark: Boolean): List<PaletteChoice> = listOf(
        PaletteChoice(MATCH_APP_ID, "Match App", if (appIsDark) slateDark else alabasterLight),
        PaletteChoice(obsidian.id, obsidian.name, obsidian),
        PaletteChoice(alabasterLight.id, alabasterLight.name, alabasterLight),
        PaletteChoice(nordic.id, nordic.name, nordic),
        PaletteChoice(gruvboxDark.id, gruvboxDark.name, gruvboxDark),
        PaletteChoice(catppuccinMocha.id, catppuccinMocha.name, catppuccinMocha),
    )

    fun resolve(id: String, appIsDark: Boolean): TerminalPalette = when (id) {
        MATCH_APP_ID -> if (appIsDark) slateDark else alabasterLight
        obsidian.id -> obsidian
        alabasterLight.id -> alabasterLight
        nordic.id -> nordic
        gruvboxDark.id -> gruvboxDark
        catppuccinMocha.id -> catppuccinMocha
        else -> if (appIsDark) slateDark else alabasterLight
    }
}
