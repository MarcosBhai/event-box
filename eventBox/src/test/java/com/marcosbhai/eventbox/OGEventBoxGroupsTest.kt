package com.marcosbhai.eventbox

import com.marcosbhai.eventbox.data.OGEventBoxRepository
import com.marcosbhai.eventbox.data.OGEventBoxScreenTracker
import com.marcosbhai.eventbox.viewmodel.OGEventBoxViewModel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Collapsing the events of one screen visit by tapping its title. */
class OGEventBoxGroupsTest {

    private val vm = OGEventBoxViewModel()
    private val groups get() = vm.screenGroups(OGEventBoxRepository.events.value)

    @Before
    fun setUp() {
        OGEventBoxRepository.setActiveForTest(true)
        OGEventBoxRepository.detectDuplicates = false
        OGEventBoxRepository.clear()
        OGEventBoxScreenTracker.reset()
    }

    @After
    fun tearDown() {
        OGEventBoxRepository.maxEvents = OGEventBoxRepository.MAX_EVENTS
        OGEventBoxRepository.detectDuplicates = true
        OGEventBoxRepository.clear()
        OGEventBoxRepository.setActiveForTest(false)
        OGEventBoxScreenTracker.reset()
    }

    private fun log(screen: String?, vararg names: String) {
        OGEventBoxScreenTracker.setScreenName(screen)
        names.forEach { OGEventBoxRepository.log(it) }
    }

    @Test
    fun eachScreenVisitIsItsOwnGroup() {
        log("Home", "a", "b")
        log("Cart", "c")
        log("Home", "d")
        assertEquals(listOf("Home", "Cart", "Home"), groups.map { it.screen })
        assertEquals(listOf(1, 3, 4), groups.map { it.firstIndex })

        vm.toggleScreenGroup(1)
        assertEquals(listOf(true, false, false), groups.map { it.isCollapsed })
        vm.toggleScreenGroup(1)
        assertTrue(groups.none { it.isCollapsed })
    }

    @Test
    fun newEventsJoinACollapsedGroup() {
        log("Home", "a")
        vm.toggleScreenGroup(1)
        log("Home", "b")
        assertTrue(groups.single().isCollapsed)
        assertEquals(2, groups.single().events.size)
        vm.toggleScreenGroup(1)
        assertFalse(groups.single().isCollapsed)
    }

    @Test
    fun groupStaysCollapsedWhileTheFullLogDropsItsOldestEntries() {
        OGEventBoxRepository.maxEvents = 10
        log("Home", "a")
        vm.toggleScreenGroup(1)
        repeat(25) {
            log("Home", "e$it")
            assertTrue(groups.single().isCollapsed)
        }
        assertEquals(10, groups.single().events.size)
    }

    @Test
    fun searchKeepsCollapsedStateAndHidesGroupsWithoutMatches() {
        log("Home", "a", "b")
        log("Cart", "b")
        log("Home", "a")
        vm.toggleScreenGroup(4)
        vm.setQuery("a")
        assertEquals(listOf(1, 4), groups.map { it.firstIndex })
        assertEquals(listOf(false, true), groups.map { it.isCollapsed })
    }

    @Test
    fun clearForgetsCollapsedGroupsAndUndoBringsThemBack() {
        log("Home", "a")
        vm.toggleScreenGroup(1)
        val cleared = vm.clearEventsUndoable()
        log("Home", "b")
        assertFalse(groups.single().isCollapsed)
        vm.undoClear(cleared)
        assertTrue(groups.single().isCollapsed)
    }

    @Test
    fun eventsWithoutAScreenCannotBeCollapsed() {
        log(null, "a")
        vm.toggleScreenGroup(1)
        assertFalse(groups.single().isCollapsed)
    }
}
