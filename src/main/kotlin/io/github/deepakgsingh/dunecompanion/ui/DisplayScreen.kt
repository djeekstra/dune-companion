package io.github.deepakgsingh.dunecompanion.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import io.github.deepakgsingh.dunecompanion.DuneActionEffectEvent
import io.github.deepakgsingh.dunecompanion.Steward
import io.github.deepakgsingh.dunecompanion.extraDuneAgent
import io.github.deepakgsingh.dunecompanion.service.quitApp
import io.github.deepakgsingh.dunecompanion.service.resolveAgentConfirmation
import io.github.deepakgsingh.dunecompanion.TapCounter

@Composable
fun DisplayScreen() {
    val session by Steward.dune.collectAsState()
    val urls by Steward.panelUrls.collectAsState()
    val effect by Steward.duneEffects.collectAsState(initial = null as DuneActionEffectEvent?)
    val asked by Steward.agentConfirmation.collectAsState()
    val confirmation = asked?.takeIf { it == extraDuneAgent(session) }
    val showDubbleg by Steward.dubblegSettings.collectAsState()
    var showMenu by remember { mutableStateOf(false) }
    // A game ended from the panel takes its menu with it, or the next one would open on it.
    LaunchedEffect(session.active) { if (!session.active) showMenu = false }
    var taps by remember { mutableStateOf(TapCounter()) }
    var pendingTap by remember { mutableStateOf<Job?>(null) }

    Box(
        Modifier
            .fillMaxSize()
            .background(Palette.Ink)
            // Clear of the camera hole: on a Pixel 4a it sits over the top-left corner, and ate
            // the start of "ROUND 2".
            .windowInsetsPadding(WindowInsets.displayCutout)
            .pointerInput(session.active, session.round, session.currentPlayer, session.phase, session.paused, showMenu, showDubbleg) {
                taps = TapCounter()
                val gestureScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.currentCoroutineContext())
                detectTapGestures(
                    onTap = tap@{
                        if (showMenu || showDubbleg) return@tap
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
                        // With no game there is nothing to pause or undo, and EXIT is already showing.
                        showMenu = session.active && !showMenu
                    },
                )
            },
    ) {
        if (session.active && showMenu) {
            // In place of the game, not over it: the letters' drawing surface takes every touch.
            GameMenu(session, onClose = { showMenu = false })
        } else if (session.active) {
            DuneScene(session)
            DuneActionEffects(effect, Modifier.fillMaxSize())
            // The letters' drawing surface covers the screen, so it makes way for the buttons.
            if (confirmation == null) GlyphPad()
            else key(confirmation) {
                AgentConfirmCard(session, confirmation) {
                    resolveAgentConfirmation(confirmation, it, System.currentTimeMillis())
                }
            }
            urls.firstOrNull()?.let {
                Text(
                    it,
                    color = Palette.Ash,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp),
                )
            }
        } else {
            IdleCard(urls, onExit = { quitApp(endGame = false) })
        }
        if (showDubbleg) DubblegSettings(onDismiss = { Steward.showDubblegSettings(false) })
    }
}

@Composable
private fun IdleCard(urls: List<String>, onExit: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text("GAME COMPANION", color = Palette.Fire, fontSize = 26.sp,
            fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Black, letterSpacing = 3.sp)
        Text("DUNE: IMPERIUM", color = Palette.Ash, fontSize = 13.sp,
            fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
        Spacer(Modifier.height(36.dp))
        val url = urls.firstOrNull()
        if (url == null) {
            Text("NOT ON A NETWORK\nJOIN WI-FI OR START A HOTSPOT", color = Palette.Ember,
                fontSize = 15.sp, textAlign = TextAlign.Center, fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold)
        } else {
            val qr = remember(url) { qrBitmap(url, 600) }
            Image(qr.asImageBitmap(), contentDescription = "Panel address", modifier = Modifier.size(240.dp))
            Spacer(Modifier.height(20.dp))
            Text("SCAN WITH THE ADMIN PHONE", color = Palette.Ember, fontSize = 13.sp,
                fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            Spacer(Modifier.height(8.dp))
            urls.forEach {
                Text(it, color = Palette.Fire, fontSize = 18.sp, fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Black)
            }
        }
        Spacer(Modifier.height(36.dp))
        Text("SPIN FLAT OR DOUBLE TAP = END AGENT TURN\nSHAKE OR TRIPLE TAP = REVEAL · HOLD DURING A GAME = MENU\n" +
            "DRAW S = SWORDMASTER · C = HIGH COUNCIL · M = MENTAT",
            color = Palette.Ash, fontSize = 11.sp, textAlign = TextAlign.Center,
            fontFamily = FontFamily.Monospace)
        Spacer(Modifier.height(28.dp))
        ExitButton("EXIT", onExit)
    }
}

@Composable
private fun ExitButton(label: String, onExit: () -> Unit) {
    Text(
        label,
        color = Palette.Fire,
        fontSize = 14.sp,
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Black,
        letterSpacing = 2.sp,
        modifier = Modifier
            .border(1.dp, Palette.Ash, RoundedCornerShape(10.dp))
            .clickable(onClick = onExit)
            .padding(horizontal = 20.dp, vertical = 12.dp),
    )
}

private fun qrBitmap(text: String, size: Int): Bitmap {
    val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size)
    // Plain black on white: phone camera apps are far less reliable reading an inverted or
    // low-contrast code, and this is scanned once per game night, not looked at.
    val pixels = IntArray(size * size) { i ->
        if (matrix.get(i % size, i / size)) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
    }
    return Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
}
