package io.github.deepakgsingh.dunecompanion.service

import io.github.deepakgsingh.dunecompanion.endDuneRound
import io.github.deepakgsingh.dunecompanion.DunePhase
import io.github.deepakgsingh.dunecompanion.toggleDuneThirdAgent
import io.github.deepakgsingh.dunecompanion.toggleDuneHighCouncil
import io.github.deepakgsingh.dunecompanion.toggleDuneMentat
import io.github.deepakgsingh.dunecompanion.duneWinnerClip
import io.github.deepakgsingh.dunecompanion.duneConflictClips
import io.github.deepakgsingh.dunecompanion.dunePhaseCueFilename
import io.github.deepakgsingh.dunecompanion.duneCheckpointDueClip
import io.github.deepakgsingh.dunecompanion.ClipSpec
import io.github.deepakgsingh.dunecompanion.DUNE_CUE_BOOST
import io.github.deepakgsingh.dunecompanion.DUNE_REVEAL_END_CUE
import io.github.deepakgsingh.dunecompanion.DUNE_TURN_END_CUE
import io.github.deepakgsingh.dunecompanion.DUNE_TURN_REJECTED_CUE
import io.github.deepakgsingh.dunecompanion.DuneActionEffectEvent
import io.github.deepakgsingh.dunecompanion.DuneAgentConfirmation
import io.github.deepakgsingh.dunecompanion.DuneActionResult
import io.github.deepakgsingh.dunecompanion.DuneEffectKind
import io.github.deepakgsingh.dunecompanion.DunePlayerColor
import io.github.deepakgsingh.dunecompanion.DuneSession
import io.github.deepakgsingh.dunecompanion.DuneSetup
import io.github.deepakgsingh.dunecompanion.DuneTeam
import io.github.deepakgsingh.dunecompanion.Steward
import io.github.deepakgsingh.dunecompanion.duneAlreadyRevealedClips
import io.github.deepakgsingh.dunecompanion.confirmDuneAgent
import io.github.deepakgsingh.dunecompanion.duneNameClip
import io.github.deepakgsingh.dunecompanion.duneNextTurnClips
import io.github.deepakgsingh.dunecompanion.duneRevealedClips
import io.github.deepakgsingh.dunecompanion.duneRoundRestoredClips
import io.github.deepakgsingh.dunecompanion.recordDuneScoreCheckpoint
import io.github.deepakgsingh.dunecompanion.renameDunePlayers
import io.github.deepakgsingh.dunecompanion.undoDuneRound
import io.github.deepakgsingh.dunecompanion.duneSessionForExit
import io.github.deepakgsingh.dunecompanion.duneSkippedRevealedPlayers
import io.github.deepakgsingh.dunecompanion.duneTransitionBed
import io.github.deepakgsingh.dunecompanion.duneTransitionClips
import io.github.deepakgsingh.dunecompanion.duneTurnRestoredClips
import io.github.deepakgsingh.dunecompanion.toggleDunePause
import io.github.deepakgsingh.dunecompanion.undoDuneTurn
import io.github.deepakgsingh.dunecompanion.endDuneAgentTurn
import io.github.deepakgsingh.dunecompanion.extraDuneAgent

// Every Dune action is a read-modify-write of Steward.dune, and the panel, the spin, the shake
// and the on-screen tap can all land at once. The whole read-through-post runs under one lock.
private val duneActionLock = Any()

enum class DuneAgentChoice(val wireName: String) {
    SWORDMASTER("swordmaster"), EXTRA("extra"), MISTAKE("mistake");

    companion object {
        fun fromWireName(value: String?): DuneAgentChoice? = entries.firstOrNull { it.wireName == value }
    }
}

/**
 * Ends the current player's agent turn, or asks first when they have no agent left to place.
 *
 * A third turn is as likely to be a gesture that misfired as a Swordmaster nobody recorded, and
 * only the table knows which. Null means the question is now on the display and the panel.
 */
internal fun endOrConfirmAgentTurn(nowMs: Long): DuneActionResult? = withDuneLock {
    val previous = Steward.dune.value
    extraDuneAgent(previous)?.let { request ->
        if (Steward.agentConfirmation.value != request) {
            Steward.postAgentConfirmation(request)
            Steward.emitAudioClips(listOf(ClipSpec("dune_confirm_agent.wav", DUNE_CUE_BOOST)))
        }
        return@withDuneLock null
    }
    endDuneAgentTurn(previous, nowMs).also {
        applyDuneResult(it, playCue = false, previous = previous, turnEndCue = DUNE_TURN_END_CUE)
    }
}

/** Answers [request]. Refused when the turn it was about is no longer the one being played. */
fun resolveAgentConfirmation(request: DuneAgentConfirmation, choice: DuneAgentChoice, nowMs: Long): DuneActionResult =
    withDuneLock {
        val previous = Steward.dune.value
        if (Steward.agentConfirmation.value != request) return@withDuneLock DuneActionResult.Error("the turn has already moved on")
        if (choice == DuneAgentChoice.MISTAKE) {
            Steward.postAgentConfirmation(null)
            Steward.emitAudioClips(listOf(ClipSpec(DUNE_TURN_REJECTED_CUE, DUNE_CUE_BOOST)))
            return@withDuneLock DuneActionResult.Success(previous)
        }
        val swordmaster = choice == DuneAgentChoice.SWORDMASTER
        confirmDuneAgent(previous, request, swordmaster, nowMs).also { result ->
            val cues = if (swordmaster) listOf(ClipSpec("dune_third_agent_${request.player.wireName}.wav", DUNE_CUE_BOOST))
            else listOf(duneNameClip(previous, request.player), ClipSpec("dune_phrase_extra_agent.wav", DUNE_CUE_BOOST))
            applyDuneResult(result, playCue = false, previous = previous, turnEndCue = DUNE_TURN_END_CUE, cues = cues)
        }
    }

/**
 * Applies a Dune action and emits its cues. Shared by the panel and the gesture watcher so cue
 * ordering is identical no matter which one ended the turn. Returns null when refused.
 */
internal fun applyDuneResult(
    result: DuneActionResult,
    playCue: Boolean = true,
    previous: DuneSession = Steward.dune.value,
    turnEndCue: String? = null,
    cues: List<ClipSpec> = emptyList(),
): DuneSession? = when (result) {
    is DuneActionResult.Error -> null
    is DuneActionResult.Success -> {
        Steward.postDune(result.session)
        // Any other way on, a reveal or an undo, answers the question by making it moot.
        if (Steward.agentConfirmation.value != extraDuneAgent(result.session)) Steward.postAgentConfirmation(null)
        if (turnEndCue == DUNE_TURN_END_CUE || turnEndCue == DUNE_REVEAL_END_CUE) {
            result.session.turnRecords.lastOrNull()?.let { record ->
                Steward.emitDuneEffect(
                    DuneActionEffectEvent("dune-turn-${record.id}", DuneEffectKind.REVEAL_COMPLETE)
                )
            }
        }
        val toPlay = duneActionClips(previous, result.session, playCue, turnEndCue, cues)
        Steward.emitAudioClips(toPlay, duneTransitionBed(previous, result.session))
        result.session
    }
}

/** Everything said about one action, in order: what the turn did, who was passed over, who is up. */
internal fun duneActionClips(
    previous: DuneSession,
    next: DuneSession,
    playCue: Boolean,
    turnEndCue: String?,
    cues: List<ClipSpec>,
): List<ClipSpec> = buildList {
    // Only the end of a turn hands play on. Anything else that changes the player is a
    // correction with its own cues: read as a handover, an undo would step over the very seat
    // it had just given the turn back to.
    if (turnEndCue != null) {
        add(ClipSpec(turnEndCue, DUNE_CUE_BOOST))
        if (turnEndCue == DUNE_REVEAL_END_CUE) previous.currentPlayer?.let { addAll(duneRevealedClips(previous, it)) }
        addAll(cues)
        val skipped = duneSkippedRevealedPlayers(previous, next)
        skipped.forEach { addAll(duneAlreadyRevealedClips(next, it)) }
        // Announce the handover on every turn end: a phone lying on the table is easy to
        // lose sight of, and naming who is up is the whole point of the steward.
        next.currentPlayer
            ?.takeIf { it != previous.currentPlayer || skipped.isNotEmpty() }
            ?.let { addAll(duneNextTurnClips(next, it)) }
    } else {
        addAll(cues)
    }
    if (playCue) addAll(duneTransitionClips(previous, next))
}

/**
 * Closes the app from the display or the notification. Keeping the game freezes its clocks for
 * the next launch; ending it throws it away, exactly as END GAME on the panel does.
 */
fun quitApp(endGame: Boolean) {
    withDuneLock {
        val session = Steward.dune.value
        Steward.postDune(if (endGame) DuneSession() else duneSessionForExit(session, System.currentTimeMillis()))
    }
    Steward.requestQuit()
}

/** Pauses or resumes, and says which. Shared by the panel and the display's menu. */
fun toggleTurnTimer(nowMs: Long): DuneActionResult = withDuneLock {
    toggleDunePause(Steward.dune.value, nowMs).also { result ->
        if (result !is DuneActionResult.Success) return@also
        Steward.postDune(result.session)
        val cue = if (result.session.paused) "dune_timer_paused" else "dune_game_resumed"
        Steward.emitAudioClips(listOf(ClipSpec(cue, boostMillibels = 600)))
    }
}

/** Takes back the last turn end, and says who has the turn again. */
fun undoLastTurn(): DuneActionResult = withDuneLock {
    val previous = Steward.dune.value
    undoDuneTurn(previous).also { result ->
        val cues = previous.turnUndo?.let { duneTurnRestoredClips(previous, it.player) }.orEmpty()
        applyDuneResult(result, playCue = false, previous = previous, cues = cues)
    }
}

/** Starts the seated game, in place of any other. [statsDeviceId] is set when its stats are to be shared. */
fun startGame(setup: DuneSetup, statsDeviceId: String?, nowMs: Long): DuneActionResult = withDuneLock {
    val result = setup.start(nowMs)
    if (result !is DuneActionResult.Success) return@withDuneLock result
    // Compared with an empty table, not the game it replaces, so the opening is always announced.
    DuneActionResult.Success(result.session.copy(statsDeviceId = statsDeviceId)).also { applyDuneResult(it, previous = DuneSession()) }
}

/** Corrects the names of the game being played. */
fun saveNames(names: Map<DunePlayerColor, List<String>>): DuneActionResult = withDuneLock {
    renameDunePlayers(Steward.dune.value, names).also { applyDuneResult(it, playCue = false) }
}

/** Saves this round's scores, or ends the game with them. */
fun saveScores(
    points: Map<DunePlayerColor, Int>, final: Boolean, winner: DunePlayerColor?, tiebreak: DuneTeam?, nowMs: Long,
): DuneActionResult = withDuneLock {
    recordDuneScoreCheckpoint(Steward.dune.value, points, nowMs, final, winner, tiebreak).also { applyDuneResult(it) }
}

/** Goes back to the end of the previous round. */
fun undoLastRound(): DuneActionResult = withDuneLock {
    val previous = Steward.dune.value
    undoDuneRound(previous).also { applyDuneResult(it, playCue = false, previous = previous, cues = duneRoundRestoredClips(previous)) }
}

/** Skips what is left of the round, to the wait for the next conflict. */
fun endRound(nowMs: Long): DuneActionResult = withDuneLock {
    val previous = Steward.dune.value
    endDuneRound(previous, nowMs).also { applyDuneResult(it, previous = previous) }
}

/** The board spaces a player can hold, for correcting who has them. */
enum class DuneSpace(
    val displayName: String,
    private val cuePrefix: String,
    val heldBy: (DuneSession, DunePlayerColor) -> Boolean,
    val toggle: (DuneSession, DunePlayerColor) -> DuneActionResult,
) {
    SWORDMASTER("SWORDMASTER", "dune_third_agent_", { s, p -> p in s.thirdAgentPlayers }, ::toggleDuneThirdAgent),
    HIGH_COUNCIL("COUNCIL", "dune_high_council_", { s, p -> p in s.highCouncilPlayers }, ::toggleDuneHighCouncil),
    MENTAT("MENTAT", "dune_mentat_", { s, p -> s.mentatHolder == p }, ::toggleDuneMentat);

    // Announced only when gained: giving one back is a correction, not a game event.
    internal fun cues(previous: DuneSession, player: DunePlayerColor): List<ClipSpec> =
        if (heldBy(previous, player)) emptyList()
        else listOf(ClipSpec("$cuePrefix${player.wireName}.wav", DUNE_CUE_BOOST))
}

/** Gives [player] the space, or takes it back. */
fun toggleSpace(space: DuneSpace, player: DunePlayerColor): DuneActionResult = withDuneLock {
    val previous = Steward.dune.value
    space.toggle(previous, player).also {
        applyDuneResult(it, playCue = false, previous = previous, cues = space.cues(previous, player))
    }
}

/** What to say again for where the game stands. Empty when there is nothing to repeat. */
internal fun duneReplayClips(dune: DuneSession): List<ClipSpec> = when {
    !dune.active -> emptyList()
    dune.hasWinner -> listOfNotNull(duneWinnerClip(dune))
    dune.phase == DunePhase.TURNS -> duneConflictClips(dune)
    else -> listOfNotNull(
        dunePhaseCueFilename(dune.phase)?.let { ClipSpec(it, DUNE_CUE_BOOST) },
        duneCheckpointDueClip(dune),
    )
}

/** Says the current announcement again. False when there is none. */
fun replayCue(): Boolean = duneReplayClips(Steward.dune.value).also { Steward.emitAudioClips(it) }.isNotEmpty()

fun testSpeaker(clip: String = "steward_speaker_test") = Steward.emitAudioClips(listOf(ClipSpec(clip, boostMillibels = 600)))

/** Runs one read-modify-write of the Dune session to the exclusion of all others. */
internal fun <T> withDuneLock(block: () -> T): T = synchronized(duneActionLock, block)
