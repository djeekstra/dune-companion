package io.github.deepakgsingh.dunecompanion.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.deepakgsingh.dunecompanion.DuneActionResult
import io.github.deepakgsingh.dunecompanion.DunePhase
import io.github.deepakgsingh.dunecompanion.DunePlayerColor
import io.github.deepakgsingh.dunecompanion.DuneSession
import io.github.deepakgsingh.dunecompanion.DuneTeam
import io.github.deepakgsingh.dunecompanion.leadingTeam
import io.github.deepakgsingh.dunecompanion.service.saveScores
import io.github.deepakgsingh.dunecompanion.teamOf
import io.github.deepakgsingh.dunecompanion.teamPoints

/** Victory points for this round, and the end of the game. The same rules as the panel's card. */
@Composable
fun ScoresScreen(session: DuneSession, onDone: () -> Unit) {
    var points by remember(session.round) { mutableStateOf(session.latestPoints) }
    var ending by remember(session.round) { mutableStateOf(false) }
    var problem by remember { mutableStateOf("") }
    var chosenWinner by remember { mutableStateOf<DunePlayerColor?>(null) }
    var tiebreak by remember { mutableStateOf<DuneTeam?>(null) }

    // A checkpoint round's scores are read out, so they wait until its combat is settled.
    val locked = session.round in session.scoreCheckpointRounds && session.phase in setOf(DunePhase.TURNS, DunePhase.COMBAT)
    val final = ending || session.checkpointDue && session.endgame
    // Whoever is clearly ahead, until someone says otherwise: ties are broken on the board.
    val winner = chosenWinner ?: points.filterValues { it == points.values.max() }.keys.singleOrNull()
    val side = session.leadingTeam(points)

    fun save(end: Boolean) {
        val result = saveScores(points, end, winner.takeIf { end && !session.teams }, side ?: tiebreak, System.currentTimeMillis())
        if (result is DuneActionResult.Error) problem = result.message.uppercase() else onDone()
    }

    Page(onBack = onDone) {
        PageTitle(if (final) "FINAL SCORES" else "VICTORY POINTS", "ROUND ${session.round}")
        session.playerColors.forEach { color ->
            val value = points[color] ?: 0
            val name = listOfNotNull(session.seatName(color), color.displayName).joinToString(" · ")
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Label(name + session.teamOf(color)?.let { "\n${it.displayName}" }.orEmpty(), Modifier.weight(1f))
                IconTap("−", "One point less for $name", value > 0) { points = points + (color to value - 1) }
                Text("$value", Modifier.width(44.dp), color = Palette.Fire, fontSize = 28.sp, textAlign = TextAlign.Center,
                    fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Black)
                IconTap("+", "One point more for $name", value < 20) { points = points + (color to value + 1) }
            }
        }
        if (session.teams) Note(DuneTeam.entries.joinToString("  ·  ") { "${it.displayName} ${session.teamPoints(it, points)}" })
        if (problem.isNotEmpty()) Note(problem, color = Palette.Fire)

        // A 3v3 last round can be saved as it stands and finished later, once the intrigue cards are out.
        if (!locked && (!final || session.teams)) TapButton("SAVE SCORES", selected = !final) { save(end = false) }
        if (locked && !final) Note("ROUND ${session.round} IS A CHECKPOINT. SAVE ITS SCORES AFTER COMBAT")

        if (final) {
            if (session.teams) {
                if (side == null) {
                    Note("LEVEL. WHO WON THE TIEBREAK?")
                    DuneTeam.entries.forEach { TapButton(it.displayName, selected = tiebreak == it) { tiebreak = it } }
                }
            } else {
                Note("WHO WON?")
                session.playerColors.forEach { color ->
                    TapButton(session.seatName(color) ?: color.displayName, selected = winner == color) { chosenWinner = color }
                }
            }
            Spacer(Modifier.height(8.dp))
            HoldButton("END GAME", enabled = if (session.teams) (side ?: tiebreak) != null else winner != null) { save(end = true) }
            Note("HOLD TO END THE GAME AND SAVE ITS STATS")
        } else {
            TapButton("THE GAME IS OVER") { ending = true }
        }
        TapButton("BACK TO GAME", onClick = onDone)
    }
}
