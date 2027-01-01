package com.ssrtist.pythman

import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Choreographer
import android.view.Gravity
import android.view.KeyEvent
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.ssrtist.pythman.audio.SoundManager
import com.ssrtist.pythman.engine.Direction
import com.ssrtist.pythman.engine.GameConstants
import com.ssrtist.pythman.engine.GameEngine
import com.ssrtist.pythman.engine.GameState
import com.ssrtist.pythman.storage.HighScoreStore
import com.ssrtist.pythman.ui.GameView

class MainActivity : AppCompatActivity(), Choreographer.FrameCallback {

    private lateinit var store: HighScoreStore
    private lateinit var soundManager: SoundManager
    private lateinit var engine: GameEngine

    private lateinit var rootContainer: FrameLayout
    private lateinit var gameView: GameView
    private lateinit var soundButton: TextView

    private var loopRunning = false
    private var lastFrameNanos = 0L
    private var accumulatorNanos = 0L
    private val tickNanos = 1_000_000_000L / GameConstants.FPS

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        store = HighScoreStore(this)
        soundManager = SoundManager(this, initialEnabled = store.soundEnabled)
        engine = GameEngine(
            initialHighScore = store.highScore,
            onSoundEvent = { event -> soundManager.handleEvent(event) },
            onHighScoreChanged = { newHigh -> store.highScore = newHigh }
        )

        buildLayout()
        enableImmersiveFullscreen()
        updateSoundButton()
        registerBackNavigation()
    }

    private fun buildLayout() {
        rootContainer = FrameLayout(this).apply {
            setBackgroundColor(Color.rgb(11, 16, 30))
        }

        gameView = GameView(this).apply {
            engine = this@MainActivity.engine
            onSwipeDirection = { dir ->
                this@MainActivity.engine.requestDirection(dir)
            }
            onTapOverlay = {
                if (this@MainActivity.engine.onPrimaryAction()) {
                    invalidate()
                }
            }
            onDoubleTapPauseToggle = {
                this@MainActivity.engine.togglePause()
                invalidate()
            }
            onSplashFinished = {
                soundButton.visibility = android.view.View.VISIBLE
            }
        }

        soundButton = createSoundButton().apply {
            visibility = if (gameView.isShowingSplash) android.view.View.GONE else android.view.View.VISIBLE
        }

        // GameView fills the entire screen so the 4:3 playfield stays strictly centered
        rootContainer.addView(gameView, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))

        val soundParams = FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.TOP or Gravity.END).apply {
            setMargins(dp(12), dp(12), dp(16), dp(12))
        }
        rootContainer.addView(soundButton, soundParams)

        setContentView(rootContainer)

        // Keep floating SFX button clear of display cutouts without offsetting GameView's center
        ViewCompat.setOnApplyWindowInsetsListener(rootContainer) { _, insets ->
            val cutout = insets.getInsets(WindowInsetsCompat.Type.displayCutout())
            val lp = soundButton.layoutParams as FrameLayout.LayoutParams
            lp.topMargin = dp(12) + cutout.top
            lp.rightMargin = dp(16) + cutout.right
            soundButton.layoutParams = lp
            insets
        }
    }

    private fun createSoundButton(): TextView {
        val bg = GradientDrawable().apply {
            setColor(Color.argb(180, 16, 22, 42))
            setStroke(dp(1), Color.argb(170, 173, 216, 230))
            cornerRadius = dp(16).toFloat()
        }
        return TextView(this).apply {
            text = getString(R.string.sound_on)
            setTextColor(Color.YELLOW)
            textSize = 12f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            background = bg
            setPadding(dp(12), dp(6), dp(12), dp(6))
            setOnClickListener {
                val next = !soundManager.enabled
                soundManager.enabled = next
                store.soundEnabled = next
                updateSoundButton()
            }
        }
    }

    private fun updateSoundButton() {
        soundButton.text = if (soundManager.enabled) {
            getString(R.string.sound_on)
        } else {
            getString(R.string.sound_off)
        }
    }

    private fun enableImmersiveFullscreen() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.hide(WindowInsetsCompat.Type.systemBars())
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    }

    private fun registerBackNavigation() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when (engine.state) {
                    GameState.PLAYING, GameState.READY -> {
                        engine.pauseGame()
                        gameView.invalidate()
                    }
                    GameState.PAUSED, GameState.GAME_OVER, GameState.VICTORY, GameState.LEVEL_CLEARED -> {
                        engine.returnToTitle()
                        gameView.invalidate()
                    }
                    GameState.DYING -> Unit
                    GameState.TITLE -> {
                        isEnabled = false
                        onBackPressedDispatcher.onBackPressed()
                    }
                }
            }
        })
    }

    override fun onResume() {
        super.onResume()
        enableImmersiveFullscreen()
        soundManager.onResume()
        startGameLoop()
    }

    override fun onPause() {
        super.onPause()
        stopGameLoop()
        if (engine.state == GameState.PLAYING || engine.state == GameState.READY) {
            engine.pauseGame()
        }
        soundManager.onPause()
    }

    override fun onDestroy() {
        super.onDestroy()
        stopGameLoop()
        soundManager.release()
    }

    private fun startGameLoop() {
        if (loopRunning) return
        loopRunning = true
        lastFrameNanos = 0L
        accumulatorNanos = 0L
        Choreographer.getInstance().postFrameCallback(this)
    }

    private fun stopGameLoop() {
        if (!loopRunning) return
        loopRunning = false
        Choreographer.getInstance().removeFrameCallback(this)
    }

    override fun doFrame(frameTimeNanos: Long) {
        if (!loopRunning) return

        if (lastFrameNanos != 0L) {
            val delta = (frameTimeNanos - lastFrameNanos).coerceIn(0L, 100_000_000L)
            accumulatorNanos += delta
            while (true) {
                val currentTickNanos = (tickNanos / engine.speedMultiplier).toLong()
                if (accumulatorNanos < currentTickNanos) break
                engine.tick()
                accumulatorNanos -= currentTickNanos
            }
        }
        lastFrameNanos = frameTimeNanos
        gameView.invalidate()
        Choreographer.getInstance().postFrameCallback(this)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (gameView.isShowingSplash) return true
        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_W -> {
                engine.requestDirection(Direction.UP)
                return true
            }
            KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_S -> {
                engine.requestDirection(Direction.DOWN)
                return true
            }
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_A -> {
                engine.requestDirection(Direction.LEFT)
                return true
            }
            KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_D -> {
                engine.requestDirection(Direction.RIGHT)
                return true
            }
            KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_DPAD_CENTER -> {
                if (engine.onPrimaryAction()) {
                    gameView.invalidate()
                    return true
                }
            }
            KeyEvent.KEYCODE_P -> {
                engine.togglePause()
                gameView.invalidate()
                return true
            }
            KeyEvent.KEYCODE_M -> {
                val next = !soundManager.enabled
                soundManager.enabled = next
                store.soundEnabled = next
                updateSoundButton()
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
