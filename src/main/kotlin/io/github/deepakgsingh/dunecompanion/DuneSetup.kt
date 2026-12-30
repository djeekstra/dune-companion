package io.github.deepakgsingh.dunecompanion

/**
 * The table as it is being seated, before it becomes a game.
 *
 * Seats run clockwise. Each list keeps every colour exactly once and picking a taken colour swaps
 * the two seats, so a duplicate cannot be entered. Names and the first player belong to the seat,
 * not the colour: when colours are swapped, nobody has moved.
 */
data class DuneSetup(
    val players: Int = 3,
    private val seatColors: List<DunePlayerColor> = STANDARD_COLORS,
    // The four Ally seats of a 3v3 game, clockwise from Muad'Dib's left.
    private val allyColors: List<DunePlayerColor> = DUNE_TEAM_SEATS.filter { it in STANDARD_COLORS },
    val names: List<Pair<String, String>> = List(6) { "" to "" },
    val firstSeat: Int = 0,
    val shareStats: Boolean = false,
) {
    val teams: Boolean get() = players == 6

    val colors: List<DunePlayerColor>
        get() = if (!teams) seatColors.take(players)
        else listOf(DunePlayerColor.LIGHT_BLUE) + allyColors.take(2) + DunePlayerColor.GREY + allyColors.drop(2)

    val playerNames: Map<DunePlayerColor, List<String>>
        get() = colors.withIndex().associate { (seat, color) -> color to names[seat].toList() }

    fun withPlayers(count: Int): DuneSetup = copy(players = count, firstSeat = firstSeat.takeIf { it < count } ?: 0)

    /** Null for a Commander's seat, whose colour the rules fix. */
    fun colorChoices(seat: Int): List<DunePlayerColor>? = STANDARD_COLORS.takeUnless { teams && seat % 3 == 0 }

    fun withColor(seat: Int, color: DunePlayerColor): DuneSetup {
        val was = colors[seat]
        if (colorChoices(seat)?.contains(color) != true) return this
        fun List<DunePlayerColor>.swapped() = map { if (it == was) color else if (it == color) was else it }
        return if (teams) copy(allyColors = allyColors.swapped()) else copy(seatColors = seatColors.swapped())
    }

    fun withName(seat: Int, name: Pair<String, String>): DuneSetup =
        copy(names = names.mapIndexed { index, old -> if (index == seat) name else old })

    fun start(nowMs: Long): DuneActionResult {
        val seated = playerNames.values.flatten().map { it.trim().lowercase() }.filter { it.isNotEmpty() }
        if (teams && seated.distinct().size != seated.size) return DuneActionResult.Error("a player is seated twice")
        return startDuneSession(colors, colors[firstSeat], nowMs, playerNames)
    }

    companion object {
        private val STANDARD_COLORS =
            listOf(DunePlayerColor.BLUE, DunePlayerColor.GREEN, DunePlayerColor.RED, DunePlayerColor.YELLOW)

        /** The seating [session] was started with. Sharing is asked afresh for every game. */
        fun from(session: DuneSession): DuneSetup {
            val colors = session.playerColors
            val setup = DuneSetup(
                players = colors.size,
                names = List(6) { seat ->
                    val name = colors.getOrNull(seat)?.let { session.playerNames[it] }.orEmpty()
                    name.getOrElse(0) { "" } to name.getOrElse(1) { "" }
                },
                firstSeat = colors.indexOf(session.startingFirstPlayer).coerceAtLeast(0),
            )
            return if (session.teams) setup.copy(allyColors = colors.filter { it in STANDARD_COLORS })
            else setup.copy(seatColors = colors + (STANDARD_COLORS - colors.toSet()))
        }
    }
}
