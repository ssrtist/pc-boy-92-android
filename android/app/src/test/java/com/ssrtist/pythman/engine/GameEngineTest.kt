package com.ssrtist.pythman.engine

import com.ssrtist.pythman.engine.GameConstants.DYING_TICKS
import com.ssrtist.pythman.engine.GameConstants.INITIAL_LIVES
import com.ssrtist.pythman.engine.GameConstants.READY_TICKS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class GameEngineTest {

    @Test
    fun startNewGameTransitionsThroughReadyToPlaying() {
        val sounds = mutableListOf<SoundEvent>()
        val engine = GameEngine(random = Random(1), onSoundEvent = { sounds.add(it) })
        assertEquals(GameState.TITLE, engine.state)

        engine.startNewGame()
        assertEquals(GameState.READY, engine.state)
        assertEquals(1, engine.level)
        assertEquals(INITIAL_LIVES, engine.lives)
        assertTrue(SoundEvent.INTRO in sounds)

        repeat(READY_TICKS) { engine.tick() }
        assertEquals(GameState.PLAYING, engine.state)
    }

    @Test
    fun pacManMovesEatsBeansAndUpdatesHighScore() {
        var persistedHigh = 0
        val engine = GameEngine(
            initialHighScore = 50,
            random = Random(1),
            onHighScoreChanged = { persistedHigh = it }
        )
        engine.startNewGame()
        repeat(READY_TICKS) { engine.tick() }

        val startX = engine.pacX
        val initialBeans = engine.maze.remainingBeans

        // Move right for several ticks to eat the adjacent pellet
        repeat(8) { engine.tick() }

        assertTrue("Pac-Man should advance right", engine.pacX > startX)
        assertTrue("Pac-Man should eat at least one bean", engine.maze.remainingBeans < initialBeans)
        assertTrue("Score should increase", engine.score >= GameConstants.SCORE_SMALL_BEAN)
        assertEquals(engine.score, engine.highScore)
        assertEquals(engine.score, persistedHigh)
    }

    @Test
    fun pauseAndResumeFreezeAndRestoreSimulation() {
        val engine = GameEngine(random = Random(1))
        engine.startNewGame()
        repeat(READY_TICKS) { engine.tick() }

        engine.pauseGame()
        assertEquals(GameState.PAUSED, engine.state)
        val xBefore = engine.pacX
        repeat(20) { engine.tick() }
        assertEquals(xBefore, engine.pacX)

        engine.resumeGame()
        assertEquals(GameState.PLAYING, engine.state)
        engine.tick()
        assertTrue(engine.pacX != xBefore)
    }

    @Test
    fun immediateReversalWorksMidCorridor() {
        val engine = GameEngine(random = Random(1))
        engine.startNewGame()
        repeat(READY_TICKS) { engine.tick() }

        engine.tick() // moves right by SPEED (8)
        assertEquals(Direction.RIGHT, engine.pacDir)

        engine.requestDirection(Direction.LEFT)
        engine.tick()
        assertEquals(Direction.LEFT, engine.pacDir)
    }

    @Test
    fun ghostCollisionTriggersDeathAndGameOverAfterLastLife() {
        val sounds = mutableListOf<SoundEvent>()
        val engine = GameEngine(random = Random(1), onSoundEvent = { sounds.add(it) })
        engine.startNewGame()

        for (expectedRemainingLives in listOf(2, 1, 0)) {
            repeat(READY_TICKS) { engine.tick() }
            assertEquals(GameState.PLAYING, engine.state)

            // Place an active FOLLOW ghost directly on Pac-Man
            val killer = engine.ghosts.first()
            killer.state = GhostState.FOLLOW
            killer.x = engine.pacX
            killer.y = engine.pacY

            engine.tick()
            assertEquals(GameState.DYING, engine.state)
            assertTrue(SoundEvent.DEATH in sounds)

            repeat(DYING_TICKS) { engine.tick() }
            assertEquals(expectedRemainingLives, engine.lives)
            if (expectedRemainingLives > 0) {
                assertEquals(GameState.READY, engine.state)
            } else {
                assertEquals(GameState.GAME_OVER, engine.state)
            }
        }
    }

    @Test
    fun fleeingGhostGetsEatenAndSentToRespawn() {
        val sounds = mutableListOf<SoundEvent>()
        val engine = GameEngine(random = Random(1), onSoundEvent = { sounds.add(it) })
        engine.startNewGame()
        repeat(READY_TICKS) { engine.tick() }

        val target = engine.ghosts.first()
        target.state = GhostState.FLEE
        target.x = engine.pacX
        target.y = engine.pacY

        engine.tick()
        assertEquals(GameState.PLAYING, engine.state)
        assertEquals(GhostState.DEAD, target.state)
        assertEquals(GameConstants.GHOST_START_X, target.x)
        assertEquals(GameConstants.GHOST_START_Y, target.y)
        assertTrue(SoundEvent.EAT_GHOST in sounds)
    }

    @Test
    fun ghostCadenceMovesNineOfEveryTenTicksAndLevelOneSpeedIs75Percent() {
        val engine = GameEngine(random = Random(42))
        engine.startNewGame()
        assertEquals(0.75f, engine.speedMultiplier, 0.0001f)
        repeat(READY_TICKS) { engine.tick() }
        assertEquals(GameState.PLAYING, engine.state)

        // Move one ghost far away from Pac-Man in a clear horizontal corridor?
        // Easier: place it in the open horizontal corridor on row 6 (y = 6*ATOM + HALF_ATOM) moving RIGHT/LEFT
        val ghost = engine.ghosts.first()
        ghost.state = GhostState.FOLLOW
        ghost.control = 0
        ghost.x = 3 * GameConstants.ATOM + GameConstants.HALF_ATOM
        ghost.y = 6 * GameConstants.ATOM + GameConstants.HALF_ATOM
        ghost.dir = Direction.RIGHT
        ghost.nextDir = Direction.RIGHT

        var movedCount = 0
        repeat(10) {
            val prevX = ghost.x
            val prevY = ghost.y
            engine.tick()
            if (ghost.x != prevX || ghost.y != prevY) {
                movedCount += 1
            }
        }
        assertEquals("Ghosts should move on exactly 9 out of 10 ticks", 9, movedCount)
    }
}
