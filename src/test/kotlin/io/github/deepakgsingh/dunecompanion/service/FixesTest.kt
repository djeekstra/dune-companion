package io.github.deepakgsingh.dunecompanion.service

import io.github.deepakgsingh.dunecompanion.DUNE_TEAM_SEATS
import io.github.deepakgsingh.dunecompanion.DuneActionResult
import io.github.deepakgsingh.dunecompanion.DunePhase
import io.github.deepakgsingh.dunecompanion.DunePlayerColor.BLUE
import io.github.deepakgsingh.dunecompanion.DunePlayerColor.GREEN
import io.github.deepakgsingh.dunecompanion.DunePlayerColor.RED
import io.github.deepakgsingh.dunecompanion.DuneSession
import io.github.deepakgsingh.dunecompanion.Steward
import io.github.deepakgsingh.dunecompanion.duneSpeechFor
import io.github.deepakgsingh.dunecompanion.startDuneSession
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class FixesTest {
    private val table = listOf(BLUE, GREEN, RED)

    @Before fun start() = Steward.postDune((startDuneSession(table, BLUE, 1_000L) as DuneActionResult.Success).session)
    @After fun reset() = Steward.postDune(DuneSession())

    @Test fun everySpaceIsGivenThenTakenBack() = DuneSpace.entries.forEach { space ->
        val before = Steward.dune.value
        assertTrue(space.cues(before, GREEN).single().let { duneSpeechFor(it.name) } != null)
        assertTrue(toggleSpace(space, GREEN) is DuneActionResult.Success)
        assertTrue(space.heldBy(Steward.dune.value, GREEN))
        assertFalse(space.heldBy(Steward.dune.value, BLUE))
        assertTrue("taking it back is silent", space.cues(Steward.dune.value, GREEN).isEmpty())
        toggleSpace(space, GREEN)
        assertEquals(before, Steward.dune.value)
    }

    @Test fun aRefusedChangeLeavesTheGameAlone() {
        Steward.postDune((startDuneSession(DUNE_TEAM_SEATS, DUNE_TEAM_SEATS[0], 1_000L) as DuneActionResult.Success).session)
        val before = Steward.dune.value
        assertTrue(toggleSpace(DuneSpace.MENTAT, BLUE) is DuneActionResult.Error)
        assertEquals(before, Steward.dune.value)
    }

    @Test fun endingTheRoundWaitsForTheNextConflictOnce() {
        assertTrue(endRound(2_000L) is DuneActionResult.Success)
        assertEquals(DunePhase.WAITING, Steward.dune.value.phase)
        assertTrue(endRound(3_000L) is DuneActionResult.Error)
    }

    @Test fun thereIsOnlySomethingToRepeatDuringAGame() {
        assertTrue(replayCue())
        Steward.postDune(DuneSession())
        assertFalse(replayCue())
    }
}
