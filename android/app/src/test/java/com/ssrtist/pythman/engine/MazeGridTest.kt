package com.ssrtist.pythman.engine

import com.ssrtist.pythman.engine.GameConstants.ATOM
import com.ssrtist.pythman.engine.GameConstants.HALF_ATOM
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MazeGridTest {

    @Test
    fun map0_hasExactReachableBeanCountMatchingOriginal() {
        val maze = MazeGrid(0)
        assertEquals(261, maze.totalReachableBeans)
        // Spawn pellet (16, 17) is cleared under Pac-Man, leaving 260 active pellets
        assertEquals(260, maze.remainingBeans)
    }

    @Test
    fun map1_hasExactReachableBeanCountMatchingOriginal() {
        val maze = MazeGrid(1)
        assertEquals(223, maze.totalReachableBeans)
        assertEquals(222, maze.remainingBeans)
    }

    @Test
    fun bothMaps_containAllFourBigBeans() {
        for (mapIndex in 0..1) {
            val maze = MazeGrid(mapIndex)
            for (bigBean in LevelData.BIG_BEANS) {
                assertEquals(
                    "Map $mapIndex missing big bean at $bigBean",
                    true,
                    maze.pellets[bigBean]
                )
            }
        }
    }

    @Test
    fun ghostDoorBlocksPacButAllowsGhosts() {
        val maze = MazeGrid(0)
        // Tile (7, 5) is inside ghost house directly above the door at (7*ATOM, 6*ATOM)
        val insideX = 7 * ATOM + HALF_ATOM
        val insideY = 5 * ATOM + HALF_ATOM
        assertTrue(maze.isBlockedForPac(insideX, insideY, Direction.DOWN))
        assertFalse(maze.isBlockedForGhost(insideX, insideY, Direction.DOWN))

        // Tile (7, 6) is directly below the door
        val outsideY = 6 * ATOM + HALF_ATOM
        assertTrue(maze.isBlockedForPac(insideX, outsideY, Direction.UP))
        assertFalse(maze.isBlockedForGhost(insideX, outsideY, Direction.UP))
    }

    @Test
    fun outerWallsBlockMovementWhileWarpTunnelAllowsExit() {
        val maze = MazeGrid(0)
        // Tile (1, 1) has outer left wall at x = ATOM
        val col1X = 1 * ATOM + HALF_ATOM
        val row1Y = 1 * ATOM + HALF_ATOM
        assertTrue(maze.isBlockedForPac(col1X, row1Y, Direction.LEFT))
        assertTrue(maze.isBlockedForPac(col1X, row1Y, Direction.UP))

        // Row 6 warp tunnel is open at left (tile 0, 6) and right (tile 14, 6)
        val row6Y = 6 * ATOM + HALF_ATOM
        assertFalse(maze.isBlockedForPac(HALF_ATOM, row6Y, Direction.LEFT))
        assertFalse(maze.isBlockedForPac(14 * ATOM + HALF_ATOM, row6Y, Direction.RIGHT))
    }
}
