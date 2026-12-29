package io.github.deepakgsingh.dunecompanion.service

import io.github.deepakgsingh.dunecompanion.DUNE_TEAM_SEATS
import io.github.deepakgsingh.dunecompanion.ClipSpec
import io.github.deepakgsingh.dunecompanion.DUNE_REVEAL_END_CUE
import io.github.deepakgsingh.dunecompanion.DuneActionResult
import io.github.deepakgsingh.dunecompanion.DunePlayerColor
import io.github.deepakgsingh.dunecompanion.DuneSession
import io.github.deepakgsingh.dunecompanion.Steward
import io.github.deepakgsingh.dunecompanion.duneRoundRestoredClips
import io.github.deepakgsingh.dunecompanion.duneSpeechFor
import io.github.deepakgsingh.dunecompanion.endDuneAgentTurn
import io.github.deepakgsingh.dunecompanion.duneTurnRestoredClips
import io.github.deepakgsingh.dunecompanion.finishDuneRevealTurn
import io.github.deepakgsingh.dunecompanion.undoDuneRound
import io.github.deepakgsingh.dunecompanion.undoDuneTurn
import io.github.deepakgsingh.dunecompanion.startDuneSession
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentConfirmationTest {
    private fun outOfAgents(): DuneSession =
        (startDuneSession(DUNE_TEAM_SEATS, DUNE_TEAM_SEATS[0], 1_000L) as DuneActionResult.Success).session
            .copy(round = 2, agentTurnsRemaining = DUNE_TEAM_SEATS.associateWith { 0 })

    @After fun reset() { Steward.postDune(DuneSession()); Steward.postAgentConfirmation(null) }

    @Test fun asksOnceThenWaitsForAnAnswer() {
        val before = outOfAgents()
        Steward.postDune(before)
        assertNull(endOrConfirmAgentTurn(2_000L))
        val request = Steward.agentConfirmation.value!!
        assertNull(endOrConfirmAgentTurn(2_500L))
        assertEquals(request, Steward.agentConfirmation.value)
        assertEquals(before, Steward.dune.value)

        resolveAgentConfirmation(request, DuneAgentChoice.MISTAKE, 3_000L)
        assertEquals(before, Steward.dune.value)
        assertNull(Steward.agentConfirmation.value)

        assertNull(endOrConfirmAgentTurn(4_000L))
        assertTrue(resolveAgentConfirmation(request, DuneAgentChoice.SWORDMASTER, 5_000L) is DuneActionResult.Success)
        assertEquals(setOf(DUNE_TEAM_SEATS[0]), Steward.dune.value.thirdAgentPlayers)
        assertEquals(DUNE_TEAM_SEATS[1], Steward.dune.value.currentPlayer)
        assertNull(Steward.agentConfirmation.value)
        assertTrue(resolveAgentConfirmation(request, DuneAgentChoice.EXTRA, 6_000L) is DuneActionResult.Error)
    }

    @Test fun revealingInsteadDropsTheQuestion() {
        Steward.postDune(outOfAgents())
        endOrConfirmAgentTurn(2_000L)
        applyDuneResult(finishDuneRevealTurn(Steward.dune.value, 3_000L))
        assertNull(Steward.agentConfirmation.value)
    }

    private fun said(clips: List<ClipSpec>) = clips.mapNotNull { it.speech ?: duneSpeechFor(it.name) }

    @Test fun aRevealIsAnnouncedAndUndoingItOnlySaysWhoIsBack() {
        val names = DUNE_TEAM_SEATS.zip(listOf("Ana", "Ben", "Cora", "Dev", "Eli", "Fay")) { c, n -> c to listOf(n) }.toMap()
        var session = (startDuneSession(listOf(DunePlayerColor.BLUE, DunePlayerColor.RED, DunePlayerColor.GREEN),
            DunePlayerColor.BLUE, 1_000L, names) as DuneActionResult.Success).session
        fun reveal(at: Long): List<String> {
            val before = session
            session = (finishDuneRevealTurn(before, at) as DuneActionResult.Success).session
            return said(duneActionClips(before, session, true, DUNE_REVEAL_END_CUE, emptyList()))
        }
        assertEquals(listOf("Ben", "has revealed.", "Cora", "has the turn."), reveal(2_000L))
        val revealed = session
        val undone = (undoDuneTurn(revealed) as DuneActionResult.Success).session
        assertEquals(listOf("Ben", "still has the turn."),
            said(duneActionClips(revealed, undone, false, null, duneTurnRestoredClips(revealed, revealed.turnUndo!!.player))))
        reveal(3_000L)
        // The last one in runs straight into combat.
        assertEquals(listOf("Eli", "has revealed.", "Combat!"), reveal(4_000L).take(3))
    }

    /** Whatever is undone, it names who is up again and never reports anyone as passed over. */
    @Test fun undoingAnyTurnOnlySaysWhoIsBack() {
        val names = DUNE_TEAM_SEATS.zip(listOf("Ana", "Ben", "Cora", "Dev", "Eli", "Fay")) { c, n -> c to listOf(n) }.toMap()
        val seats = listOf(DunePlayerColor.BLUE, DunePlayerColor.RED, DunePlayerColor.GREEN, DunePlayerColor.YELLOW)
        val start = (startDuneSession(seats, seats[0], 1_000L, names) as DuneActionResult.Success).session
        var tried = 0
        // Every seat to move, with every set of others already revealed, ending either kind of turn.
        for (player in seats) for (bits in 0 until 16) {
            val revealed = seats.filterIndexed { i, _ -> bits and (1 shl i) != 0 }.toSet()
            if (player in revealed) continue
            val before = start.copy(currentPlayer = player, revealedPlayers = revealed)
            for (end in listOf(::endDuneAgentTurn, ::finishDuneRevealTurn)) {
                val ended = (end(before, 2_000L) as DuneActionResult.Success).session
                val undone = (undoDuneTurn(ended) as DuneActionResult.Success).session
                assertEquals(player, undone.currentPlayer)
                val cues = duneTurnRestoredClips(ended, ended.turnUndo!!.player)
                assertEquals(listOf(names.getValue(player).single(), "still has the turn."),
                    said(duneActionClips(ended, undone, false, null, cues)))
                tried++
            }
        }
        assertEquals(64, tried)
    }

    @Test fun undoingARoundSaysWhereItWentBackTo() {
        val second = outOfAgents().copy(undoAvailable = true, previousRoundStartedAtMs = 500L)
        val undone = (undoDuneRound(second) as DuneActionResult.Success).session
        assertEquals(1, undone.round)
        assertEquals(listOf("Back to round 1."),
            said(duneActionClips(second, undone, false, null, duneRoundRestoredClips(second))))
    }

    @Test fun theMenuPausesResumesAndUndoesWithoutThePanel() {
        val before = outOfAgents().copy(agentTurnsRemaining = DUNE_TEAM_SEATS.associateWith { 1 })
        Steward.postDune(before)
        toggleTurnTimer(2_000L)
        assertTrue(Steward.dune.value.paused)
        assertTrue(undoLastTurn() is DuneActionResult.Error)
        toggleTurnTimer(3_000L)
        assertEquals(false, Steward.dune.value.paused)
        endOrConfirmAgentTurn(4_000L)
        assertTrue(undoLastTurn() is DuneActionResult.Success)
        assertEquals(DUNE_TEAM_SEATS[0], Steward.dune.value.currentPlayer)
    }

    @Test fun anAgentStillInHandEndsTheTurnUnasked() {
        Steward.postDune(outOfAgents().copy(agentTurnsRemaining = DUNE_TEAM_SEATS.associateWith { 1 }))
        assertTrue(endOrConfirmAgentTurn(2_000L) is DuneActionResult.Success)
        assertNull(Steward.agentConfirmation.value)
    }
}
