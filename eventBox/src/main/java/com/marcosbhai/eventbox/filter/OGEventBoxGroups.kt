package com.marcosbhai.eventbox.filter

import com.marcosbhai.eventbox.model.OGEventBoxDebugEvent

/** Entries fired back to back on one screen, shown under that screen's title. */
internal data class OGEventBoxGroup(
    /** Screen name, or null for entries logged before any screen was shown (no title). */
    val screen: String?,
    /** Log index of the visit's first entry, whether or not that entry is visible. */
    val firstIndex: Int,
    /** Log index of the visit's newest entry; the last one to be dropped from a full log. */
    val lastIndex: Int,
    /** The entries left after search and filter, never empty. */
    val events: List<OGEventBoxDebugEvent>,
    val isCollapsed: Boolean,
)

internal object OGEventBoxGroups {

    /**
     * Splits [all] into one group per screen visit and keeps the entries [visible] allows.
     * Visits are taken from the whole log, so searching never merges or renames groups.
     * A visit is collapsed when [collapsed] holds the index of any of its entries.
     */
    fun group(
        all: List<OGEventBoxDebugEvent>,
        visible: List<OGEventBoxDebugEvent>,
        collapsed: Set<Int>,
    ): List<OGEventBoxGroup> {
        val visibleIndexes = visible.mapTo(HashSet(visible.size)) { it.index }
        return visits(all).mapNotNull { visit ->
            val shown = visit.filter { it.index in visibleIndexes }
            if (shown.isEmpty()) return@mapNotNull null
            OGEventBoxGroup(
                screen = visit.first().screen,
                firstIndex = visit.first().index,
                lastIndex = visit.last().index,
                events = shown,
                isCollapsed = isCollapsed(visit, collapsed),
            )
        }
    }

    /**
     * Moves each collapsed mark to its visit's newest entry, so a visit stays collapsed while a
     * full log drops its oldest entries. Marks whose entries are all gone are forgotten.
     */
    fun refreshMarks(all: List<OGEventBoxDebugEvent>, collapsed: Set<Int>): Set<Int> {
        if (collapsed.isEmpty()) return collapsed
        return visits(all).filter { isCollapsed(it, collapsed) }.mapTo(HashSet()) { it.last().index }
    }

    /** Opens the visit holding the entry [index] if it is collapsed, else collapses it. */
    fun toggle(all: List<OGEventBoxDebugEvent>, collapsed: Set<Int>, index: Int): Set<Int> {
        val visit = visits(all).firstOrNull { v -> v.any { it.index == index } } ?: return collapsed
        return if (isCollapsed(visit, collapsed)) {
            collapsed - visit.mapTo(HashSet()) { it.index }
        } else {
            collapsed + visit.last().index
        }
    }

    private fun isCollapsed(visit: List<OGEventBoxDebugEvent>, collapsed: Set<Int>) =
        collapsed.isNotEmpty() && visit.first().screen != null && visit.any { it.index in collapsed }

    private fun visits(all: List<OGEventBoxDebugEvent>): List<List<OGEventBoxDebugEvent>> {
        val result = ArrayList<MutableList<OGEventBoxDebugEvent>>()
        for (event in all) {
            val current = result.lastOrNull()
            if (current != null && current.last().screen == event.screen) current += event
            else result += mutableListOf(event)
        }
        return result
    }
}
