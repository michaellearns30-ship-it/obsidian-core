package com.michaellearns.obsidiancore.core

/**
 * Icon size steps (v0.10.0). One choice changes the icon and its label in the
 * home grid, the dock, the drawer and the hidden apps list.
 * NORMAL is the size the launcher used before this setting existed.
 */
enum class IconSize(
    val id: String,
    val label: String,
    val gridIconDp: Int,
    val gridLabelSp: Float,
    val gridHeightDp: Int,
    val drawerIconDp: Int,
    val drawerLabelSp: Float,
    val hiddenIconDp: Int,
    val hiddenLabelSp: Float
) {
    SMALL("small", "Small", 40, 10.0f, 150, 38, 9.5f, 33, 13.5f),
    NORMAL("normal", "Normal", 46, 11.0f, 170, 44, 10.5f, 38, 15.0f),
    LARGE("large", "Large", 52, 12.0f, 184, 50, 11.5f, 43, 16.5f),
    BIGGER("bigger", "Bigger", 57, 13.0f, 194, 56, 12.5f, 48, 18.0f),
    BIGGEST("biggest", "Biggest", 62, 14.0f, 204, 62, 13.5f, 53, 19.5f);

    companion object {
        val DEFAULT = NORMAL

        fun parse(raw: String?): IconSize? {
            val t = raw?.trim() ?: return null
            return values().firstOrNull { it.id.equals(t, ignoreCase = true) || it.label.equals(t, ignoreCase = true) }
        }
    }
}

/** Pure size math for the LOOK section. No Android code. */
object Look {
    const val KEY = "icon_size"

    /** Narrow phone width used for the fit math, in dp. */
    const val NARROW_SCREEN_DP = 360

    /** Left and right padding of the home grid and dock, in dp (12 each side). */
    const val GRID_PAD_DP = 24

    /** Gap between grid cells, in dp. */
    const val GRID_GAP_DP = 4

    /** The fit check uses a 5-column grid; the launcher uses 4 columns today. */
    const val FIT_COLUMNS = 5

    /** A missing or bad stored value falls back to Normal. */
    fun fromString(raw: String?): IconSize = IconSize.parse(raw) ?: IconSize.DEFAULT

    /** Width of one cell in a grid of [columns] columns on a screen of [screenDp] dp. */
    fun cellDp(screenDp: Int, columns: Int): Int {
        if (columns <= 0) return 0
        return (screenDp - GRID_PAD_DP - GRID_GAP_DP * (columns - 1)) / columns
    }

    /**
     * True when a grid of [columns] columns at this icon size fits the screen
     * width with the existing gaps: the icon in a cell is no wider than the cell.
     */
    fun fitsGrid(size: IconSize, screenDp: Int = NARROW_SCREEN_DP, columns: Int = FIT_COLUMNS): Boolean {
        val cell = cellDp(screenDp, columns)
        if (cell <= 0) return false
        return size.gridIconDp <= cell && size.drawerIconDp <= cell
    }
}
