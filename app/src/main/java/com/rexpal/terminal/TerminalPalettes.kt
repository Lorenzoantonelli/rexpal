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

    private val graphiteDark = TerminalPalette(
        id = "match_dark",
        name = "Graphite",
        isDark = true,
        background = 0xFF121312.toInt(),
        foreground = 0xFFE6E8E3.toInt(),
        cursor = 0xFFECEEEA.toInt(),
        selectionBg = 0x44DDE2DA,
        ansi16 = intArrayOf(
            0xFF292C29.toInt(), 0xFFFF7B6E.toInt(), 0xFF6CC98B.toInt(), 0xFFF0BA4E.toInt(),
            0xFF7FB0F5.toInt(), 0xFFC79BF2.toInt(), 0xFF62C8D3.toInt(), 0xFFCED2CB.toInt(),
            0xFF7F857D.toInt(), 0xFFFFA59B.toInt(), 0xFF97DDAE.toInt(), 0xFFF8D487.toInt(),
            0xFFA9CAFA.toInt(), 0xFFDBBDF8.toInt(), 0xFF95DCE4.toInt(), 0xFFF7F8F6.toInt(),
        ),
    )

    private val alabasterLight = TerminalPalette(
        id = "alabaster",
        name = "Alabaster Light",
        isDark = false,
        background = 0xFFF7F8F6.toInt(),
        foreground = 0xFF1B1D1B.toInt(),
        cursor = 0xFF151715.toInt(),
        selectionBg = 0x33151715,
        ansi16 = intArrayOf(
            0xFF292C29.toInt(), 0xFFB3302A.toInt(), 0xFF1A7A45.toInt(), 0xFF8F5600.toInt(),
            0xFF1D5FBF.toInt(), 0xFF7A3FB5.toInt(), 0xFF0C6C7C.toInt(), 0xFF555B54.toInt(),
            0xFF6B716A.toInt(), 0xFFC9453D.toInt(), 0xFF238A52.toInt(), 0xFFA06200.toInt(),
            0xFF2F70D0.toInt(), 0xFF8B51C6.toInt(), 0xFF197D8E.toInt(), 0xFF151715.toInt(),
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
        PaletteChoice(MATCH_APP_ID, "Match App", if (appIsDark) graphiteDark else alabasterLight),
        PaletteChoice(obsidian.id, obsidian.name, obsidian),
        PaletteChoice(alabasterLight.id, alabasterLight.name, alabasterLight),
        PaletteChoice(nordic.id, nordic.name, nordic),
        PaletteChoice(gruvboxDark.id, gruvboxDark.name, gruvboxDark),
        PaletteChoice(catppuccinMocha.id, catppuccinMocha.name, catppuccinMocha),
    )

    fun resolve(id: String, appIsDark: Boolean): TerminalPalette = when (id) {
        MATCH_APP_ID -> if (appIsDark) graphiteDark else alabasterLight
        obsidian.id -> obsidian
        alabasterLight.id -> alabasterLight
        nordic.id -> nordic
        gruvboxDark.id -> gruvboxDark
        catppuccinMocha.id -> catppuccinMocha
        else -> if (appIsDark) graphiteDark else alabasterLight
    }
}
