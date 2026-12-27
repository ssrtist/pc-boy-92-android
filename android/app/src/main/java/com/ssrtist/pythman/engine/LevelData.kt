package com.ssrtist.pythman.engine

data class ClearBox(val sl: Int, val sr: Int, val su: Int, val sd: Int)

data class HalfPoint(val hx: Int, val hy: Int) {
    val pixelX: Int get() = hx * GameConstants.HALF_ATOM
    val pixelY: Int get() = hy * GameConstants.HALF_ATOM
}

data class GridEdge(val col: Int, val row: Int)

/**
 * Verbatim maze definitions ported from pyth-man.py (originally from 1992 Pac-Boy).
 *
 * Each character in [LROWS] encodes walls for cell (col, row):
 * - '0': no walls
 * - '1': top horizontal wall ("roof") from (col*ATOM, row*ATOM) to ((col+1)*ATOM, row*ATOM)
 * - '2': right vertical wall ("wall") from ((col+1)*ATOM, row*ATOM) to ((col+1)*ATOM, (row+1)*ATOM)
 * - '3': both top and right walls
 *
 * [LSIDES] defines solid rectangular boxes cleared of pellets and outlined with walls.
 * Note: Map 1 includes all 20 entries (fixing the original range(1, 20) off-by-one bug
 * that skipped the ghost house box [7, 9, 5, 6]).
 */
object LevelData {
    val LROWS: List<List<String>> = listOf(
        listOf(
            "0000000000000000",
            "2311111311111330",
            "2120111001112030",
            "2232301311232320",
            "2212231003320320",
            "2022222132222020",
            "1030110010112101",
            "3200330312310221",
            "2013011001121120",
            "2212013131120320",
            "2020110200112020",
            "0111111111111110"
        ),
        listOf(
            "0000000000000000",
            "2311111311111330",
            "2122113221132030",
            "2210111001110320",
            "2023230112323020",
            "2211222132201320",
            "1223010010123201",
            "3022230312322021",
            "2212203021220320",
            "2032011201122120",
            "2301230112301230",
            "0111111111111110"
        )
    )

    val LSIDES: List<List<ClearBox>> = listOf(
        listOf(
            ClearBox(1, 2, 1, 2),
            ClearBox(14, 15, 1, 2),
            ClearBox(2, 3, 3, 4),
            ClearBox(13, 14, 3, 4),
            ClearBox(4, 5, 3, 6),
            ClearBox(11, 12, 3, 6),
            ClearBox(5, 6, 4, 6),
            ClearBox(10, 11, 4, 6),
            ClearBox(5, 6, 7, 8),
            ClearBox(10, 11, 7, 8),
            ClearBox(7, 9, 5, 6)
        ),
        listOf(
            ClearBox(1, 2, 1, 2),
            ClearBox(14, 15, 1, 2),
            ClearBox(4, 7, 2, 3),
            ClearBox(9, 12, 2, 3),
            ClearBox(3, 4, 4, 5),
            ClearBox(5, 6, 4, 6),
            ClearBox(10, 11, 4, 6),
            ClearBox(12, 13, 4, 5),
            ClearBox(2, 3, 8, 9),
            ClearBox(3, 4, 6, 10),
            ClearBox(5, 6, 7, 9),
            ClearBox(6, 7, 8, 9),
            ClearBox(9, 10, 8, 9),
            ClearBox(10, 11, 7, 9),
            ClearBox(12, 13, 6, 10),
            ClearBox(13, 14, 8, 9),
            ClearBox(1, 2, 10, 11),
            ClearBox(5, 6, 10, 11),
            ClearBox(10, 11, 10, 11),
            ClearBox(7, 9, 5, 6)
        )
    )

    val BIG_BEANS: Set<HalfPoint> = setOf(
        HalfPoint(5, 5),
        HalfPoint(27, 5),
        HalfPoint(5, 21),
        HalfPoint(27, 21)
    )

    val EXPECTED_REACHABLE_BEANS = listOf(261, 223)

    // Ghost house door: horizontal segment along bottom of cell (7, 5) == top of cell (7, 6)
    val DOOR_EDGE = GridEdge(col = 7, row = 6)

    // Pac-Man starts at (8*ATOM, 8.5*ATOM) -> HalfPoint(16, 17)
    val PAC_SPAWN_HALF_POINT = HalfPoint(16, 17)

    fun mapIndexForLevel(level: Int): Int = (level - 1).mod(GameConstants.SAME_LEVEL)
}
