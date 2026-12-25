package com.fares.glass.ui

/** A setting with ordered steps, shown as a slider: [at] runs from 0 (left) to [count] - 1 (right). */
class Level(val at: Int, private val count: Int, private val inverted: Boolean = false, private val cycle: () -> Unit) {
    val fraction: Float get() = at.toFloat() / (count - 1)

    /** One step left (-1) or right (+1). False at either end, so Left can leave the page. */
    fun move(direction: Int): Boolean {
        if (at + direction !in 0 until count) return false
        // The settings only know how to go forward, so going back is a lap minus one.
        val forward = (direction > 0) != inverted
        repeat(if (forward) 1 else count - 1) { cycle() }
        return true
    }
}

/** Row numbers follow ClockSettings.rows(). */
fun clockLevel(row: Int): Level? {
    fun level(at: Int, count: Int, inverted: Boolean = false) = Level(at, count, inverted) { ClockSettings.cycle(row) }
    return when (row) {
        0 -> level(ClockSettings.size, 4)
        3 -> level(ClockSettings.weight, 3)
        8 -> level(ClockSettings.shadow, 5)
        // Stored as 100% first; the slider gets brighter to the right.
        9 -> level(3 - ClockSettings.luminance, 4, inverted = true)
        else -> null
    }
}

/** Row numbers follow DockSettings.rows(). */
fun dockLevel(row: Int): Level? {
    fun level(at: Int, count: Int) = Level(at, count) { DockSettings.cycle(row) }
    return when (row) {
        1 -> level(DockSettings.dockSize, 3)
        2 -> level(DockSettings.dockHeight, 3)
        3 -> level(DockSettings.glass, 3)
        4 -> level(DockSettings.autoHide, 3)
        5 -> level(DockSettings.iconSize, 3)
        8 -> level(DockSettings.zoom, 3)
        9 -> level(DockSettings.appsInDock - DockSettings.MIN_APPS, DockSettings.MAX_APPS - DockSettings.MIN_APPS + 1)
        else -> null
    }
}
