package io.github.deepakgsingh.dunecompanion.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import io.github.deepakgsingh.dunecompanion.DuneActionResult
import io.github.deepakgsingh.dunecompanion.DunePlayerColor
import io.github.deepakgsingh.dunecompanion.DuneSession
import io.github.deepakgsingh.dunecompanion.DuneSetup
import io.github.deepakgsingh.dunecompanion.service.saveNames
import io.github.deepakgsingh.dunecompanion.service.startGame

/** What the setup page offers besides seating a game. None of it is needed to play. */
class SetupExtras(
    val sharingAs: String?,
    val onStats: () -> Unit,
    val onGuide: () -> Unit,
    val onSettings: () -> Unit,
    val onExit: () -> Unit,
)

/**
 * Where a game starts, and where the menu comes back to. During a game it opens on the current
 * table: names can be corrected in place, anything else takes a new game.
 */
@Composable
fun SetupScreen(
    session: DuneSession,
    setup: DuneSetup,
    onChange: (DuneSetup) -> Unit,
    extras: SetupExtras,
    statsDeviceId: () -> String?,
    onDone: () -> Unit,
) {
    var problem by remember { mutableStateOf("") }
    fun finish(result: DuneActionResult) {
        if (result is DuneActionResult.Error) problem = result.message.uppercase() else onDone()
    }
    fun start() {
        val device = if (setup.shareStats && extras.sharingAs != null) statsDeviceId() else null
        finish(startGame(setup, device, System.currentTimeMillis()))
    }
    Page(onBack = onDone.takeIf { session.active }) {
        PageTitle("GAME COMPANION", if (session.active && !session.hasWinner) "SETUP · GAME IN PROGRESS" else "DUNE: IMPERIUM")

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(3 to "3", 4 to "4", 6 to "3v3").forEach { (count, label) ->
                TapButton(label, Modifier.weight(1f), selected = setup.players == count) { onChange(setup.withPlayers(count)) }
            }
        }
        Note(
            if (setup.teams) "CLOCKWISE FROM MUAD’DIB. THE TEAMS ALTERNATE.\nTAP ☆ FOR WHO GOES FIRST"
            else "SEATS RUN CLOCKWISE\nTAP ☆ FOR WHO GOES FIRST"
        )
        setup.colors.forEachIndexed { seat, color -> SeatEditor(setup, seat, color, onChange) }

        if (extras.sharingAs != null) {
            Row(
                Modifier.fillMaxWidth().clickable { onChange(setup.copy(shareStats = !setup.shareStats)) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(setup.shareStats, onCheckedChange = null, modifier = Modifier.padding(12.dp))
                Note("SHARE THIS GAME’S STATS ONLINE\nNAMES, SCORES AND TIMES GO TO DUBBLEG WHEN SOMEONE WINS. ANYONE WITH THE LINK CAN SEE THEM", Modifier.weight(1f), TextAlign.Start)
            }
        }
        if (problem.isNotEmpty()) Note(problem, color = Palette.Fire)

        if (session.active) {
            // Names are stored by colour, so they only fit this game while its seats are unchanged.
            val sameTable = setup.colors == session.playerColors
            TapButton("SAVE NAMES", enabled = sameTable && !session.hasWinner) { finish(saveNames(setup.playerNames)) }
            TapButton("BACK TO GAME", onClick = onDone)
            Spacer(Modifier.height(8.dp))
            HoldButton("START NEW GAME") { start() }
            Note("HOLD TO START A NEW GAME WITH THESE SEATS." + if (session.hasWinner) "" else " THE CURRENT ONE IS DISCARDED")
        } else {
            TapButton("START GAME", selected = true, onClick = ::start)
            Note("THEN LAY THE PHONE FACE UP ON THE TABLE.\nSPIN IT FLAT OR DOUBLE TAP = END AGENT TURN\nSHAKE OR TRIPLE TAP = REVEAL\n" +
                "DRAW S, C OR M = SWORDMASTER, COUNCIL, MENTAT\nHOLD THE SCREEN = MENU")
        }

        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TapButton("STATS", Modifier.weight(1f), onClick = extras.onStats)
            TapButton("GUIDE", Modifier.weight(1f), onClick = extras.onGuide)
        }
        TapButton("SETTINGS", onClick = extras.onSettings)
        if (!session.active) TapButton("EXIT", onClick = extras.onExit)
    }
}

@Composable
private fun SeatEditor(setup: DuneSetup, seat: Int, color: DunePlayerColor, onChange: (DuneSetup) -> Unit) {
    val (name, mate) = setup.names[seat]
    var sharing by remember(seat) { mutableStateOf(false) }
    val choices = setup.colorChoices(seat)
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Palette.Char).padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val first = setup.firstSeat == seat
            IconTap(if (first) "★" else "☆", if (first) "Goes first" else "Make seat ${seat + 1} go first") {
                onChange(setup.copy(firstSeat = seat))
            }
            var choosing by remember { mutableStateOf(false) }
            Box(Modifier.weight(1f)) {
                Row(
                    Modifier.fillMaxWidth().clickable(enabled = choices != null) { choosing = true }.heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ColorDot(color)
                    Spacer(Modifier.width(10.dp))
                    Label(color.displayName + if (choices != null) " ▾" else "")
                }
                DropdownMenu(choosing, onDismissRequest = { choosing = false }) {
                    choices?.forEach { choice ->
                        DropdownMenuItem(
                            text = { Label(choice.displayName) },
                            leadingIcon = { ColorDot(choice) },
                            onClick = { choosing = false; onChange(setup.withColor(seat, choice)) },
                        )
                    }
                }
            }
            if (setup.teams) Note(if (seat % 2 == 0) "FREMEN" else "IMPERIUM")
            if (mate.isEmpty() && !sharing) IconTap("+", "Add a second player to seat ${seat + 1}") { sharing = true }
        }
        NameField(name, "PLAYER ${seat + 1}") { onChange(setup.withName(seat, it to mate)) }
        if (sharing || mate.isNotEmpty()) NameField(mate, "SHARING THIS SEAT") { onChange(setup.withName(seat, name to it)) }
    }
}

@Composable
private fun NameField(value: String, hint: String, onChange: (String) -> Unit) {
    val focus = LocalFocusManager.current
    BasicTextField(
        value,
        // The rules keep 32 characters; more would be cut off silently on starting.
        onValueChange = { onChange(it.take(32)) },
        singleLine = true,
        textStyle = TextStyle(color = Palette.Fire, fontSize = 17.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold),
        cursorBrush = SolidColor(Palette.Fire),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = hint },
        decorationBox = { field ->
            Box(Modifier.fillMaxWidth().background(Palette.Ink, RoundedCornerShape(8.dp)).padding(horizontal = 12.dp, vertical = 13.dp)) {
                if (value.isEmpty()) Text(hint, color = Palette.Ash, fontSize = 17.sp, fontFamily = FontFamily.Monospace)
                field()
            }
        },
    )
}

@Composable
internal fun ColorDot(color: DunePlayerColor) {
    Box(Modifier.size(18.dp).background(Color(when (color) {
        DunePlayerColor.BLUE -> 0xFF4A8FFF
        DunePlayerColor.GREEN -> 0xFF3FBF5F
        DunePlayerColor.RED -> 0xFFFF4D4D
        DunePlayerColor.YELLOW -> 0xFFFFD23A
        DunePlayerColor.LIGHT_BLUE -> 0xFF8FDCFF
        DunePlayerColor.GREY -> 0xFFA0A6B4
    }), CircleShape))
}

// ---- Shared by the pages that are read in the hand: everything but the game and its menu.

@Composable
internal fun CompanionTheme(content: @Composable () -> Unit) = MaterialTheme(
    colorScheme = darkColorScheme(
        primary = Palette.Fire, onPrimary = Palette.Ink, surface = Palette.Char,
        surfaceContainer = Palette.Char, surfaceContainerHigh = Palette.Char,
        onSurface = Color(0xFFFFE0CA), onSurfaceVariant = Color(0xFFD2A88A), outline = Palette.Ash,
    ),
    content = content,
)

@Composable
internal fun Page(onBack: (() -> Unit)?, content: @Composable ColumnScope.() -> Unit) {
    if (onBack != null) BackHandler(onBack = onBack)
    CompanionTheme {
        Column(
            Modifier.fillMaxSize().background(Palette.Ink).imePadding()
                .verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}

@Composable
internal fun PageTitle(title: String, subtitle: String) {
    Text(title, color = Palette.Fire, fontSize = 24.sp, textAlign = TextAlign.Center,
        fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
    Note(subtitle)
}

@Composable
internal fun Heading(text: String) {
    Text(text, Modifier.fillMaxWidth().padding(top = 14.dp), color = Palette.Fire, fontSize = 18.sp,
        fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
}

@Composable
internal fun Note(text: String, modifier: Modifier = Modifier, align: TextAlign = TextAlign.Center, color: Color = Palette.Ember) {
    Text(text, modifier, color = color, fontSize = 12.sp, lineHeight = 18.sp, textAlign = align,
        fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
}

@Composable
internal fun Label(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, color = Palette.Fire, fontSize = 16.sp,
        fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
}

@Composable
internal fun IconTap(symbol: String, description: String, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).clickable(enabled = enabled, onClick = onClick).semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Text(symbol, color = if (enabled) Palette.Fire else Palette.Ash, fontSize = 26.sp, fontWeight = FontWeight.Black)
    }
}

/** An ordinary button, for pages used in the hand. On the table, buttons are held: [HoldButton]. */
@Composable
internal fun TapButton(
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    selected: Boolean = false,
    fontSize: TextUnit = 16.sp,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier.fillMaxWidth().heightIn(min = 54.dp).clip(shape)
            .background(if (selected) Palette.Fire else Palette.Char)
            .border(1.dp, Palette.Ash, shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = if (selected) Palette.Ink else if (enabled) Palette.Fire else Palette.Ash, fontSize = fontSize,
            textAlign = TextAlign.Center, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Black, letterSpacing = if (fontSize < 14.sp) 0.sp else 1.sp)
    }
}
