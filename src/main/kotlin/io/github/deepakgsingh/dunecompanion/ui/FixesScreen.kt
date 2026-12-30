package io.github.deepakgsingh.dunecompanion.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.deepakgsingh.dunecompanion.DuneActionResult
import io.github.deepakgsingh.dunecompanion.DuneSession
import io.github.deepakgsingh.dunecompanion.endDuneRound
import io.github.deepakgsingh.dunecompanion.service.DuneSpace
import io.github.deepakgsingh.dunecompanion.service.endRound
import io.github.deepakgsingh.dunecompanion.service.replayCue
import io.github.deepakgsingh.dunecompanion.service.toggleSpace
import io.github.deepakgsingh.dunecompanion.service.undoLastRound
import io.github.deepakgsingh.dunecompanion.undoDuneRound

/** Mid-game corrections that are not needed often enough for the menu itself. */
@Composable
fun FixesScreen(session: DuneSession, onDone: () -> Unit) {
    Page(onDone) {
        PageTitle("FIXES", "ROUND ${session.round}")
        Note("TAP TO GIVE A SPACE, OR TO TAKE IT BACK")
        val spaces = DuneSpace.entries.filter { it != DuneSpace.MENTAT || !session.teams }
        session.playerColors.forEach { color ->
            Label(listOfNotNull(session.seatName(color), color.displayName).joinToString(" · "))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                spaces.forEach { space ->
                    TapButton(
                        space.displayName, Modifier.weight(1f), fontSize = 12.sp,
                        // Asked of the rules themselves, so a button is live exactly when it would work.
                        enabled = space.toggle(session, color) is DuneActionResult.Success,
                        selected = space.heldBy(session, color),
                    ) { toggleSpace(space, color) }
                }
            }
        }
        if (session.paused) Note("RESUME THE TIMER TO CHANGE AGENTS OR UNDO A ROUND", color = Palette.Fire)
        Spacer(Modifier.height(8.dp))
        HoldButton("UNDO ROUND", undoDuneRound(session) is DuneActionResult.Success) { undoLastRound(); onDone() }
        HoldButton("END ROUND", endDuneRound(session, System.currentTimeMillis()) is DuneActionResult.Success) {
            endRound(System.currentTimeMillis())
            onDone()
        }
        Note("END ROUND SKIPS TO THE NEXT CONFLICT")
        TapButton("REPEAT ANNOUNCEMENT") { replayCue() }
        TapButton("BACK TO GAME", onClick = onDone)
    }
}
