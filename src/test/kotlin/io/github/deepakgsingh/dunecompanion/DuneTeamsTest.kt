package io.github.deepakgsingh.dunecompanion

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlin.random.Random

/** The six-player 3v3 game, held to the same rules as the Rabbit's. */
class DuneTeamsTest {
    @get:Rule val folder = TemporaryFolder()

    private val seats = DUNE_TEAM_SEATS
    private val muad = DunePlayerColor.LIGHT_BLUE
    private val shaddam = DunePlayerColor.GREY
    private val blue = DunePlayerColor.BLUE

    private fun DuneActionResult.ok(): DuneSession = (this as DuneActionResult.Success).session
    private fun start(first: DunePlayerColor = muad, names: Map<DunePlayerColor, List<String>> = emptyMap()) =
        startDuneSession(seats, first, 1_000L, names).ok()
    private fun points(vararg values: Int) = seats.zip(values.toList()).toMap()

    /** Everyone reveals, the phases run, and the table is left waiting for the next conflict. */
    private fun DuneSession.playOut(from: Long): DuneSession {
        var s = this
        repeat(6) { s = finishDuneRevealTurn(s, from + it).ok() }
        assertEquals(DunePhase.COMBAT, s.phase)
        s = advanceDunePhase(s, from + 10).ok()
        s = advanceDunePhase(s, from + 20_000).ok()
        s = advanceDunePhase(s, from + 40_000).ok()
        return advanceDunePhase(s, from + 60_000).ok()
    }

    @Test
    fun commandersFaceEachOtherAndAlliesChooseTheirColours() {
        assertTrue(startDuneSession(seats, muad, 1L) is DuneActionResult.Success)
        val swapped = listOf(muad, DunePlayerColor.YELLOW, DunePlayerColor.GREEN, shaddam, DunePlayerColor.RED, blue)
        assertTrue(startDuneSession(swapped, blue, 1L) is DuneActionResult.Success)
        assertTrue(startDuneSession(seats.reversed(), muad, 1L) is DuneActionResult.Error)
        assertTrue(startDuneSession(seats.take(5), muad, 1L) is DuneActionResult.Error)
        assertTrue(startDuneSession(listOf(muad, blue, shaddam), blue, 1L) is DuneActionResult.Error)
        val session = start()
        assertEquals(List(6) { if (it % 2 == 0) DuneTeam.FREMEN else DuneTeam.IMPERIUM }, seats.map { session.teamOf(it) })
    }

    @Test
    fun theLeadPassesClockwiseForNineRoundsAndNoFurther() {
        var session = start(first = shaddam)
        val leads = mutableListOf(session.currentPlayer)
        val tiers = mutableListOf(session.conflictTier.number)
        repeat(8) { round ->
            session = advanceDunePhase(session.playOut((round + 1) * 1_000_000L), (round + 1) * 1_000_000L + 90_000).ok()
            leads += session.currentPlayer
            tiers += session.conflictTier.number
        }
        assertEquals(9, session.round)
        assertEquals(List(9) { seats[(3 + it) % 6] }, leads)
        assertEquals(listOf(2, 2, 2, 2, 2, 3, 3, 3, 3), tiers)
        assertEquals("dune_conflict_10.wav", duneConflictClips(session).first().name)
        assertTrue(endDuneRound(session, 99_000_000L) is DuneActionResult.Error)
        val recall = session.copy(phase = DunePhase.RECALL)
        assertNull(duneAutoAdvance(recall))
        assertTrue(recall.checkpointDue)
        assertTrue(advanceDunePhase(recall, 99_000_000L) is DuneActionResult.Error)
    }

    @Test
    fun aKnownSwordmasterGetsAThirdAgentUnasked() {
        var session = start().copy(round = 2, thirdAgentPlayers = setOf(muad))
        session = session.copy(agentTurnsRemaining = seats.associateWith { duneAgentsPerRound(session, it) })
        repeat(12) {
            assertNull(extraDuneAgent(session))
            session = endDuneAgentTurn(session, it + 2_000L).ok()
        }
        assertEquals(muad, session.currentPlayer)
        assertNull(extraDuneAgent(session))
        session = endDuneAgentTurn(session, 3_000L).ok()
        assertEquals(3, extraDuneAgent(session)?.ordinal)
        assertEquals(blue, extraDuneAgent(session)?.player)
        assertTrue(extraDuneAgent(session)!!.canConfirmSwordmaster)
        assertFalse(extraDuneAgent(session.copy(round = 1))!!.canConfirmSwordmaster)
    }

    @Test
    fun scoresStartFromTheRulesAndCheckpointsAskWithoutStopping() {
        val session = start()
        assertEquals(points(4, 1, 1, 4, 1, 1), session.latestPoints)
        assertEquals(6, session.teamPoints(DuneTeam.FREMEN))
        val fifth = session.copy(round = 5, phase = DunePhase.COMBAT_COMPLETE, phaseStartedAtMs = 5_000L)
        assertTrue(fifth.checkpointDue)
        assertFalse(fifth.checkpointRequired)
        assertNotNull(duneAutoAdvance(fifth))
        assertEquals("dune_checkpoint_due_05.wav", duneCheckpointDueClip(fifth)?.name)
        assertEquals("dune_checkpoint_due_09.wav", duneCheckpointDueClip(fifth.copy(round = 8))?.name)
        assertEquals("dune_checkpoint_due_10.wav", duneCheckpointDueClip(fifth.copy(round = 9))?.name)
        assertFalse(fifth.copy(round = 7).checkpointDue)
        assertTrue(recordDuneScoreCheckpoint(fifth.copy(phase = DunePhase.COMBAT), points(5, 1, 1, 4, 1, 1), 6L) is DuneActionResult.Error)

        val saved = recordDuneScoreCheckpoint(fifth, points(6, 3, 2, 5, 2, 1), 6L).ok()
        assertFalse(saved.checkpointDue)
        assertEquals("At the halfway point, Fremen has 10 points. Imperium has 9 points.",
            duneTransitionClips(fifth, saved).joinToString(" ") { duneSpeechFor(it.name).orEmpty() })
    }

    @Test
    fun tenPointsEndsTheRoundsEvenIfScoredWhileWaiting() {
        val waiting = start().copy(round = 6, phase = DunePhase.WAITING)
        val saved = recordDuneScoreCheckpoint(waiting, points(10, 3, 2, 5, 2, 1), 6L).ok()
        assertEquals(DunePhase.RECALL, saved.phase)
        assertTrue(saved.endgame)
        assertNull(duneAutoAdvance(saved))
        // A mistyped ten can be put right, and the game goes on.
        val fixed = recordDuneScoreCheckpoint(saved, points(9, 3, 2, 5, 2, 1), 7L).ok()
        assertEquals(DunePhase.WAITING, advanceDunePhase(fixed, 8L).ok().phase)
    }

    @Test
    fun aSideWinsOnPointsAndATieNeedsTheTiebreak() {
        val last = start().copy(round = 9, phase = DunePhase.RECALL)
        // Saving the last round's scores is not declaring a winner.
        assertFalse(recordDuneScoreCheckpoint(last, points(8, 3, 3, 7, 3, 3), 9L).ok().hasWinner)
        val won = recordDuneScoreCheckpoint(last, points(8, 3, 3, 7, 3, 3), 9L, final = true, tiebreak = DuneTeam.IMPERIUM).ok()
        assertEquals(DuneTeam.FREMEN, won.winningTeam)
        assertNull(won.winner)
        assertTrue(won.showingWinner)
        assertEquals("dune_winner_fremen.wav", duneTransitionClips(last, won).last().name)

        val level = points(7, 3, 3, 7, 3, 3)
        assertTrue(recordDuneScoreCheckpoint(last, level, 9L, final = true) is DuneActionResult.Error)
        assertEquals(DuneTeam.IMPERIUM,
            recordDuneScoreCheckpoint(last, level, 9L, final = true, tiebreak = DuneTeam.IMPERIUM).ok().winningTeam)
    }

    @Test
    fun undoingARoundInPlayDiscardsWhatItRecorded() {
        var session = advanceDunePhase(start().playOut(1_000_000L), 1_090_000L).ok()
        session = endDuneAgentTurn(session, 1_100_000L).ok()
        session = recordDuneScoreCheckpoint(session, points(5, 1, 1, 4, 1, 1), 1_110_000L).ok()
        assertTrue(session.roundUndoAvailable)
        val undone = undoDuneRound(session).ok()
        assertEquals(1, undone.round)
        assertEquals(DunePhase.RECALL, undone.phase)
        assertTrue(undone.turnRecords.all { it.round == 1 })
        assertTrue(undone.scoreCheckpoints.isEmpty())
        assertFalse(undone.roundUndoAvailable)
        val paused = toggleDunePause(session, 1_120_000L).ok()
        assertTrue(undoDuneRound(paused) is DuneActionResult.Error)
    }

    @Test
    fun theMentatIsNotTrackedButTheOtherLettersAre() {
        val session = start()
        assertTrue(claimDuneSpace(session, Glyph.MENTAT) is DuneActionResult.Error)
        assertEquals(setOf(muad), claimDuneSpace(session, Glyph.HIGH_COUNCIL).ok().highCouncilPlayers)
        assertEquals(3, claimDuneSpace(session, Glyph.SWORDMASTER).ok().agentTurnsRemaining[muad])
    }

    @Test
    fun commandersAreCalledByTitleAndSometimesByName() {
        val session = start(names = mapOf(muad to listOf("Nina"), blue to listOf("Omar")))
        fun heard(color: DunePlayerColor) = Random(4).let { random ->
            (1..60).map { duneNameClip(session, color, random).speech }.toSet()
        }
        assertEquals(setOf("Muad'Dib", "Commander", "Nina"), heard(muad))
        assertEquals(setOf("Shaddam", "Emperor"), heard(shaddam))
        assertEquals(setOf("Omar"), heard(blue))
    }

    @Test
    fun muadDibIsRespelledForTheVoiceHoweverItIsWritten() {
        assertEquals("Mooah Deeb takes the swordmaster.",
            dunePronounced(duneSpeechFor("dune_third_agent_light-blue.wav")!!))
        listOf("Muad'Dib", "MUAD’DIB", "muaddib", "Muad Dib").forEach { assertEquals("Mooah Deeb", dunePronounced(it)) }
        assertEquals("Shaddam has the turn.", dunePronounced("Shaddam has the turn."))
    }

    @Test
    fun aCorrectedNameReachesTurnsAlreadyPlayed() {
        val session = endDuneAgentTurn(start(names = mapOf(muad to listOf("Nnia"))), 2_000L).ok()
        val renamed = renameDunePlayers(session, mapOf(muad to listOf(" Nina ", "Omar"))).ok()
        assertEquals("Nina & Omar", renamed.turnRecords.single().seatName)
        assertEquals(session.currentPlayer, renamed.currentPlayer)
    }

    @Test
    fun aSavedTeamGameComesBackExactly() {
        var session = start(names = mapOf(muad to listOf("Nina", "Omar")))
            .copy(round = 3, agentTurnsRemaining = seats.associateWith { 0 }, statsDeviceId = "a".repeat(32), overtimeCallMinutes = 14)
        session = confirmDuneAgent(session, extraDuneAgent(session)!!, swordmaster = true, nowMs = 5_000L).ok()
        session = recordDuneScoreCheckpoint(session, points(5, 2, 1, 4, 1, 1), 6_000L).ok()
        assertEquals(14, session.turnUndo?.overtimeCallMinutes)
        assertEquals(session, duneSessionFromJson(duneSessionJson(session).toString(), 7_000L))
        val won = recordDuneScoreCheckpoint(session, points(9, 2, 1, 4, 1, 1), 8_000L, final = true).ok()
        assertEquals(won, duneSessionFromJson(duneSessionJson(won).toString(), 9_000L))
        assertEquals(DuneSession(), duneSessionFromJson("{broken", 9_000L))
    }

    @Test
    fun aFinishedTeamGameIsSavedCountedAndShareable() {
        val names = mapOf(muad to listOf("Nina"), blue to listOf("Omar"))
        val played = endDuneAgentTurn(start(names = names), 61_000L).ok()
        val won = recordDuneScoreCheckpoint(played, points(9, 2, 1, 4, 1, 1), 70_000L, final = true).ok()
        val record = duneHistoryJson(won)
        assertEquals("fremen", record.getString("winner"))
        assertEquals("Fremen", record.getString("winner_name"))
        assertEquals("imperium", record.getJSONArray("players").getJSONObject(1).getString("team"))

        val stats = duneGameStats(record)
        assertTrue(stats.getBoolean("teams"))
        assertEquals(11, stats.getJSONObject("teamPoints").getInt("fremen"))
        assertEquals(3, (0 until 6).count { stats.getJSONArray("seats").getJSONObject(it).getBoolean("winner") })
        val people = duneAllTimeStats(listOf(record)).getJSONArray("players")
        // Unnamed seats are roles, not people.
        assertEquals(listOf("Nina" to 1, "Omar" to 0),
            (0 until people.length()).map { people.getJSONObject(it) }.map { it.getString("name") to it.getInt("wins") })

        val upload = dubblegUploadBody(record, "a".repeat(32))
        assertEquals("Dune Uprising 3v3", upload.getString("game_name"))
        assertEquals("fremen", upload.getJSONArray("score_checkpoints").getJSONObject(0).getString("winner"))
    }

    @Test
    fun aDamagedHistoryFallsBackToTheCopyBeforeItButADeletedGameStaysDeleted() {
        val file = File(folder.root, "history.json")
        val store = DuneHistoryStore(file)
        fun game(id: String) = JSONObject().put("session_id", id)
        store.appendIfNew(game("one"))
        store.appendIfNew(game("two"))
        file.writeText("{broken")
        assertEquals(listOf("one"), store.records().map { it.getString("session_id") })
        store.appendIfNew(game("three"))
        assertEquals(listOf("one", "three"), store.records().map { it.getString("session_id") })
        assertTrue(folder.root.list()!!.any { "unreadable" in it })
        store.delete("one")
        file.writeText("{broken")
        assertEquals(listOf("three"), store.records().map { it.getString("session_id") })
    }
}
