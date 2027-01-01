package com.ssrtist.pythman.engine

import com.ssrtist.pythman.engine.GameConstants.CHOMP_INTERVAL_TICKS
import com.ssrtist.pythman.engine.GameConstants.COLLISION_THRESHOLD
import com.ssrtist.pythman.engine.GameConstants.DYING_TICKS
import com.ssrtist.pythman.engine.GameConstants.INITIAL_LIVES
import com.ssrtist.pythman.engine.GameConstants.INPUT_GUARD_TICKS
import com.ssrtist.pythman.engine.GameConstants.MAX_LEVEL
import com.ssrtist.pythman.engine.GameConstants.MAX_X
import com.ssrtist.pythman.engine.GameConstants.MAX_Y
import com.ssrtist.pythman.engine.GameConstants.PAC_START_X
import com.ssrtist.pythman.engine.GameConstants.PAC_START_Y
import com.ssrtist.pythman.engine.GameConstants.READY_TICKS
import com.ssrtist.pythman.engine.GameConstants.SCORE_BIG_BEAN_PER_GHOST
import com.ssrtist.pythman.engine.GameConstants.SCORE_SMALL_BEAN
import com.ssrtist.pythman.engine.GameConstants.SPEED
import kotlin.math.abs
import kotlin.random.Random

/**
 * Pure-Kotlin 30 FPS fixed-timestep game simulation for Pyth-Man.
 * Completely decoupled from Android UI so it can be thoroughly unit tested on the JVM.
 */
class GameEngine(
    initialHighScore: Int = 0,
    private val random: Random = Random.Default,
    private val onSoundEvent: (SoundEvent) -> Unit = {},
    private val onHighScoreChanged: (Int) -> Unit = {}
) {
    var state: GameState = GameState.TITLE
        private set

    var level: Int = 1
        private set

    var score: Int = 0
        private set

    var highScore: Int = initialHighScore
        private set

    var lives: Int = INITIAL_LIVES
        private set

    var maze: MazeGrid = MazeGrid(LevelData.mapIndexForLevel(1))
        private set

    var pacX: Int = PAC_START_X
        private set

    var pacY: Int = PAC_START_Y
        private set

    var pacDir: Direction = Direction.RIGHT
        private set

    var nextPacDir: Direction = Direction.RIGHT
        private set

    /** 1..5 mouth animation pose, matching pyth-man.py `pose`. */
    var pacPose: Int = 5
        private set

    /** 0..39 animation progress while in [GameState.DYING]. */
    var dyingTick: Int = 0
        private set

    var ghosts: List<Ghost> = GhostAi.spawnGhosts(random)
        private set

    /** Overall simulation speed multiplier: 75% on levels 1-2, 100% on levels 3-4. */
    val speedMultiplier: Float
        get() = if (level <= 2) 0.75f else 1.0f

    private var stateTicks: Int = 0
    private var chompCounter: Int = 0
    private var ghostStepCounter: Int = 0

    fun startNewGame() {
        level = 1
        score = 0
        lives = INITIAL_LIVES
        maze = MazeGrid(LevelData.mapIndexForLevel(level))
        resetPositions()
        chompCounter = 0
        transitionTo(GameState.READY)
        onSoundEvent(SoundEvent.INTRO)
    }

    fun requestDirection(direction: Direction) {
        nextPacDir = direction
    }

    fun pauseGame() {
        if (state == GameState.PLAYING || state == GameState.READY) {
            state = GameState.PAUSED
            onSoundEvent(SoundEvent.STOP_ALL)
        }
    }

    fun resumeGame() {
        if (state == GameState.PAUSED) {
            state = GameState.PLAYING
        }
    }

    fun togglePause() {
        when (state) {
            GameState.PLAYING, GameState.READY -> pauseGame()
            GameState.PAUSED -> resumeGame()
            else -> Unit
        }
    }

    /**
     * Handles primary tap/confirm button on non-playing overlays
     * (Title, Level Cleared, Game Over, Victory, Paused).
     */
    fun onPrimaryAction(): Boolean {
        return when (state) {
            GameState.TITLE -> {
                startNewGame()
                true
            }
            GameState.PAUSED -> {
                resumeGame()
                true
            }
            GameState.LEVEL_CLEARED -> {
                if (stateTicks < INPUT_GUARD_TICKS) return false
                advanceFromLevelCleared()
                true
            }
            GameState.GAME_OVER, GameState.VICTORY -> {
                if (stateTicks < INPUT_GUARD_TICKS) return false
                startNewGame()
                true
            }
            else -> false
        }
    }

    fun returnToTitle() {
        onSoundEvent(SoundEvent.STOP_ALL)
        transitionTo(GameState.TITLE)
    }

    /** Advances the simulation by exactly one 30 FPS tick. */
    fun tick() {
        stateTicks += 1
        when (state) {
            GameState.TITLE, GameState.PAUSED,
            GameState.LEVEL_CLEARED, GameState.GAME_OVER, GameState.VICTORY -> Unit

            GameState.READY -> {
                if (stateTicks >= READY_TICKS) {
                    transitionTo(GameState.PLAYING)
                }
            }

            GameState.DYING -> {
                dyingTick = stateTicks
                if (stateTicks >= DYING_TICKS) {
                    lives -= 1
                    if (lives <= 0) {
                        lives = 0
                        transitionTo(GameState.GAME_OVER)
                    } else {
                        resetPositions()
                        transitionTo(GameState.READY)
                    }
                }
            }

            GameState.PLAYING -> {
                stepPac()
                if (maze.remainingBeans == 0) {
                    onSoundEvent(SoundEvent.STOP_ALL)
                    if (level >= MAX_LEVEL) {
                        onSoundEvent(SoundEvent.VICTORY)
                        transitionTo(GameState.VICTORY)
                    } else {
                        onSoundEvent(SoundEvent.LEVEL_CLEARED)
                        transitionTo(GameState.LEVEL_CLEARED)
                    }
                    return
                }
                stepGhostsAndCollisions()
            }
        }
    }

    private fun stepPac() {
        // Move Pac-Man forward if not blocked by a wall or ghost-house door
        if (!maze.isBlockedForPac(pacX, pacY, pacDir)) {
            pacX += pacDir.dx * SPEED
            pacY += pacDir.dy * SPEED
            if (pacX > MAX_X) pacX = 0
            if (pacX < 0) pacX = MAX_X
            if (pacY > MAX_Y) pacY = 0
            if (pacY < 0) pacY = MAX_Y

            when (maze.tryEatBeanAt(pacX, pacY, pacDir)) {
                BeanEatResult.SMALL_BEAN -> addScore(SCORE_SMALL_BEAN)
                BeanEatResult.BIG_BEAN -> {
                    addScore(SCORE_SMALL_BEAN)
                    onSoundEvent(SoundEvent.BIG_BEAN)
                    for (ghost in ghosts) {
                        if (ghost.state != GhostState.DEAD) {
                            addScore(SCORE_BIG_BEAN_PER_GHOST)
                            ghost.state = GhostState.FLEE
                            ghost.control = random.nextInt(0, 6)
                        }
                    }
                }
                BeanEatResult.NONE -> Unit
            }
        }

        // Commit buffered turn at tile centers (or immediate 180° reversal)
        val canTurnHere = maze.isTurnAligned(pacX, pacY) && !maze.isBlockedForPac(pacX, pacY, nextPacDir)
        val isReversal = nextPacDir == pacDir.opposite()
        if (canTurnHere || isReversal) {
            pacDir = nextPacDir
        }

        // Chomp cadence matching pyth-man.py
        chompCounter = if (chompCounter < CHOMP_INTERVAL_TICKS) chompCounter + 1 else 1
        if (chompCounter == 1) {
            onSoundEvent(SoundEvent.CHOMP)
        }

        pacPose = if (pacPose < 5) pacPose + 1 else 1
    }

    private fun stepGhostsAndCollisions() {
        ghostStepCounter = if (ghostStepCounter < 10) ghostStepCounter + 1 else 1
        val moveGhostsThisTick = ghostStepCounter != 10

        var pacDied = false
        for (ghost in ghosts) {
            if (ghost.state != GhostState.DEAD &&
                abs(ghost.x - pacX) <= COLLISION_THRESHOLD &&
                abs(ghost.y - pacY) <= COLLISION_THRESHOLD
            ) {
                if (ghost.state != GhostState.FLEE) {
                    pacDied = true
                } else {
                    onSoundEvent(SoundEvent.EAT_GHOST)
                    GhostAi.sendToRespawn(ghost)
                }
            }
            if (moveGhostsThisTick) {
                GhostAi.stepGhost(ghost, pacX, pacY, maze, random)
            }
        }

        // Check post-step collision as well so fast crossings never tunnel through
        if (!pacDied) {
            for (ghost in ghosts) {
                if (ghost.state != GhostState.DEAD &&
                    abs(ghost.x - pacX) <= COLLISION_THRESHOLD &&
                    abs(ghost.y - pacY) <= COLLISION_THRESHOLD
                ) {
                    if (ghost.state != GhostState.FLEE) {
                        pacDied = true
                    } else {
                        onSoundEvent(SoundEvent.EAT_GHOST)
                        GhostAi.sendToRespawn(ghost)
                    }
                }
            }
        }

        if (pacDied) {
            chompCounter = 0
            dyingTick = 0
            onSoundEvent(SoundEvent.STOP_ALL)
            onSoundEvent(SoundEvent.DEATH)
            transitionTo(GameState.DYING)
        }
    }

    private fun advanceFromLevelCleared() {
        level += 1
        if (level > MAX_LEVEL) {
            onSoundEvent(SoundEvent.VICTORY)
            transitionTo(GameState.VICTORY)
        } else {
            maze = MazeGrid(LevelData.mapIndexForLevel(level))
            resetPositions()
            chompCounter = 0
            transitionTo(GameState.READY)
        }
    }

    private fun resetPositions() {
        pacX = PAC_START_X
        pacY = PAC_START_Y
        pacDir = Direction.RIGHT
        nextPacDir = Direction.RIGHT
        pacPose = 5
        ghostStepCounter = 0
        ghosts = GhostAi.spawnGhosts(random)
    }

    private fun addScore(points: Int) {
        score += points
        if (score > highScore) {
            highScore = score
            onHighScoreChanged(highScore)
        }
    }

    private fun transitionTo(newState: GameState) {
        state = newState
        stateTicks = 0
    }
}
