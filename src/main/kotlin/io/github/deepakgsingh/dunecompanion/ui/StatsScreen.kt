package io.github.deepakgsingh.dunecompanion.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.deepakgsingh.dunecompanion.DubblegConnection
import io.github.deepakgsingh.dunecompanion.DubblegShareStore
import io.github.deepakgsingh.dunecompanion.DuneHistoryStore
import io.github.deepakgsingh.dunecompanion.DunePlayerColor
import io.github.deepakgsingh.dunecompanion.DuneSession
import io.github.deepakgsingh.dunecompanion.DuneTeam
import io.github.deepakgsingh.dunecompanion.duneAllTimeStats
import io.github.deepakgsingh.dunecompanion.duneDuration
import io.github.deepakgsingh.dunecompanion.duneGameStats
import io.github.deepakgsingh.dunecompanion.duneGameSummaries
import io.github.deepakgsingh.dunecompanion.duneHistoryExport
import io.github.deepakgsingh.dunecompanion.duneHistoryExportName
import io.github.deepakgsingh.dunecompanion.duneHistoryJson
import io.github.deepakgsingh.dunecompanion.objects
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToInt

private class SavedStats(val allTime: JSONObject, val games: List<JSONObject>)

/** The game being played, totals over every saved one, and each of those. All of it is on this phone. */
@Composable
fun StatsScreen(session: DuneSession, credential: DubblegConnection.Credential?, onConnect: () -> Unit, onDone: () -> Unit) {
    val context = LocalContext.current
    val history = remember { DuneHistoryStore(context.applicationContext) }
    val shares = remember { DubblegShareStore(File(context.filesDir, "dubbleg_shares.json")) }
    var openGame by remember { mutableStateOf<String?>(null) }
    var changes by remember { mutableIntStateOf(0) }
    val saved by produceState<SavedStats?>(null, changes, session.hasWinner) {
        value = withContext(Dispatchers.IO) {
            val records = history.records()
            SavedStats(duneAllTimeStats(records), duneGameSummaries(records).objects())
        }
    }
    // Each has its own scroll position, so a game opens at its top.
    key(openGame) {
        val id = openGame
        if (id == null) StatsList(session, history, saved, onOpen = { openGame = it }, onDone = onDone)
        else SavedGame(id, history, shares, credential, onConnect) { changes++; openGame = null }
    }
}

@Composable
private fun StatsList(
    session: DuneSession, history: DuneHistoryStore, saved: SavedStats?, onOpen: (String) -> Unit, onDone: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { target ->
        if (target == null) return@rememberLauncherForActivityResult
        scope.launch {
            val written = withContext(Dispatchers.IO) {
                runCatching {
                    val body = duneHistoryExport(history.records(), System.currentTimeMillis())
                    checkNotNull(context.contentResolver.openOutputStream(target, "wt")).use { it.write(body.toByteArray()) }
                }.isSuccess
            }
            toast(context, if (written) "History exported" else "Could not write the export")
        }
    }
    Page(onDone) {
        PageTitle("STATS", "KEPT ON THIS PHONE")
        // A won game is already among the saved ones.
        if (session.active && !session.hasWinner) {
            val live by produceState(duneGameStats(duneHistoryJson(session)), session) {
                while (true) {
                    delay(5_000L)
                    value = duneGameStats(duneHistoryJson(session))
                }
            }
            Heading("THIS GAME")
            GameStats(live)
        }
        if (saved != null) {
            Heading("ALL GAMES")
            if (saved.games.isEmpty()) Note("GAMES APPEAR HERE ONCE SOMEONE WINS")
            else AllTime(saved.allTime)
            if (saved.games.isNotEmpty()) Heading("PAST GAMES")
            saved.games.forEach { game ->
                Card(Modifier.clickable(onClickLabel = "Open this game") { onOpen(game.optString("sessionId")) }) {
                    Note("${day(game.optLong("startedAtMs"))} · ${duneDuration(game.optLong("gameMs"))} · ${game.optInt("rounds")} ROUNDS", align = TextAlign.Start)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SeatDot(game.optString("winner"))
                        Label("${game.optString("winnerName")} WON", Modifier.weight(1f))
                        Label("›")
                    }
                    val players = game.getJSONArray("players")
                    Note((0 until players.length()).joinToString(", ") { players.optString(it) }, align = TextAlign.Start)
                }
            }
            if (saved.games.isNotEmpty()) {
                Heading("BACKUP")
                TapButton("EXPORT HISTORY") {
                    runCatching { export.launch(duneHistoryExportName(System.currentTimeMillis())) }
                        .onFailure { toast(context, "This phone has no file picker to save with") }
                }
                Note("SAVES EVERY GAME AS ONE FILE. UNINSTALLING THE APP DELETES THEM FROM THIS PHONE")
            }
        }
        TapButton("BACK", onClick = onDone)
    }
}

@Composable
private fun SavedGame(
    id: String, history: DuneHistoryStore, shares: DubblegShareStore,
    credential: DubblegConnection.Credential?, onConnect: () -> Unit, onDone: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var problem by remember { mutableStateOf("") }
    var checks by remember { mutableIntStateOf(0) }
    var sharing by remember { mutableStateOf<JSONObject?>(null) }
    val stats by produceState<JSONObject?>(null) {
        value = withContext(Dispatchers.IO) { history.find(id)?.let(::duneGameStats) }
    }
    // An upload finishes in the background, so its outcome is looked up while the page is open.
    LaunchedEffect(checks) {
        while (true) {
            sharing = withContext(Dispatchers.IO) { runCatching { shares.status(id) }.getOrNull() }
            delay(2_000L)
        }
    }
    fun change(action: () -> Unit, then: () -> Unit) {
        scope.launch {
            withContext(Dispatchers.IO) { runCatching(action) }
                .onSuccess { then() }
                .onFailure { problem = (it.message ?: "That did not work").uppercase() }
        }
    }
    Page(onDone) {
        val game = stats
        if (game != null) {
            PageTitle(day(game.optLong("startedAtMs")), "${game.optString("winnerName")} WON".uppercase())
            GameStats(game)
        }
        Heading("SHARE ONLINE")
        val state = sharing
        when (state?.optString("status")) {
            "shared" -> {
                Note("ANYONE WITH THE LINK CAN SEE THIS GAME")
                TapButton("SEND LINK") {
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, state.optString("url"))
                    open(context, Intent.createChooser(send, null))
                }
                TapButton("OPEN LINK") { open(context, Intent(Intent.ACTION_VIEW, Uri.parse(state.optString("url")))) }
            }
            "local", "blocked" -> {
                if (state.optString("status") == "blocked") Note(state.optString("note").uppercase(), color = Palette.Fire)
                if (credential == null) {
                    Note("OPTIONAL. NEEDS A CODE FROM THE DUBBLEG ADMIN")
                    TapButton("CONNECT TO DUBBLEG", onClick = onConnect)
                } else {
                    HoldButton("SHARE GAME") { change({ shares.queueSavedGame(history, id, credential.deviceId) }) { checks++ } }
                    Note("HOLD TO SEND NAMES, SCORES AND TURN TIMES TO DUBBLEG. ANYONE WITH THE LINK CAN SEE THEM")
                }
            }
            null -> Unit
            else -> Note(state.optString("note").uppercase())
        }
        if (problem.isNotEmpty()) Note(problem, color = Palette.Fire)
        Spacer(Modifier.height(12.dp))
        TapButton("BACK TO STATS", onClick = onDone)
        Spacer(Modifier.height(12.dp))
        HoldButton("DELETE GAME") { change({ shares.deleteLocalGame(history, id) }, onDone) }
        Note("HOLD TO DELETE IT FROM THIS PHONE. THIS CANNOT BE UNDONE")
    }
}

@Composable
private fun ColumnScope.GameStats(stats: JSONObject) {
    Tiles(
        "GAME TIME" to duneDuration(stats.optLong("gameMs")),
        "ROUNDS" to "${stats.optInt("rounds")}",
        "TURNS" to "${stats.optInt("turns")}",
        "AVG TURN" to duneDuration(stats.optLong("averageTurnMs")),
    )
    stats.optJSONObject("teamPoints")?.let { points ->
        Note(DuneTeam.entries.joinToString("  ·  ") { "${it.displayName} ${points.optInt(it.wireName)}" })
    }
    val seats = stats.getJSONArray("seats").objects()
    Heading("TURN TIME")
    seats.forEach { seat ->
        Card {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SeatDot(seat.optString("seat"))
                Label(seat.optString("name") + if (seat.optBoolean("winner")) " ★" else "", Modifier.weight(1f))
                Label(duneDuration(seat.optLong("totalMs")))
            }
            Bar(seat.optDouble("share"))
            Note("${percent(seat.optDouble("share"))} · ${count(seat.optInt("turns"), "TURN")} · AVG ${duneDuration(seat.optLong("averageMs"))} · MAX ${duneDuration(seat.optLong("longestMs"))}", align = TextAlign.Start)
        }
    }
    if (stats.optInt("turns") > 0) Card {
        stats.getJSONArray("kinds").objects().forEach { kind ->
            Figures(kind.optString("kind").uppercase(), listOf(count(kind.optInt("turns"), "TURN"), "AVG ${duneDuration(kind.optLong("averageMs"))}"), 104)
        }
    }
    val rounds = stats.getJSONArray("roundTimes").objects()
    if (rounds.isNotEmpty()) {
        Heading("BY ROUND")
        val longest = rounds.maxOf { it.optLong("turnTimeMs") }.coerceAtLeast(1L)
        Card {
            rounds.forEach { round ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Note("${round.optInt("round")}", Modifier.width(28.dp), TextAlign.Start)
                    Box(Modifier.weight(1f)) { Bar(round.optLong("turnTimeMs").toDouble() / longest) }
                    Note(duneDuration(round.optLong("turnTimeMs")), Modifier.width(72.dp), TextAlign.End)
                }
            }
        }
    }
    val checkpoints = stats.getJSONArray("checkpoints").objects()
    if (checkpoints.isNotEmpty()) {
        Heading("VICTORY POINTS")
        // The last few are what fit across a phone, and the ones that decide a game.
        val shown = checkpoints.takeLast(4)
        Card {
            Figures("AFTER ROUND", shown.map { if (it.optBoolean("final")) "END" else "${it.optInt("conflict")}" }, 44)
            seats.forEach { seat ->
                Figures(seat.optString("name"), shown.map { point ->
                    point.getJSONObject("victoryPoints").let { if (it.has(seat.optString("seat"))) "${it.optInt(seat.optString("seat"))}" else "–" }
                }, 44, bright = true)
            }
        }
    }
}

@Composable
private fun AllTime(stats: JSONObject) {
    Tiles("GAMES" to "${stats.optInt("games")}", "AVG GAME" to duneDuration(stats.optLong("averageGameMs")))
    val players = stats.getJSONArray("players").objects()
    if (players.isEmpty()) Note("NAME THE SEATS TO SEE TOTALS FOR EACH PLAYER")
    players.forEach { player ->
        Card {
            Row {
                Label(player.optString("name"), Modifier.weight(1f))
                Label(count(player.optInt("wins"), "WIN"))
            }
            val points = if (player.isNull("averagePoints")) "" else " · AVG %.1f VP".format(player.optDouble("averagePoints"))
            Note("${count(player.optInt("games"), "GAME")} · ${percent(player.optDouble("winRate"))} WON\nAVG TURN ${duneDuration(player.optLong("averageTurnMs"))}$points", align = TextAlign.Start)
        }
    }
}

@Composable
private fun Tiles(vararg tiles: Pair<String, String>) {
    tiles.toList().chunked(2).forEach { pair ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            pair.forEach { (label, value) -> Card(Modifier.weight(1f)) { Note(label, align = TextAlign.Start); Label(value) } }
        }
    }
}

/** A name, then figures in columns of their own. */
@Composable
private fun Figures(name: String, values: List<String>, columnWidth: Int, bright: Boolean = false) {
    val color = if (bright) Palette.Fire else Palette.Ember
    Row {
        Note(name, Modifier.weight(1f), TextAlign.Start, color)
        values.forEach { Note(it, Modifier.width(columnWidth.dp), TextAlign.End, color) }
    }
}

@Composable
private fun Card(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Palette.Char).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp), content = content,
    )
}

@Composable
private fun Bar(fraction: Double) {
    Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(Palette.Ink)) {
        Box(Modifier.fillMaxWidth(fraction.toFloat().coerceIn(0f, 1f)).height(8.dp).background(Palette.Fire))
    }
}

/** A 3v3 game is won by a side, shown in its Commander's colour. */
@Composable
private fun SeatDot(seat: String) {
    val color = when (DuneTeam.fromWireName(seat)) {
        DuneTeam.FREMEN -> DunePlayerColor.LIGHT_BLUE
        DuneTeam.IMPERIUM -> DunePlayerColor.GREY
        null -> DunePlayerColor.fromWireName(seat)
    } ?: return
    ColorDot(color)
    Spacer(Modifier.width(10.dp))
}

private fun count(number: Int, of: String) = "$number $of" + if (number == 1) "" else "S"
private fun percent(fraction: Double) = "${(fraction * 100).roundToInt()}%"
private fun day(ms: Long): String = DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(ms)).uppercase()
private fun toast(context: Context, text: String) = Toast.makeText(context, text, Toast.LENGTH_LONG).show()
private fun open(context: Context, intent: Intent) {
    runCatching { context.startActivity(intent) }.onFailure { toast(context, "Nothing on this phone can open that") }
}
