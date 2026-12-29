package com.marcosbhai.eventbox.viewmodel

import android.content.Context
import com.marcosbhai.eventbox.data.OGEventBoxRepository
import com.marcosbhai.eventbox.filter.OGEventBoxGroup
import com.marcosbhai.eventbox.filter.OGEventBoxGroups
import com.marcosbhai.eventbox.filter.OGEventBoxQuery
import com.marcosbhai.eventbox.model.OGEventBoxDebugEvent
import com.marcosbhai.eventbox.model.OGEventBoxPosition
import com.marcosbhai.eventbox.model.OGEventBoxUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * ViewModel managing presentation logic and UI state for OGEventBox.
 */
internal class OGEventBoxViewModel(private val repository: OGEventBoxRepository = OGEventBoxRepository) {

    var anchorX: Float = Float.NaN
    var anchorY: Float = Float.NaN

    /** A session starts with the panel open; it shrinks to the bubble on its own when unused. */
    private var _isCollapsed: Boolean = false
    val isCollapsed: Boolean get() = _isCollapsed

    private var _isPinned: Boolean = false
    val isPinned: Boolean get() = _isPinned

    private var _isHidden: Boolean = false
    /** True after the tester dismissed the box: the session goes on recording without it. */
    val isHidden: Boolean get() = _isHidden

    var lastSeenIndex: Int = 0
    var customPanelHeight: Int? = null

    private var _query: String = ""
    /** Text typed into the search bar. Kept here so it survives the view being re-created. */
    val query: String get() = _query

    private var _isSearchOpen: Boolean = false
    val isSearchOpen: Boolean get() = _isSearchOpen

    private var _isLifecycleHidden: Boolean = false
    /** True while the filter button is on and screen lifecycle events are hidden. */
    val isLifecycleHidden: Boolean get() = _isLifecycleHidden

    private var pausedSnapshot: List<OGEventBoxDebugEvent>? = null
    /** True while the list is frozen; the repository keeps recording underneath. */
    val isPaused: Boolean get() = pausedSnapshot != null

    /** Log indexes marking the screen groups the tester collapsed; see [OGEventBoxGroups]. */
    @Volatile
    private var collapsedGroups: Set<Int> = emptySet()
    private var collapsedBeforeClear: Set<Int> = emptySet()

    /** True when the search query is hiding some entries. */
    val isFiltering: Boolean get() = _query.isNotBlank()

    private val _uiState = MutableStateFlow(OGEventBoxUiState(isCollapsed = false))
    val uiState: StateFlow<OGEventBoxUiState> = _uiState.asStateFlow()

    val events: StateFlow<List<OGEventBoxDebugEvent>> get() = repository.events
    val isActive: Boolean get() = repository.isActive
    val isActiveFlow: StateFlow<Boolean> get() = repository.isActiveFlow

    /** Entries dropped from the top of the log because it was full. */
    val droppedCount: Int get() = repository.droppedCount
    val maxEvents: Int get() = repository.maxEvents

    fun resetSessionState() {
        anchorX = Float.NaN
        anchorY = Float.NaN
        _isCollapsed = false
        _isPinned = false
        _isHidden = false
        lastSeenIndex = 0
        customPanelHeight = null
        resetSearch()
        pausedSnapshot = null
        _isLifecycleHidden = false
        collapsedGroups = emptySet()
        collapsedBeforeClear = emptySet()
        updateUiState()
    }

    fun collapse() {
        if (_isCollapsed) return
        _isCollapsed = true
        lastSeenIndex = repository.events.value.lastOrNull()?.index ?: 0
        updateUiState()
    }

    fun expand() {
        if (!_isCollapsed) return
        _isCollapsed = false
        lastSeenIndex = repository.events.value.lastOrNull()?.index ?: 0
        updateUiState()
    }

    fun togglePin(): Boolean {
        _isPinned = !_isPinned
        updateUiState()
        return _isPinned
    }

    /** Numbering restarts after a clear, so nothing may keep pointing at the old entries. */
    fun onLogCleared() {
        lastSeenIndex = 0
        collapsedGroups = emptySet()
    }

    fun clearEvents() {
        repository.clear()
        onLogCleared()
        resetSearch()
        // A paused list would keep showing the cleared entries, so clearing also resumes.
        pausedSnapshot = null
        updateUiState()
    }

    /** Clears the log and returns what was removed, for [undoClear]. Call [commitClear] once the undo expires. */
    fun clearEventsUndoable(): OGEventBoxRepository.ClearedLog {
        val cleared = repository.clearUndoable()
        collapsedBeforeClear = collapsedGroups
        onLogCleared()
        resetSearch()
        pausedSnapshot = null
        updateUiState()
        return cleared
    }

    fun undoClear(cleared: OGEventBoxRepository.ClearedLog) {
        repository.restore(cleared)
        collapsedGroups = collapsedBeforeClear
        lastSeenIndex = repository.events.value.lastOrNull()?.index ?: 0
        updateUiState()
    }

    fun commitClear() = repository.commitClear()

    fun setQuery(text: String) {
        if (_query == text) return
        _query = text
        updateUiState()
    }

    fun openSearch() {
        if (_isSearchOpen) return
        _isSearchOpen = true
        updateUiState()
    }

    /** Closes the search bar and drops the query, so nothing stays hidden unseen. */
    fun closeSearch() {
        if (!_isSearchOpen && !isFiltering) return
        resetSearch()
        updateUiState()
    }

    fun toggleLifecycleFilter() {
        _isLifecycleHidden = !_isLifecycleHidden
        updateUiState()
    }

    /** Freezes the list on what is shown now. New events keep being recorded. */
    fun pause() {
        if (pausedSnapshot != null) return
        pausedSnapshot = repository.events.value
        updateUiState()
    }

    fun resume() {
        if (pausedSnapshot == null) return
        pausedSnapshot = null
        updateUiState()
    }

    /** Entries recorded since [pause]; 0 while not paused. */
    fun newSincePause(events: List<OGEventBoxDebugEvent>): Int {
        val snapshot = pausedSnapshot ?: return 0
        val lastIndex = snapshot.lastOrNull()?.index ?: 0
        val repeatsBefore = snapshot.lastOrNull()?.repeatCount ?: 0
        return events.sumOf { event ->
            when {
                event.index > lastIndex -> event.repeatCount
                event.index == lastIndex -> (event.repeatCount - repeatsBefore).coerceAtLeast(0)
                else -> 0
            }
        }
    }

    /**
     * What the list shows: the paused snapshot (or the live [events]) narrowed by the search
     * query and the lifecycle filter. The unread badge never uses this.
     */
    fun visibleEvents(events: List<OGEventBoxDebugEvent>): List<OGEventBoxDebugEvent> {
        val matched = OGEventBoxQuery.apply(pausedSnapshot ?: events, _query)
        return if (_isLifecycleHidden) matched.filterNot(OGEventBoxQuery::isScreenLifecycle) else matched
    }

    /** [visibleEvents] grouped by screen visit, for the list. */
    fun screenGroups(events: List<OGEventBoxDebugEvent>): List<OGEventBoxGroup> {
        val all = pausedSnapshot ?: events
        collapsedGroups = OGEventBoxGroups.refreshMarks(all, collapsedGroups)
        return OGEventBoxGroups.group(all, visibleEvents(events), collapsedGroups)
    }

    /** Collapses or expands the screen group that holds the entry [eventIndex]. */
    fun toggleScreenGroup(eventIndex: Int) {
        collapsedGroups = OGEventBoxGroups.toggle(pausedSnapshot ?: repository.events.value, collapsedGroups, eventIndex)
    }

    /** Dismisses the box but keeps the session and the log. */
    fun hide() {
        _isHidden = true
        updateUiState()
    }

    /** Brings a dismissed box back with the panel open. */
    fun show() {
        if (!_isHidden) return
        _isHidden = false
        _isCollapsed = false
        lastSeenIndex = repository.events.value.lastOrNull()?.index ?: 0
        updateUiState()
    }

    fun getSavedPosition(context: Context): OGEventBoxPosition? =
        repository.getBubblePosition(context)

    fun persistPosition(context: Context, onRightEdge: Boolean, yRatio: Float) {
        if (!repository.isActive) return
        repository.saveBubblePosition(context, OGEventBoxPosition(onRightEdge, yRatio))
    }

    fun getUnreadCount(eventsList: List<OGEventBoxDebugEvent>): Int {
        return eventsList.count { it.index > lastSeenIndex }
    }

    /** Pause lives in the header, so closing search leaves it alone. */
    private fun resetSearch() {
        _query = ""
        _isSearchOpen = false
    }

    private fun updateUiState() {
        val currentEvents = repository.events.value
        _uiState.value = OGEventBoxUiState(
            events = currentEvents,
            isActive = repository.isActive,
            isCollapsed = _isCollapsed,
            isPinned = _isPinned,
            unreadCount = getUnreadCount(currentEvents),
            remainingMinutes = repository.getContext()?.let { repository.remainingMinutes(it) } ?: 0,
            query = _query,
            visibleEvents = visibleEvents(currentEvents),
            isSearchOpen = _isSearchOpen,
            isPaused = isPaused,
        )
    }
}
