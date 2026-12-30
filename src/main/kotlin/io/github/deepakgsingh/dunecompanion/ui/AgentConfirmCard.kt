package io.github.deepakgsingh.dunecompanion.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.deepakgsingh.dunecompanion.Config
import io.github.deepakgsingh.dunecompanion.DuneAgentConfirmation
import io.github.deepakgsingh.dunecompanion.DuneSession
import io.github.deepakgsingh.dunecompanion.service.DuneAgentChoice

/** Asks what an agent turn past the player's allocation was. Shaking or triple-tapping still reveals. */
@Composable
fun AgentConfirmCard(session: DuneSession, request: DuneAgentConfirmation, onChoice: (DuneAgentChoice) -> Unit) {
    Column(
        Modifier.fillMaxSize().background(Palette.Ink).padding(horizontal = 24.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterVertically),
    ) {
        Text(
            "${session.seatName(request.player) ?: request.player.displayName}\nAGENT ${request.ordinal}?",
            color = Palette.Fire, fontSize = 30.sp, lineHeight = 38.sp, textAlign = TextAlign.Center,
            fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Black, letterSpacing = 2.sp,
        )
        if (request.canConfirmSwordmaster) HoldButton("SWORDMASTER") { onChoice(DuneAgentChoice.SWORDMASTER) }
        HoldButton("EXTRA AGENT") { onChoice(DuneAgentChoice.EXTRA) }
        HoldButton("MISTAKE") { onChoice(DuneAgentChoice.MISTAKE) }
        Text(
            "HOLD TO CHOOSE\nTRIPLE TAP OR SHAKE TO REVEAL INSTEAD",
            color = Palette.Ember, fontSize = 13.sp, textAlign = TextAlign.Center,
            fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold,
        )
    }
}

/** Fills while held and fires when full. It takes the touch, so holding it is not a long-press. */
@Composable
internal fun HoldButton(label: String, enabled: Boolean = true, modifier: Modifier = Modifier, onHeld: () -> Unit) {
    var held by remember { mutableStateOf(false) }
    val fire by rememberUpdatedState(onHeld)
    val fill by animateFloatAsState(
        if (held) 1f else 0f,
        tween(if (held) Config.AGENT_CONFIRM_HOLD_MS.toInt() else 150, easing = LinearEasing),
        label = "hold",
    )
    Box(
        modifier
            .fillMaxWidth()
            .height(84.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Palette.Char)
            .border(1.dp, if (enabled) Palette.Fire else Palette.Ash, RoundedCornerShape(10.dp))
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    awaitFirstDown().consume()
                    held = true
                    try {
                        // Null only when the finger was still down, and still on it, at the end.
                        val letGo = withTimeoutOrNull(Config.AGENT_CONFIRM_HOLD_MS) {
                            waitForUpOrCancellation()?.consume()
                            true
                        }
                        if (letGo == null) fire()
                    } finally {
                        held = false
                    }
                }
            },
    ) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(fill).background(Palette.Ash))
        Text(
            label, color = if (enabled) Palette.Fire else Palette.Ash, fontSize = 22.sp, textAlign = TextAlign.Center,
            fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Black, letterSpacing = 2.sp,
            modifier = Modifier.align(Alignment.Center),
        )
    }
}
