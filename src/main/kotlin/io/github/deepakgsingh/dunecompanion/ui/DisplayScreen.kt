package io.github.deepakgsingh.dunecompanion.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import android.os.SystemClock
import io.github.deepakgsingh.dunecompanion.Config.TRIPLE_TAP_GAP_MS
import io.github.deepakgsingh.dunecompanion.TapAction
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.deepakgsingh.dunecompanion.DubblegConnection
import io.github.deepakgsingh.dunecompanion.DuneActionEffectEvent
import io.github.deepakgsingh.dunecompanion.DuneSetup
import io.github.deepakgsingh.dunecompanion.Steward
import io.github.deepakgsingh.dunecompanion.extraDuneAgent
import io.github.deepakgsingh.dunecompanion.service.quitApp
import io.github.deepakgsingh.dunecompanion.service.resolveAgentConfirmation
import io.github.deepakgsingh.dunecompanion.TapCounter

// Read rather than played on, so a game's end does not close them, and they go back to setup.
private val READING = setOf(DisplayPage.STATS, DisplayPage.GUIDE, DisplayPage.SETTINGS)

/** Which page the display is on. With no game running, GAME is the setup page. */
private enum class DisplayPage { GAME, MENU, SCORES, FIXES, SETUP, STATS, GUIDE, SETTINGS }

@Composable
fun DisplayScreen() {
    val context = LocalContext.current
    val session by Steward.dune.collectAsState()
    val setup by Steward.setup.collectAsState()
    val panelOn by Steward.panelOn.collectAsState()
    val urls by Steward.panelUrls.collectAsState()
    val effect by Steward.duneEffects.collectAsState(initial = null as DuneActionEffectEvent?)
    val asked by Steward.agentConfirmation.collectAsState()
    val confirmation = asked?.takeIf { it == extraDuneAgent(session) }
    val showDubbleg by Steward.dubblegSettings.collectAsState()
    var page by remember { mutableStateOf(DisplayPage.GAME) }
    // A game started, won or ended, here or from the panel, leaves whatever page was open. Stats
    // stay up when it ends: the winner's card clears itself while they are being read.
    LaunchedEffect(session.active, session.liveSessionStartedAtMs, session.hasWinner) {
        if (session.active || page !in READING) page = DisplayPage.GAME
    }
    // The next game is usually the same people, so setup opens on them.
    LaunchedEffect(session.liveSessionStartedAtMs, session.playerNames) {
        if (session.active) Steward.postSetup(DuneSetup.from(session))
    }
    val inHand = session.active && page !in setOf(DisplayPage.GAME, DisplayPage.MENU)
    DisposableEffect(inHand) {
        Steward.setInHand(inHand)
        onDispose { Steward.setInHand(false) }
    }
    val connection = remember { DubblegConnection(context.applicationContext) }
    // Read again once its dialog closes, which is where it changes.
    val credential = remember(showDubbleg) { connection.credential() }
    var taps by remember { mutableStateOf(TapCounter()) }
    var pendingTap by remember { mutableStateOf<Job?>(null) }

    Box(
        Modifier
            .fillMaxSize()
            .background(Palette.Ink)
            // Clear of the camera hole: on a Pixel 4a it sits over the top-left corner, and ate
            // the start of "ROUND 2".
            .windowInsetsPadding(WindowInsets.displayCutout)
            .pointerInput(session.active, session.round, session.currentPlayer, session.phase, session.paused, page, showDubbleg) {
                taps = TapCounter()
                val gestureScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.currentCoroutineContext())
                detectTapGestures(
                    onTap = tap@{
                        if (!session.active || page != DisplayPage.GAME || showDubbleg) return@tap
                        pendingTap?.cancel()
                        taps = taps.observe(SystemClock.uptimeMillis()).first
                        pendingTap = gestureScope.launch {
                            delay(TRIPLE_TAP_GAP_MS)
                            when (taps.resolve(SystemClock.uptimeMillis())) {
                                TapAction.AGENT -> Steward.requestTapTurnEnd()
                                TapAction.REVEAL -> Steward.requestTapReveal()
                                null -> Unit
                            }
                            taps = TapCounter()
                        }
                    },
                    onLongPress = {
                        pendingTap?.cancel()
                        taps = TapCounter()
                        // Only between the game and its menu: a long press on setup or scores
                        // must not throw away what has been typed.
                        if (session.active) page = when (page) {
                            DisplayPage.GAME -> DisplayPage.MENU
                            DisplayPage.MENU -> DisplayPage.GAME
                            else -> page
                        }
                    },
                )
            },
    ) {
        val toGame = { page = DisplayPage.GAME }
        val toSetup = { page = DisplayPage.SETUP }
        when {
            page == DisplayPage.STATS -> StatsScreen(session, credential, onConnect = { Steward.showDubblegSettings() }, onDone = toSetup)
            page == DisplayPage.GUIDE -> GuideScreen(toSetup)
            page == DisplayPage.SETTINGS ->
                SettingsScreen(panelOn, urls, credential?.name, onSharing = { Steward.showDubblegSettings() }, onDone = toSetup)
            !session.active || page == DisplayPage.SETUP -> SetupScreen(
                session, setup, Steward::postSetup,
                SetupExtras(
                    sharingAs = credential?.name,
                    onStats = { page = DisplayPage.STATS },
                    onGuide = { page = DisplayPage.GUIDE },
                    onSettings = { page = DisplayPage.SETTINGS },
                    onExit = { quitApp(endGame = false) },
                ),
                statsDeviceId = { credential?.deviceId },
                onDone = toGame,
            )
            page == DisplayPage.SCORES && !session.hasWinner -> ScoresScreen(session, toGame)
            page == DisplayPage.FIXES && !session.hasWinner -> FixesScreen(session, toGame)
            page == DisplayPage.MENU ->
                // In place of the game, not over it: the letters' drawing surface takes every touch.
                GameMenu(
                    session,
                    onScores = { page = DisplayPage.SCORES },
                    onFixes = { page = DisplayPage.FIXES },
                    onSetup = {
                        Steward.postSetup(DuneSetup.from(session))
                        page = DisplayPage.SETUP
                    },
                    onClose = toGame,
                )
            else -> {
                DuneScene(session)
                DuneActionEffects(effect, Modifier.fillMaxSize())
                // The letters' drawing surface covers the screen, so it makes way for the buttons.
                if (confirmation == null) GlyphPad()
                else key(confirmation) {
                    AgentConfirmCard(session, confirmation) {
                        resolveAgentConfirmation(confirmation, it, System.currentTimeMillis())
                    }
                }
                if (session.checkpointDue && !session.hasWinner) {
                    Box(Modifier.align(Alignment.BottomCenter).padding(start = 24.dp, end = 24.dp, bottom = 40.dp)) {
                        HoldButton("HOLD FOR SCORES") { page = DisplayPage.SCORES }
                    }
                }
            }
        }
        if (showDubbleg) DubblegSettings(onDismiss = { Steward.showDubblegSettings(false) })
    }
}
