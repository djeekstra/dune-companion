package io.github.deepakgsingh.dunecompanion.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp

// The remote has its own copy in assets/panel.html, written for whoever holds the other device.
private val GUIDE = listOf(
    "SETTING UP" to listOf(
        "Pick 3 or 4 players, or 3v3. Set each seat’s colour clockwise, add names if you like, and tap the star of whoever goes first.",
        "Two people can share a colour: tap + on their seat.",
        "Turn the media volume up, press START GAME, and lay the phone face up in the middle of the table.",
    ),
    "TAKING TURNS" to listOf(
        "Spin the phone a full turn while it lies flat, or double-tap it, to end an agent turn. Let it rest for a second first. Two half-turns the same way also count.",
        "Shake it in the hand, or triple-tap it, to finish your reveal turn. The same marks combat resolved, and starts the next conflict after Recall.",
        "If you have no agents left, ending another agent turn asks what it was: Swordmaster, an extra agent or a mistake. Hold a button to answer, or shake to reveal instead.",
        "Draw a letter on the screen to claim a space for whoever has the turn: S for Swordmaster, C for High Council, M for Mentat. If it isn’t recognised, nothing happens.",
    ),
    "A ROUND" to listOf(
        "The phone says the round, the first player and each handover. Players who have revealed are skipped.",
        "Long turns are called out at 5, 7 and 10 minutes, then every 2.",
        "Combat starts by itself after the last reveal. Once it is resolved, rewards, Makers and Recall run on a countdown, then the game waits for you to start the next round.",
        "Scores are asked for after conflicts 5 and 9, and at the end. The round waits until they are entered.",
        "To finish early, open the menu, then SCORES, then THE GAME IS OVER.",
    ),
    "3v3 TEAMS" to listOf(
        "Seats run clockwise from Muad’Dib, with Shaddam opposite and the teams alternating. Allies pick their colours.",
        "There are nine rounds. Commanders start on 4 points and Allies on 1.",
        "Scores are asked for after conflicts 5 and 8, without stopping the round. Once anyone has 10 points, or after round 9, enter the final scores.",
        "The Mentat isn’t tracked in 3v3.",
    ),
    "THE MENU" to listOf(
        "Hold a finger on the screen during a game to open it. Its buttons are held too, so a stray hand does nothing.",
        "UNDO TURN gives the last turn back. PAUSE TIMER stops the clocks for a break.",
        "FIXES corrects Swordmaster, High Council and Mentat, and undoes or ends a round.",
        "SETUP corrects names, starts a new game, and leads to stats and settings. Moving the phone does nothing while a page is open.",
    ),
    "STATS" to listOf(
        "Every game that ends with a winner is saved on this phone. Type names the same way each time, so the totals add up.",
        "Export the history now and then: uninstalling the app deletes it.",
        "Sharing a game online is optional and needs a code from the DubbleG admin.",
    ),
    "IF SOMETHING IS WRONG" to listOf(
        "No voice: raise the media volume, then try TEST SPEAKER in settings.",
        "Closed by accident: open the app again. The game carries on where it was.",
        "To close it and keep the game, press Stop on its notification. To throw the game away, hold EXIT · END GAME in the menu.",
    ),
)

@Composable
fun GuideScreen(onDone: () -> Unit) {
    Page(onDone) {
        PageTitle("GUIDE", "ONE PHONE, IN THE MIDDLE OF THE TABLE")
        GUIDE.forEach { (title, lines) ->
            Heading(title)
            lines.forEach { Text(it, Modifier.fillMaxWidth(), color = Color(0xFFFFE0CA), fontSize = 16.sp, lineHeight = 23.sp) }
        }
        TapButton("BACK", onClick = onDone)
        Note("FAN-MADE. NOT AFFILIATED WITH OR ENDORSED BY DIRE WOLF OR LEGENDARY")
    }
}
