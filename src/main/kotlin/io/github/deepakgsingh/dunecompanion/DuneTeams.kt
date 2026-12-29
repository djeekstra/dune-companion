package io.github.deepakgsingh.dunecompanion

/** The two sides of a six-player Dune: Imperium – Uprising game. */
enum class DuneTeam(val wireName: String, val displayName: String) {
    FREMEN("fremen", "FREMEN"),
    IMPERIUM("imperium", "IMPERIUM");

    companion object {
        fun fromWireName(value: String?): DuneTeam? = entries.firstOrNull { it.wireName == value?.lowercase() }
    }
}

const val DUNE_TEAM_GAME_NAME = "Dune Uprising 3v3"
const val DUNE_TEAM_LAST_ROUND = 9

/**
 * The default seating, clockwise from Muad'Dib. The rules fix the Commanders: they face each
 * other, in light blue and grey, and each is flanked by the other side's Allies. Which of the
 * four ordinary colours an Ally plays is the players' choice.
 */
val DUNE_TEAM_SEATS = listOf(
    DunePlayerColor.LIGHT_BLUE, DunePlayerColor.BLUE, DunePlayerColor.RED,
    DunePlayerColor.GREY, DunePlayerColor.GREEN, DunePlayerColor.YELLOW,
)

fun validDuneTeamSeats(colors: List<DunePlayerColor>): Boolean =
    colors.size == 6 && colors[0] == DunePlayerColor.LIGHT_BLUE && colors[3] == DunePlayerColor.GREY &&
        colors.toSet() == DUNE_TEAM_SEATS.toSet()

/** Seats alternate round the table, starting from the Fremen Commander. Null outside 3v3. */
fun DuneSession.teamOf(color: DunePlayerColor): DuneTeam? {
    if (!teams) return null
    val index = playerColors.indexOf(color).takeIf { it >= 0 } ?: return null
    return if (index % 2 == 0) DuneTeam.FREMEN else DuneTeam.IMPERIUM
}

fun DuneSession.teamPoints(team: DuneTeam, points: Map<DunePlayerColor, Int> = latestPoints): Int =
    playerColors.filter { teamOf(it) == team }.sumOf { points[it] ?: 0 }

/** The side with more points, or null when they are level and the rules' tiebreak decides. */
fun DuneSession.leadingTeam(points: Map<DunePlayerColor, Int>): DuneTeam? {
    val fremen = teamPoints(DuneTeam.FREMEN, points)
    val imperium = teamPoints(DuneTeam.IMPERIUM, points)
    return when {
        fremen > imperium -> DuneTeam.FREMEN
        imperium > fremen -> DuneTeam.IMPERIUM
        else -> null
    }
}

/** What a Commander is called aloud besides their player's name. */
internal val DUNE_COMMANDER_TITLES = mapOf(
    DunePlayerColor.LIGHT_BLUE to listOf("muad" to "Muad'Dib", "commander" to "Commander"),
    DunePlayerColor.GREY to listOf("shaddam" to "Shaddam", "emperor" to "Emperor"),
)
