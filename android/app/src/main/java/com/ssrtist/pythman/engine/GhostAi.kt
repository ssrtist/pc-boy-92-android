package com.ssrtist.pythman.engine

import com.ssrtist.pythman.engine.GameConstants.GHOST_START_X
import com.ssrtist.pythman.engine.GameConstants.GHOST_START_Y
import com.ssrtist.pythman.engine.GameConstants.MAX_X
import com.ssrtist.pythman.engine.GameConstants.SPEED
import kotlin.math.abs
import kotlin.random.Random

data class Ghost(
    var x: Int = GHOST_START_X,
    var y: Int = GHOST_START_Y,
    var dir: Direction = Direction.RIGHT,
    var nextDir: Direction = Direction.DOWN,
    var state: GhostState = GhostState.FOLLOW,
    var control: Int = 1
)

/**
 * Port of pyth-man.py `enemyinit()`, `playenemy()`, and `getnewedir()`.
 */
object GhostAi {
    fun spawnGhosts(random: Random): List<Ghost> {
        return List(GameConstants.ENEMY_NUM) {
            val initialDir = if (random.nextBoolean()) Direction.LEFT else Direction.RIGHT
            val initialState = if (random.nextBoolean()) GhostState.AROUND else GhostState.FOLLOW
            val initialControl = random.nextInt(1, 4)
            Ghost(
                x = GHOST_START_X,
                y = GHOST_START_Y,
                dir = initialDir,
                nextDir = Direction.DOWN,
                state = initialState,
                control = initialControl
            )
        }
    }

    fun stepGhost(ghost: Ghost, pacX: Int, pacY: Int, maze: MazeGrid, random: Random) {
        if (maze.isTurnAligned(ghost.x, ghost.y)) {
            ghost.control += 1
            when {
                ghost.control == 10 && ghost.state == GhostState.AROUND -> {
                    ghost.state = GhostState.FOLLOW
                    ghost.control = 0
                }
                ghost.control == 60 && ghost.state == GhostState.FOLLOW -> {
                    ghost.state = GhostState.AROUND
                    ghost.control = 0
                }
                ghost.control == 15 && ghost.state == GhostState.FLEE -> {
                    ghost.state = GhostState.FOLLOW
                    ghost.control = 0
                }
                ghost.control == 20 && ghost.state == GhostState.DEAD -> {
                    ghost.state = GhostState.FOLLOW
                    ghost.control = 0
                }
            }

            if (ghost.state != GhostState.DEAD) {
                if (!maze.isBlockedForGhost(ghost.x, ghost.y, ghost.nextDir)) {
                    ghost.dir = ghost.nextDir
                    chooseNextDir(ghost, pacX, pacY, random)
                    moveAndWrap(ghost)
                } else if (!maze.isBlockedForGhost(ghost.x, ghost.y, ghost.dir)) {
                    moveAndWrap(ghost)
                } else {
                    if (ghost.nextDir == ghost.dir) {
                        val turnStep = if (random.nextBoolean()) 3 else 1
                        ghost.nextDir = ghost.nextDir.turn(turnStep)
                    } else {
                        ghost.dir = ghost.nextDir.opposite()
                        chooseNextDir(ghost, pacX, pacY, random)
                    }
                }
            }
        } else if (ghost.state != GhostState.DEAD) {
            moveAndWrap(ghost)
        }
    }

    fun chooseNextDir(ghost: Ghost, pacX: Int, pacY: Int, random: Random) {
        when (ghost.state) {
            GhostState.FOLLOW -> {
                ghost.nextDir = if (abs(ghost.x - pacX) <= abs(ghost.y - pacY)) {
                    if (ghost.y < pacY) Direction.DOWN else Direction.UP
                } else {
                    if (ghost.x > pacX) Direction.LEFT else Direction.RIGHT
                }
            }
            GhostState.FLEE, GhostState.AROUND -> {
                val turnStep = if (random.nextBoolean()) 3 else 1
                ghost.nextDir = ghost.nextDir.turn(turnStep)
            }
            GhostState.DEAD -> Unit
        }

        // Ghosts avoid immediately reversing direction
        if (ghost.nextDir == ghost.dir.opposite()) {
            ghost.nextDir = ghost.dir
        }
    }

    fun sendToRespawn(ghost: Ghost) {
        ghost.control = 0
        ghost.state = GhostState.DEAD
        ghost.x = GHOST_START_X
        ghost.y = GHOST_START_Y
    }

    private fun moveAndWrap(ghost: Ghost) {
        ghost.x += ghost.dir.dx * SPEED
        ghost.y += ghost.dir.dy * SPEED
        if (ghost.x > MAX_X) ghost.x = 0
        if (ghost.x < 0) ghost.x = MAX_X
    }
}
