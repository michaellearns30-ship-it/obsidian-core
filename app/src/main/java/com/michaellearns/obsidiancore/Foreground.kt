package com.michaellearns.obsidiancore

/**
 * Counts how many Obsidian Core screens are on screen. Polling runs only while
 * that count is above zero, so it stops when the app goes to the background.
 */
object Foreground {
    private var count = 0

    var onAllHidden: (() -> Unit)? = null

    fun enter() {
        count++
    }

    fun leave() {
        count--
        if (count <= 0) {
            count = 0
            onAllHidden?.invoke()
        }
    }
}
