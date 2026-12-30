package io.github.deepakgsingh.dunecompanion

import io.github.deepakgsingh.dunecompanion.DunePlayerColor.*
import io.github.deepakgsingh.dunecompanion.service.saveNames
import io.github.deepakgsingh.dunecompanion.service.saveScores
import io.github.deepakgsingh.dunecompanion.service.startGame
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DuneSetupTest {
    @After fun reset() { Steward.postDune(DuneSession()) }

    private fun session(result: DuneActionResult) = (result as DuneActionResult.Success).session

    @Test fun pickingATakenColourSwapsTheSeatsAndLeavesThePeople() {
        val setup = DuneSetup(players = 4).withName(0, "Naini" to "").copy(firstSeat = 2).withColor(0, RED)
        assertEquals(listOf(RED, GREEN, BLUE, YELLOW), setup.colors)
        assertEquals("Naini", setup.names[0].first)
        val game = session(setup.start(1L))
        assertEquals(BLUE, game.startingFirstPlayer)
        assertEquals("Naini", game.seatName(RED))
    }

    @Test fun aColourOnAHiddenSeatCannotComeBackAsADuplicate() {
        val setup = DuneSetup(players = 3).withColor(0, YELLOW).withPlayers(4)
        assertEquals(4, setup.colors.toSet().size)
        assertEquals(0, setup.copy(firstSeat = 3).withPlayers(3).firstSeat)
    }

    @Test fun teamSeatsFollowTheRules() {
        val setup = DuneSetup(players = 6)
        assertEquals(DUNE_TEAM_SEATS, setup.colors)
        assertNull(setup.colorChoices(0))
        assertNull(setup.colorChoices(3))
        assertEquals(setup, setup.withColor(3, RED))
        val swapped = setup.withColor(1, YELLOW)
        assertTrue(validDuneTeamSeats(swapped.colors))
        assertEquals(YELLOW, swapped.colors[1])
        assertTrue(setup.withName(0, "Sid" to "").withName(4, " sid " to "").start(1L) is DuneActionResult.Error)
    }

    @Test fun comingBackToSetupShowsTheTableBeingPlayed() {
        listOf(
            DuneSetup(players = 3).withColor(1, YELLOW).withName(1, "Aswin" to "Harini").copy(firstSeat = 1),
            DuneSetup(players = 6).withColor(1, GREEN).withName(3, "Elle" to "").copy(firstSeat = 3),
        ).forEach { setup ->
            val back = DuneSetup.from(session(setup.start(1L)))
            assertEquals(setup.colors, back.colors)
            assertEquals(setup.names, back.names)
            assertEquals(setup.firstSeat, back.firstSeat)
            assertFalse(back.shareStats)
        }
    }

    @Test fun aGameCanBeSetUpScoredAndWonOnThePhoneAlone() {
        startGame(DuneSetup(players = 3).withName(0, "Naini" to ""), "device", 1_000L)
        assertEquals("device", Steward.dune.value.statsDeviceId)
        saveNames(mapOf(BLUE to listOf("Nains")))
        assertEquals("Nains", Steward.dune.value.seatName(BLUE))

        // Conflict 5 stops for its scores.
        Steward.postDune(Steward.dune.value.copy(round = 5, phase = DunePhase.COMBAT_COMPLETE))
        assertTrue(Steward.dune.value.checkpointRequired)
        saveScores(mapOf(BLUE to 4, GREEN to 3, RED to 2), final = false, winner = null, tiebreak = null, nowMs = 2_000L)
        assertFalse(Steward.dune.value.checkpointRequired)

        val points = mapOf(BLUE to 10, GREEN to 8, RED to 7)
        assertTrue(saveScores(points, final = true, winner = null, tiebreak = null, nowMs = 3_000L) is DuneActionResult.Error)
        saveScores(points, final = true, winner = BLUE, tiebreak = null, nowMs = 3_000L)
        assertEquals(BLUE, Steward.dune.value.winner)
    }

    @Test fun aNewGameReplacesTheOldOneAndABadOneDoesNot() {
        startGame(DuneSetup(players = 4), null, 1_000L)
        val bad = DuneSetup(players = 6).withName(0, "Sid" to "Sid")
        assertTrue(startGame(bad, null, 2_000L) is DuneActionResult.Error)
        assertEquals(1_000L, Steward.dune.value.liveSessionStartedAtMs)
        startGame(DuneSetup(players = 3), null, 3_000L)
        assertEquals(3, Steward.dune.value.playerColors.size)
        assertEquals(1, Steward.dune.value.round)
    }
}
