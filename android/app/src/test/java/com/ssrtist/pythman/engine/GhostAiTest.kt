package com.ssrtist.pythman.engine

import com.ssrtist.pythman.engine.GameConstants.ATOM
import com.ssrtist.pythman.engine.GameConstants.GHOST_START_X
import com.ssrtist.pythman.engine.GameConstants.GHOST_START_Y
import com.ssrtist.pythman.engine.GameConstants.HALF_ATOM
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class GhostAiTest {

    @Test
    fun followModeChasesPacManAlongDominantAxis() {
        val ghost = Ghost(
            x = 5 * ATOM + HALF_ATOM,
            y = 5 * ATOM + HALF_ATOM,
            dir = Direction.RIGHT,
            nextDir = Direction.RIGHT,
            state = GhostState.FOLLOW
        )
        // Pac-Man is far below ghost -> should choose DOWN
        GhostAi.chooseNextDir(ghost, pacX = ghost.x, pacY = ghost.y + 3 * ATOM, random = Random(1))
        assertEquals(Direction.DOWN, ghost.nextDir)

        // Pac-Man is far to the right -> should choose RIGHT
        GhostAi.chooseNextDir(ghost, pacX = ghost.x + 3 * ATOM, pacY = ghost.y, random = Random(1))
        assertEquals(Direction.RIGHT, ghost.nextDir)
    }

    @Test
    fun chooseNextDirNeverImmediatelyReverses() {
        val ghost = Ghost(
            x = 5 * ATOM + HALF_ATOM,
            y = 5 * ATOM + HALF_ATOM,
            dir = Direction.RIGHT,
            nextDir = Direction.RIGHT,
            state = GhostState.FOLLOW
        )
        // Pac-Man is directly behind (LEFT), so reversal should collapse back to current dir
        GhostAi.chooseNextDir(ghost, pacX = ghost.x - 3 * ATOM, pacY = ghost.y, random = Random(1))
        assertEquals(Direction.RIGHT, ghost.nextDir)
    }

    @Test
    fun deadGhostRespawnsAfterTwentyTicksAtGhostHouse() {
        val maze = MazeGrid(0)
        val ghost = Ghost()
        GhostAi.sendToRespawn(ghost)
        assertEquals(GhostState.DEAD, ghost.state)
        assertEquals(GHOST_START_X, ghost.x)
        assertEquals(GHOST_START_Y, ghost.y)

        val rng = Random(42)
        repeat(19) {
            GhostAi.stepGhost(ghost, pacX = 100, pacY = 100, maze = maze, random = rng)
            assertEquals(GhostState.DEAD, ghost.state)
        }
        // 20th tick transitions DEAD -> FOLLOW and allows movement
        GhostAi.stepGhost(ghost, pacX = 100, pacY = 100, maze = maze, random = rng)
        assertEquals(GhostState.FOLLOW, ghost.state)
    }

    @Test
    fun spawnedGhostsCanExitGhostHouse() {
        val maze = MazeGrid(0)
        val rng = Random(7)
        val ghosts = GhostAi.spawnGhosts(rng)
        repeat(120) {
            for (g in ghosts) {
                GhostAi.stepGhost(g, pacX = GameConstants.PAC_START_X, pacY = GameConstants.PAC_START_Y, maze = maze, random = rng)
            }
        }
        val exited = ghosts.any { it.y != GHOST_START_Y }
        assertTrue("Expected at least one ghost to leave the ghost house", exited)
        assertNotEquals(0, ghosts.size)
    }
}
