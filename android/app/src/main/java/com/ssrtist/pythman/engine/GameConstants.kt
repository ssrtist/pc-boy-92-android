package com.ssrtist.pythman.engine

object GameConstants {
    const val FPS = 30
    const val TICK_MS = 1000L / FPS

    const val MAX_LEVEL = 4
    const val SAME_LEVEL = 2
    const val ENEMY_NUM = 4
    const val INITIAL_LIVES = 3

    // Logical canvas dimensions (4:3, matching original 1024x768)
    const val SCREEN_WIDTH = 1024
    const val SCREEN_HEIGHT = 768
    const val GRID_COLS = 16
    const val GRID_ROWS = 12
    const val ATOM = SCREEN_WIDTH / GRID_COLS // 64
    const val HALF_ATOM = ATOM / 2            // 32
    const val UNIT1 = HALF_ATOM - 7           // 25 (sprite radius)
    const val SPEED = ATOM / 8                // 8 px per tick
    const val PIT = ATOM / (SPEED * 2)        // 4 ticks per half-atom
    const val MAX_X = SCREEN_WIDTH - ATOM     // 960
    const val MAX_Y = SCREEN_HEIGHT - ATOM    // 704

    const val WALL_WIDTH = 3
    const val BEAN_SIZE = 3
    const val COLLISION_THRESHOLD = 20

    const val SCORE_SMALL_BEAN = 100
    const val SCORE_BIG_BEAN_PER_GHOST = 2000

    // Spawn coordinates (matching pyth-man.py)
    const val PAC_START_X = ATOM * 8                 // 512
    const val PAC_START_Y = ATOM * 9 - HALF_ATOM     // 544
    const val GHOST_START_X = ATOM * 9 - HALF_ATOM   // 544
    const val GHOST_START_Y = ATOM * 6 - HALF_ATOM   // 352

    // Non-blocking state timer durations (in 30 FPS ticks)
    const val READY_TICKS = 30          // 1.0s
    const val DYING_TICKS = 40          // 4 dirs * 10 frames (~1.33s)
    const val INPUT_GUARD_TICKS = 15    // 0.5s debounce on overlay screens
    const val CHOMP_INTERVAL_TICKS = 18 // matches original chomp cycle
}

enum class Direction(val dx: Int, val dy: Int) {
    UP(0, -1),
    RIGHT(1, 0),
    DOWN(0, 1),
    LEFT(-1, 0);

    /**
     * Exact equivalent of pyth-man.py `chdir(direction, by)`:
     * by=1 turns 90° clockwise, by=2 reverses, by=3 turns 90° counter-clockwise.
     */
    fun turn(by: Int): Direction {
        val values = entries
        val idx = (ordinal + by).mod(values.size)
        return values[idx]
    }

    fun opposite(): Direction = turn(2)
}

enum class GhostState {
    DEAD,
    FOLLOW,
    AROUND,
    FLEE
}

enum class GameState {
    TITLE,
    READY,
    PLAYING,
    PAUSED,
    DYING,
    LEVEL_CLEARED,
    GAME_OVER,
    VICTORY
}

enum class SoundEvent {
    INTRO,
    CHOMP,
    BIG_BEAN,
    EAT_GHOST,
    DEATH,
    LEVEL_CLEARED,
    VICTORY,
    STOP_ALL
}
