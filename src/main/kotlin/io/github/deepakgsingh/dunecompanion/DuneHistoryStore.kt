package io.github.deepakgsingh.dunecompanion

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Durable, app-private history of finished games. One session id is stored once.
 *
 * The app has no backup and no server, so this file is the only copy: uninstalling the app
 * deletes it. The export on the stats page is the way to keep it.
 */
class DuneHistoryStore(private val file: File) {

    constructor(context: Context) : this(File(context.filesDir, "dune_history.json"))

    fun appendIfNew(record: JSONObject): Boolean = synchronized(LOCK) {
        val games = readGames()
        val sessionId = record.optString("session_id")
        for (index in 0 until games.length()) {
            if (games.optJSONObject(index)?.optString("session_id") == sessionId) return false
        }
        games.put(record)
        write(games)
        true
    }

    /** False when no record has [sessionId]. */
    fun delete(sessionId: String): Boolean = synchronized(LOCK) {
        val games = readGames()
        val kept = JSONArray()
        for (index in 0 until games.length()) {
            val record = games.optJSONObject(index) ?: continue
            if (record.optString("session_id") != sessionId) kept.put(record)
        }
        if (kept.length() == games.length()) return false
        write(kept)
        // A game deleted on purpose must not come back from the spare copy.
        file.copyTo(previous, overwrite = true)
        true
    }

    fun records(): List<JSONObject> = synchronized(LOCK) {
        val games = readGames()
        (0 until games.length()).mapNotNull { games.optJSONObject(it) }
    }

    fun find(sessionId: String): JSONObject? = records().firstOrNull { it.optString("session_id") == sessionId }

    private val previous get() = File(file.parentFile, "${file.name}.bak")

    private fun write(games: JSONArray) {
        val updated = JSONObject().put("games", games)
        val temporary = File(file.parentFile, ".${file.name}.tmp")
        temporary.writeText(updated.toString(2), Charsets.UTF_8)
        if (file.exists()) {
            // Keep the last good copy. One that cannot be read is set aside, never overwritten.
            if (parse(file) != null) file.copyTo(previous, overwrite = true)
            else file.copyTo(File(file.parentFile, "${file.name}.unreadable-${System.currentTimeMillis()}"))
        }
        if (!temporary.renameTo(file)) {
            temporary.delete()
            error("could not atomically replace ${file.name}")
        }
    }

    private fun parse(source: File): JSONArray? =
        runCatching { JSONObject(source.readText(Charsets.UTF_8)).getJSONArray("games") }.getOrNull()

    /** An unreadable history falls back to the copy before it, so the next game cannot replace them all. */
    private fun readGames(): JSONArray = parse(file) ?: parse(previous) ?: JSONArray()

    companion object {
        // One lock for every instance: the service and the panel each hold a store on the same
        // file, and a per-instance lock would let one's write drop the other's.
        private val LOCK = Any()
    }
}

/** The whole history as one file: the phone keeps the only copy, and uninstalling deletes it. */
fun duneHistoryExport(records: List<JSONObject>, nowMs: Long): String =
    JSONObject().put("exported_at_ms", nowMs).put("games", JSONArray(records)).toString(2)

fun duneHistoryExportName(nowMs: Long): String =
    "dune-companion-history-${SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(nowMs))}.json"

fun duneHistorySessionId(session: DuneSession): String = "game-${session.liveSessionStartedAtMs}"

/**
 * A game as the history keeps it. The same shape the rabbit device sends dubbleg.org
 * (schema 1), less the edition and sharing fields, so the two stay easy to compare.
 */
fun duneHistoryJson(session: DuneSession, nowMs: Long = System.currentTimeMillis()): JSONObject {
    val turns = JSONArray(session.turnRecords.map { record ->
        JSONObject()
            .put("id", record.id)
            .put("round", record.round)
            .put("seat", record.seat.wireName)
            .put("seat_name", record.seatName)
            .put("kind", record.kind.wireName)
            .put("started_at_ms", record.startedAtMs)
            .put("ended_at_ms", record.endedAtMs)
            .put("pause_excluded_duration_ms", record.durationMs)
            .put("completed", true)
    })
    val finished = session.hasWinner
    return JSONObject()
        .put("schema_version", 1)
        .put("session_id", duneHistorySessionId(session))
        .apply { session.statsDeviceId?.let { put("share_device_id", it) } }
        .put("game_type", "dune-imperium")
        .apply { if (session.teams) put("game_name", DUNE_TEAM_GAME_NAME) }
        .put("status", if (finished) "finished" else "in-progress")
        .put("finished", finished)
        .put("started_at_ms", session.liveSessionStartedAtMs)
        .put("ended_at_ms", session.endedAtMs ?: 0L)
        .put("players", JSONArray(session.playerColors.map { color ->
            JSONObject().put("seat", color.wireName).put("name", session.seatName(color) ?: color.displayName)
                .apply { session.teamOf(color)?.let { put("team", it.wireName) } }
        }))
        .put("winner", session.winner?.wireName ?: session.winningTeam?.wireName ?: "")
        .put("winner_name", session.winner?.let { session.seatName(it) ?: it.displayName }
            ?: session.winningTeam?.displayName?.lowercase()?.replaceFirstChar { it.uppercase() } ?: "")
        .put("rounds", session.round)
        .put("elapsed_game_ms", duneGameElapsedMs(session, session.endedAtMs ?: nowMs))
        .put("score_checkpoints", JSONArray(session.scoreCheckpoints.map { checkpoint ->
            JSONObject()
                .put("conflict", checkpoint.conflict)
                .put("captured_at_ms", checkpoint.capturedAtMs)
                .put("victory_points", JSONObject().apply {
                    checkpoint.victoryPoints.forEach { (color, points) -> put(color.wireName, points) }
                })
                .put("final", checkpoint.final)
                .put("winner", checkpoint.winner?.wireName
                    ?: session.winningTeam?.wireName?.takeIf { checkpoint.final } ?: "")
        }))
        .put("turns", turns)
}
