package io.github.deepakgsingh.dunecompanion.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.deepakgsingh.dunecompanion.DuneActionResult
import io.github.deepakgsingh.dunecompanion.DuneSession
import io.github.deepakgsingh.dunecompanion.service.quitApp
import io.github.deepakgsingh.dunecompanion.service.toggleTurnTimer
import io.github.deepakgsingh.dunecompanion.service.undoLastTurn
import io.github.deepakgsingh.dunecompanion.toggleDunePause
import io.github.deepakgsingh.dunecompanion.undoDuneTurn

/**
 * Long-press the display during a game: the corrections a table wants most, and the way to every other page.
 *
 * Every button is held, not tapped, since the phone lies where hands reach across it. To close
 * the app and keep the game, Stop on its notification does that.
 */
@Composable
fun GameMenu(session: DuneSession, onScores: () -> Unit, onFixes: () -> Unit, onSetup: () -> Unit, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    // Asked of the rules themselves, so a button is live exactly when it would work.
    val canPause = toggleDunePause(session, System.currentTimeMillis()) is DuneActionResult.Success
    val canUndo = undoDuneTurn(session) is DuneActionResult.Success
    Column(
        Modifier.fillMaxSize().background(Palette.Ink).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
    ) {
        HoldButton(if (session.paused) "RESUME TIMER" else "PAUSE TIMER", canPause) {
            toggleTurnTimer(System.currentTimeMillis())
            onClose()
        }
        val undoing = session.turnUndo?.player?.let { session.seatName(it) ?: it.displayName }
        HoldButton(if (canUndo && undoing != null) "UNDO TURN · $undoing" else "UNDO TURN", canUndo) {
            undoLastTurn()
            onClose()
        }
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            HoldButton("SCORES", !session.hasWinner, Modifier.weight(1f), onScores)
            HoldButton("FIXES", !session.hasWinner, Modifier.weight(1f), onFixes)
        }
        HoldButton("SETUP", onHeld = onSetup)
        HoldButton("BACK TO GAME", onHeld = onClose)
        Spacer(Modifier.height(24.dp))
        HoldButton("EXIT · END GAME") { quitApp(endGame = true) }
        Text(
            "HOLD TO CHOOSE",
            color = Palette.Ember, fontSize = 13.sp,
            fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold,
        )
    }
}
