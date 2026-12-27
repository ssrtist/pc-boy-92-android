package com.ssrtist.pythman.engine

import com.ssrtist.pythman.engine.GameConstants.ATOM
import com.ssrtist.pythman.engine.GameConstants.GRID_COLS
import com.ssrtist.pythman.engine.GameConstants.GRID_ROWS
import com.ssrtist.pythman.engine.GameConstants.HALF_ATOM
import com.ssrtist.pythman.engine.GameConstants.MAX_X
import com.ssrtist.pythman.engine.GameConstants.MAX_Y

enum class BeanEatResult {
    NONE,
    SMALL_BEAN,
    BIG_BEAN
}

/**
 * Pure-Kotlin, resolution-independent representation of a Pyth-Man maze.
 * Replaces pyth-man.py's pixel-color sampling (`screen.get_at`) with exact
 * geometric edge & pellet queries.
 */
class MazeGrid(val mapIndex: Int) {
    val horizontalWalls: Set<GridEdge>
    val verticalWalls: Set<GridEdge>
    val boxes: List<ClearBox> = LevelData.LSIDES[mapIndex]
    val doorEdge: GridEdge = LevelData.DOOR_EDGE

    // HalfPoint -> isBigBean
    private val activePellets: MutableMap<HalfPoint, Boolean> = LinkedHashMap()

    /** Total reachable beans on this map (including spawn point, matching BEAN_NUM: 261 / 223). */
    val totalReachableBeans: Int

    val pellets: Map<HalfPoint, Boolean>
        get() = activePellets

    val remainingBeans: Int
        get() = activePellets.size

    init {
        val hWalls = HashSet<GridEdge>()
        val vWalls = HashSet<GridEdge>()
        val rows = LevelData.LROWS[mapIndex]

        for (iy in 0 until GRID_ROWS) {
            for (ix in 0 until GRID_COLS) {
                when (rows[iy][ix]) {
                    '1' -> hWalls.add(GridEdge(ix, iy))
                    '2' -> vWalls.add(GridEdge(ix, iy))
                    '3' -> {
                        hWalls.add(GridEdge(ix, iy))
                        vWalls.add(GridEdge(ix, iy))
                    }
                }
            }
        }

        // Box outlines also act as walls
        for (box in boxes) {
            for (x in box.sl until box.sr) {
                hWalls.add(GridEdge(x, box.su))
                hWalls.add(GridEdge(x, box.sd))
            }
            for (y in box.su until box.sd) {
                vWalls.add(GridEdge(box.sl - 1, y))
                vWalls.add(GridEdge(box.sr - 1, y))
            }
        }

        // The green door overwrites the wall segment at (7*ATOM, 6*ATOM) -> (8*ATOM, 6*ATOM)
        hWalls.remove(doorEdge)

        horizontalWalls = hWalls
        verticalWalls = vWalls

        val reachable = computeReachableBeans()
        totalReachableBeans = reachable.size

        // Populate active pellets, excluding the pellet directly beneath Pac-Man's spawn
        // (mirrors pyth-man.py starting with eat = 1 because pacinit() draws over (16, 17)).
        for (pt in reachable) {
            if (pt != LevelData.PAC_SPAWN_HALF_POINT) {
                activePellets[pt] = pt in LevelData.BIG_BEANS
            }
        }
    }

    private fun computeReachableBeans(): Set<HalfPoint> {
        val surviving = HashSet<HalfPoint>()
        for (hy in 3..21) {
            for (hx in 3..29) {
                if (!isPointCoveredByWallOrBox(hx, hy)) {
                    surviving.add(HalfPoint(hx, hy))
                }
            }
        }

        // BFS from Pac-Man's adjacent spawn tile (8, 8) to exclude sealed-off pockets
        val visited = HashSet<Pair<Int, Int>>()
        val queue = ArrayDeque<Pair<Int, Int>>()
        val startTile = 8 to 8
        visited.add(startTile)
        queue.add(startTile)

        while (queue.isNotEmpty()) {
            val (x, y) = queue.removeFirst()
            // UP
            val topEdge = GridEdge(x, y)
            if (topEdge !in horizontalWalls && topEdge != doorEdge) {
                val ny = (y - 1).mod(GRID_ROWS)
                if (visited.add(x to ny)) queue.add(x to ny)
            }
            // DOWN
            val bottomEdge = GridEdge(x, y + 1)
            if (bottomEdge !in horizontalWalls && bottomEdge != doorEdge) {
                val ny = (y + 1).mod(GRID_ROWS)
                if (visited.add(x to ny)) queue.add(x to ny)
            }
            // LEFT
            if (GridEdge(x - 1, y) !in verticalWalls) {
                val nx = (x - 1).mod(GRID_COLS)
                if (visited.add(nx to y)) queue.add(nx to y)
            }
            // RIGHT
            if (GridEdge(x, y) !in verticalWalls) {
                val nx = (x + 1).mod(GRID_COLS)
                if (visited.add(nx to y)) queue.add(nx to y)
            }
        }

        val reachable = LinkedHashSet<HalfPoint>()
        for ((x, y) in visited) {
            val center = HalfPoint(2 * x + 1, 2 * y + 1)
            if (center in surviving) reachable.add(center)

            if (GridEdge(x, y) !in verticalWalls) {
                val rightMid = HalfPoint(2 * x + 2, 2 * y + 1)
                if (rightMid in surviving) reachable.add(rightMid)
            }
            if (GridEdge(x, y + 1) !in horizontalWalls && GridEdge(x, y + 1) != doorEdge) {
                val bottomMid = HalfPoint(2 * x + 1, 2 * y + 2)
                if (bottomMid in surviving) reachable.add(bottomMid)
            }
        }
        return reachable
    }

    private fun isPointCoveredByWallOrBox(hx: Int, hy: Int): Boolean {
        for (box in boxes) {
            if (hx in (box.sl * 2)..(box.sr * 2) && hy in (box.su * 2)..(box.sd * 2)) {
                return true
            }
        }
        if (hy % 2 == 0) {
            val iy = hy / 2
            val leftCol = (hx - 1) / 2
            val rightCol = hx / 2
            if (GridEdge(leftCol, iy) in horizontalWalls || GridEdge(rightCol, iy) in horizontalWalls) {
                return true
            }
            if (iy == doorEdge.row && (leftCol == doorEdge.col || rightCol == doorEdge.col)) {
                return true
            }
        }
        if (hx % 2 == 0) {
            val ix = hx / 2 - 1
            val topRow = (hy - 1) / 2
            val bottomRow = hy / 2
            if (GridEdge(ix, topRow) in verticalWalls || GridEdge(ix, bottomRow) in verticalWalls) {
                return true
            }
        }
        return false
    }

    fun isTurnAligned(x: Int, y: Int): Boolean {
        return x.mod(ATOM) == HALF_ATOM && y.mod(ATOM) == HALF_ATOM
    }

    fun isBlockedForPac(x: Int, y: Int, dir: Direction): Boolean {
        return isBlocked(x, y, dir, blockOnDoor = true)
    }

    fun isBlockedForGhost(x: Int, y: Int, dir: Direction): Boolean {
        return isBlocked(x, y, dir, blockOnDoor = false)
    }

    private fun isBlocked(x: Int, y: Int, dir: Direction, blockOnDoor: Boolean): Boolean {
        val px = x + dir.dx * HALF_ATOM
        val py = y + dir.dy * HALF_ATOM
        // Matches pyth-man.py pointisthere() bounds check allowing warp tunnels
        if (px < 0 || px > MAX_X || py < 0 || py > MAX_Y) {
            return false
        }
        return when (dir) {
            Direction.UP, Direction.DOWN -> {
                if (py.mod(ATOM) != 0) {
                    false
                } else {
                    val col = px / ATOM
                    val row = py / ATOM
                    val edge = GridEdge(col, row)
                    edge in horizontalWalls || (blockOnDoor && edge == doorEdge)
                }
            }
            Direction.LEFT, Direction.RIGHT -> {
                if (px.mod(ATOM) != 0) {
                    false
                } else {
                    val col = px / ATOM - 1
                    val row = py / ATOM
                    GridEdge(col, row) in verticalWalls
                }
            }
        }
    }

    /**
     * Checks if Pac-Man eats a bean at its mouth probe `(x + dx * 24, y + dy * 24)`
     * (matching pyth-man.py `VX * (pit - 1)`) or directly at `(x, y)`.
     */
    fun tryEatBeanAt(pacX: Int, pacY: Int, dir: Direction): BeanEatResult {
        val aheadX = pacX + dir.dx * (GameConstants.SPEED * (GameConstants.PIT - 1))
        val aheadY = pacY + dir.dy * (GameConstants.SPEED * (GameConstants.PIT - 1))
        val aheadResult = eatIfAligned(aheadX, aheadY)
        if (aheadResult != BeanEatResult.NONE) return aheadResult
        return eatIfAligned(pacX, pacY)
    }

    private fun eatIfAligned(px: Int, py: Int): BeanEatResult {
        if (px < 0 || py < 0 || px.mod(HALF_ATOM) != 0 || py.mod(HALF_ATOM) != 0) {
            return BeanEatResult.NONE
        }
        val pt = HalfPoint(px / HALF_ATOM, py / HALF_ATOM)
        val isBig = activePellets.remove(pt) ?: return BeanEatResult.NONE
        return if (isBig) BeanEatResult.BIG_BEAN else BeanEatResult.SMALL_BEAN
    }
}
