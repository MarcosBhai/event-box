package com.marcosbhai.eventbox

import com.marcosbhai.eventbox.data.OGEventBoxRepository
import com.marcosbhai.eventbox.view.OGEventBoxShakeDetector
import com.marcosbhai.eventbox.viewmodel.OGEventBoxViewModel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Dismissing the box without ending the session, and the shake that brings it back. */
class OGEventBoxHiddenTest {

    private val detector = OGEventBoxShakeDetector()

    @Before
    fun setUp() {
        OGEventBoxRepository.setActiveForTest(true)
        OGEventBoxRepository.clear()
    }

    @After
    fun tearDown() {
        OGEventBoxRepository.clear()
        OGEventBoxRepository.setActiveForTest(false)
    }

    @Test
    fun hidingKeepsRecordingAndShowingOpensThePanel() {
        val vm = OGEventBoxViewModel()
        OGEventBoxRepository.log("before")
        vm.collapse()
        vm.hide()
        assertTrue(vm.isHidden)
        assertTrue(vm.isActive)

        OGEventBoxRepository.log("while_hidden")
        vm.show()
        assertFalse(vm.isHidden)
        assertFalse(vm.isCollapsed)
        assertEquals(listOf("before", "while_hidden"), vm.events.value.map { it.name })
        assertEquals(0, vm.getUnreadCount(vm.events.value))
    }

    @Test
    fun aNewSessionIsNeverHidden() {
        val vm = OGEventBoxViewModel()
        vm.hide()
        vm.resetSessionState()
        assertFalse(vm.isHidden)
    }

    private fun jolt(timeMs: Long) = detector.onSample(30f, 0f, 0f, timeMs)

    @Test
    fun threeQuickJoltsAreAShake() {
        assertFalse(jolt(0))
        assertFalse(jolt(250))
        assertTrue(jolt(500))
        assertFalse(jolt(750)) // Starts counting again.
    }

    @Test
    fun oneLongSwingOrSlowBumpsAreNotAShake() {
        for (t in 0L..80L step 20L) assertFalse(jolt(t))
        detector.reset()
        for (t in 0L..5_000L step 1_000L) assertFalse(jolt(t))
    }

    @Test
    fun restingAndWalkingAreNotAShake() {
        for (t in 0L..5_000L step 20L) {
            assertFalse(detector.onSample(0f, 0f, 9.81f, t))
            assertFalse(detector.onSample(4f, 4f, 15f, t))
        }
    }
}
