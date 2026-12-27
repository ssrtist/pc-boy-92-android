package com.ssrtist.pythman.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.os.SystemClock
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import com.ssrtist.pythman.engine.Direction
import com.ssrtist.pythman.engine.GameConstants.ATOM
import com.ssrtist.pythman.engine.GameConstants.BEAN_SIZE
import com.ssrtist.pythman.engine.GameConstants.MAX_LEVEL
import com.ssrtist.pythman.engine.GameConstants.SCREEN_HEIGHT
import com.ssrtist.pythman.engine.GameConstants.SCREEN_WIDTH
import com.ssrtist.pythman.engine.GameConstants.UNIT1
import com.ssrtist.pythman.engine.GameConstants.WALL_WIDTH
import com.ssrtist.pythman.engine.GameEngine
import com.ssrtist.pythman.engine.GameState
import com.ssrtist.pythman.engine.GhostState
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

/**
 * Version 1 (Vanilla Pristine) Canvas renderer for PC-Boy.
 * Centers the classic 1024x768 4:3 playfield with a solid low-contrast outer background,
 * original outline sprites, instant swipe steering, and double-tap pause/unpause.
 */
class GameView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var engine: GameEngine? = null
    var onSwipeDirection: ((Direction) -> Unit)? = null
    var onTapOverlay: (() -> Unit)? = null
    var onDoubleTapPauseToggle: (() -> Unit)? = null

    private var frameCounter: Long = 0

    // Touch tracking for instant swipe detection + double-tap pause/unpause
    private var touchStartX = 0f
    private var touchStartY = 0f
    private var downOriginX = 0f
    private var downOriginY = 0f
    private var swipeConsumed = false
    private var lastTapUpTimeMs = 0L
    private var lastTapUpX = 0f
    private var lastTapUpY = 0f

    private val swipeThresholdPx = 28f * resources.displayMetrics.density
    private val touchSlopPx = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    private val doubleTapSlopPx = ViewConfiguration.get(context).scaledDoubleTapSlop.toFloat()
    private val doubleTapTimeoutMs = 300L

    // Reusable drawing primitives
    private val arcRect = RectF()
    private val ghostPath = Path()

    // Solid, low-contrast, non-distracting background outside the centered 4:3 playfield
    private val outerBackgroundColor = Color.rgb(11, 16, 30)

    private val playfieldBgPaint = Paint().apply {
        color = Color.BLACK
        style = Paint.Style.FILL
    }

    private val wallPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(173, 216, 230) // classic lightblue
        style = Paint.Style.STROKE
        strokeWidth = WALL_WIDTH.toFloat()
        strokeCap = Paint.Cap.SQUARE
    }

    private val boxFillPaint = Paint().apply {
        color = Color.BLACK
        style = Paint.Style.FILL
    }

    private val doorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(0, 255, 0) // classic green door
        style = Paint.Style.STROKE
        strokeWidth = (WALL_WIDTH + 1).toFloat()
        strokeCap = Paint.Cap.SQUARE
    }

    private val beanPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(255, 215, 0) // classic gold
        style = Paint.Style.FILL
    }

    private val pacStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.YELLOW
        style = Paint.Style.STROKE
        strokeWidth = 2.6f
        strokeJoin = Paint.Join.ROUND
    }

    private val pacFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(65, 255, 255, 0)
        style = Paint.Style.FILL
    }

    private val ghostRedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(255, 50, 50)
        style = Paint.Style.STROKE
        strokeWidth = 2.4f
        strokeJoin = Paint.Join.ROUND
    }

    private val ghostRedFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(55, 255, 40, 40)
        style = Paint.Style.FILL
    }

    private val ghostFleePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(0, 230, 90)
        style = Paint.Style.STROKE
        strokeWidth = 2.4f
        strokeJoin = Paint.Join.ROUND
    }

    private val ghostFleeFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(60, 0, 230, 90)
        style = Paint.Style.FILL
    }

    private val hudYellowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.YELLOW
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        textSize = 38f
    }

    private val hudCyanPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.CYAN
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        textSize = 28f
    }

    private val overlayScrimPaint = Paint().apply {
        color = Color.argb(185, 0, 0, 0)
        style = Paint.Style.FILL
    }

    private val overlayCardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(10, 14, 28)
        style = Paint.Style.FILL
    }

    private val overlayBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(173, 216, 230)
        style = Paint.Style.STROKE
        strokeWidth = 3f
    }

    private val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.YELLOW
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
        textSize = 68f
    }

    private val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.CYAN
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        textAlign = Paint.Align.CENTER
        textSize = 28f
    }

    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
        textSize = 32f
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        frameCounter++

        // Solid low-contrast background outside the centered 4:3 game area
        canvas.drawColor(outerBackgroundColor)
        val game = engine ?: return

        val scale = min(width / SCREEN_WIDTH.toFloat(), height / SCREEN_HEIGHT.toFloat())
        val offsetX = (width - SCREEN_WIDTH * scale) / 2f
        val offsetY = (height - SCREEN_HEIGHT * scale) / 2f

        canvas.save()
        canvas.translate(offsetX, offsetY)
        canvas.scale(scale, scale)

        // Pure black playfield strictly within the centered 1024x768 game area
        canvas.drawRect(0f, 0f, SCREEN_WIDTH.toFloat(), SCREEN_HEIGHT.toFloat(), playfieldBgPaint)

        drawHud(canvas, game)
        drawMaze(canvas, game)
        drawPellets(canvas, game)

        if (game.state != GameState.TITLE) {
            drawEntities(canvas, game)
            drawLives(canvas, game)
        }

        drawOverlay(canvas, game)

        canvas.restore()
    }

    private fun drawHud(canvas: Canvas, game: GameEngine) {
        hudYellowPaint.textAlign = Paint.Align.LEFT
        canvas.drawText("PC-BOY", 32f, 44f, hudYellowPaint)

        hudCyanPaint.textAlign = Paint.Align.CENTER
        canvas.drawText(
            "LVL ${game.level}/$MAX_LEVEL   HI ${game.highScore}",
            SCREEN_WIDTH / 2f,
            42f,
            hudCyanPaint
        )

        hudYellowPaint.textAlign = Paint.Align.RIGHT
        canvas.drawText(game.score.toString(), SCREEN_WIDTH - 32f, 44f, hudYellowPaint)
    }

    private fun drawMaze(canvas: Canvas, game: GameEngine) {
        val maze = game.maze
        val atomF = ATOM.toFloat()

        for (edge in maze.horizontalWalls) {
            val x1 = edge.col * atomF
            val y = edge.row * atomF
            canvas.drawLine(x1, y, x1 + atomF, y, wallPaint)
        }

        for (edge in maze.verticalWalls) {
            val x = (edge.col + 1) * atomF
            val y1 = edge.row * atomF
            canvas.drawLine(x, y1, x, y1 + atomF, wallPaint)
        }

        for (box in maze.boxes) {
            val l = box.sl * atomF
            val r = box.sr * atomF
            val t = box.su * atomF
            val b = box.sd * atomF
            canvas.drawRect(l, t, r, b, boxFillPaint)
            canvas.drawRect(l, t, r, b, wallPaint)
        }

        val door = maze.doorEdge
        canvas.drawLine(
            door.col * atomF,
            door.row * atomF,
            (door.col + 1) * atomF,
            door.row * atomF,
            doorPaint
        )
    }

    private fun drawPellets(canvas: Canvas, game: GameEngine) {
        val pulse = 1.0f + 0.25f * sin(frameCounter * 0.22f)
        for ((pt, isBig) in game.maze.pellets) {
            val cx = pt.pixelX.toFloat()
            val cy = pt.pixelY.toFloat()
            if (isBig) {
                val r = (BEAN_SIZE * 2.2f) * pulse
                canvas.drawCircle(cx, cy, r, beanPaint)
            } else {
                canvas.drawRect(cx - 2.5f, cy - 2.5f, cx + 2.5f, cy + 2.5f, beanPaint)
            }
        }
    }

    private fun drawEntities(canvas: Canvas, game: GameEngine) {
        if (game.state == GameState.DYING) {
            val dirIdx = (game.dyingTick / 10).coerceIn(0, 3)
            val pose = ((game.dyingTick % 10) / 2 + 1).coerceIn(1, 5)
            drawPacMan(
                canvas,
                game.pacX.toFloat(),
                game.pacY.toFloat(),
                Direction.entries[dirIdx],
                pose,
                UNIT1.toFloat()
            )
            return
        }

        drawPacMan(
            canvas,
            game.pacX.toFloat(),
            game.pacY.toFloat(),
            game.pacDir,
            game.pacPose,
            UNIT1.toFloat()
        )

        for (ghost in game.ghosts) {
            if (ghost.state != GhostState.DEAD) {
                drawGhost(
                    canvas,
                    ghost.x.toFloat(),
                    ghost.y.toFloat(),
                    isFlee = ghost.state == GhostState.FLEE
                )
            }
        }
    }

    private fun drawPacMan(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        dir: Direction,
        pose: Int,
        radius: Float
    ) {
        val mouthHalfDeg = ((5 - pose.coerceIn(1, 5)) * 9f).coerceAtLeast(3f)
        val facingDeg = when (dir) {
            Direction.RIGHT -> 0f
            Direction.DOWN -> 90f
            Direction.LEFT -> 180f
            Direction.UP -> 270f
        }
        val startAngle = facingDeg + mouthHalfDeg
        val sweepAngle = 360f - 2f * mouthHalfDeg

        arcRect.set(cx - radius, cy - radius, cx + radius, cy + radius)
        canvas.drawArc(arcRect, startAngle, sweepAngle, true, pacFillPaint)
        canvas.drawArc(arcRect, startAngle, sweepAngle, false, pacStrokePaint)

        val a1Rad = Math.toRadians(startAngle.toDouble())
        val a2Rad = Math.toRadians((startAngle + sweepAngle).toDouble())
        canvas.drawLine(
            cx, cy,
            cx + radius * cos(a1Rad).toFloat(),
            cy + radius * sin(a1Rad).toFloat(),
            pacStrokePaint
        )
        canvas.drawLine(
            cx, cy,
            cx + radius * cos(a2Rad).toFloat(),
            cy + radius * sin(a2Rad).toFloat(),
            pacStrokePaint
        )
    }

    private fun drawGhost(canvas: Canvas, cx: Float, cy: Float, isFlee: Boolean) {
        val u = UNIT1.toFloat()
        val strokePaint = if (isFlee) ghostFleePaint else ghostRedPaint
        val fillPaint = if (isFlee) ghostFleeFillPaint else ghostRedFillPaint

        ghostPath.reset()
        arcRect.set(cx - u, cy - u, cx + u, cy + u)
        ghostPath.arcTo(arcRect, 180f, 180f, true)
        ghostPath.lineTo(cx + u, cy + u)
        val stepX = (2f * u) / 5f
        val notchY = cy + u - (2f * u) / 6f
        ghostPath.lineTo(cx + u - stepX, notchY)
        ghostPath.lineTo(cx + u - 2f * stepX, cy + u)
        ghostPath.lineTo(cx + u - 3f * stepX, notchY)
        ghostPath.lineTo(cx + u - 4f * stepX, cy + u)
        ghostPath.lineTo(cx - u, cy + u)
        ghostPath.close()

        canvas.drawPath(ghostPath, fillPaint)
        canvas.drawPath(ghostPath, strokePaint)

        val eyeR = u / 3.2f
        canvas.drawCircle(cx - u / 2.2f, cy - u * 0.08f, eyeR, strokePaint)
        canvas.drawCircle(cx + u / 2.2f, cy - u * 0.08f, eyeR, strokePaint)
    }

    private fun drawLives(canvas: Canvas, game: GameEngine) {
        val y = 11 * ATOM + ATOM / 2f
        val iconRadius = UNIT1 * 0.72f
        for (i in 1 until game.lives) {
            val x = i * ATOM + ATOM / 2f
            drawPacMan(canvas, x, y, Direction.RIGHT, pose = 2, radius = iconRadius)
        }
    }

    private fun drawOverlay(canvas: Canvas, game: GameEngine) {
        val cx = SCREEN_WIDTH / 2f
        when (game.state) {
            GameState.TITLE -> {
                canvas.drawRect(0f, 0f, SCREEN_WIDTH.toFloat(), SCREEN_HEIGHT.toFloat(), overlayScrimPaint)
                drawCard(canvas, 140f, 120f, SCREEN_WIDTH - 140f, SCREEN_HEIGHT - 120f)
                canvas.drawText("PC-BOY", cx, 240f, titlePaint)
                canvas.drawText("Version 1.0  •  By ssrtist", cx, 305f, subtitlePaint)
                canvas.drawText("Copyright SillyMelon Inc. 1992-2025", cx, 348f, subtitlePaint)

                drawPacMan(canvas, cx - 90f, 425f, Direction.RIGHT, 2, 26f)
                drawGhost(canvas, cx + 10f, 425f, isFlee = false)
                drawGhost(canvas, cx + 90f, 425f, isFlee = true)

                canvas.drawText("Swipe to move  •  Double-tap to pause", cx, 515f, subtitlePaint)
                if (game.highScore > 0) {
                    canvas.drawText("HIGH SCORE: ${game.highScore}", cx, 560f, hudYellowPaint.apply {
                        textAlign = Paint.Align.CENTER
                    })
                }
                if ((frameCounter / 15) % 2 == 0L) {
                    canvas.drawText("TAP TO START", cx, 615f, bodyPaint)
                }
            }

            GameState.READY -> {
                drawCard(canvas, cx - 170f, 340f, cx + 170f, 420f)
                canvas.drawText("READY!", cx, 395f, hudYellowPaint.apply {
                    textAlign = Paint.Align.CENTER
                })
            }

            GameState.PAUSED -> {
                canvas.drawRect(0f, 0f, SCREEN_WIDTH.toFloat(), SCREEN_HEIGHT.toFloat(), overlayScrimPaint)
                drawCard(canvas, cx - 265f, 270f, cx + 265f, 470f)
                canvas.drawText("PAUSED", cx, 355f, titlePaint)
                canvas.drawText("Double-tap to Resume", cx, 425f, bodyPaint)
            }

            GameState.LEVEL_CLEARED -> {
                canvas.drawRect(0f, 0f, SCREEN_WIDTH.toFloat(), SCREEN_HEIGHT.toFloat(), overlayScrimPaint)
                drawCard(canvas, cx - 310f, 250f, cx + 310f, 495f)
                canvas.drawText("LEVEL CLEARED", cx, 345f, titlePaint)
                canvas.drawText("SCORE: ${game.score}", cx, 405f, subtitlePaint)
                canvas.drawText("Tap for Level ${game.level + 1}", cx, 460f, bodyPaint)
            }

            GameState.GAME_OVER -> {
                canvas.drawRect(0f, 0f, SCREEN_WIDTH.toFloat(), SCREEN_HEIGHT.toFloat(), overlayScrimPaint)
                drawCard(canvas, cx - 300f, 230f, cx + 300f, 520f)
                canvas.drawText("GAME OVER", cx, 325f, titlePaint)
                canvas.drawText("YOUR SCORE: ${game.score}", cx, 390f, subtitlePaint)
                canvas.drawText("HIGH SCORE: ${game.highScore}", cx, 432f, subtitlePaint)
                canvas.drawText("Tap to Play Again", cx, 488f, bodyPaint)
            }

            GameState.VICTORY -> {
                canvas.drawRect(0f, 0f, SCREEN_WIDTH.toFloat(), SCREEN_HEIGHT.toFloat(), overlayScrimPaint)
                drawCard(canvas, cx - 300f, 230f, cx + 300f, 520f)
                canvas.drawText("YOU WIN!", cx, 325f, titlePaint)
                canvas.drawText("FINAL SCORE: ${game.score}", cx, 390f, subtitlePaint)
                canvas.drawText("HIGH SCORE: ${game.highScore}", cx, 432f, subtitlePaint)
                canvas.drawText("Tap to Play Again", cx, 488f, bodyPaint)
            }

            GameState.PLAYING, GameState.DYING -> Unit
        }
    }

    private fun drawCard(canvas: Canvas, left: Float, top: Float, right: Float, bottom: Float) {
        arcRect.set(left, top, right, bottom)
        canvas.drawRoundRect(arcRect, 18f, 18f, overlayCardPaint)
        canvas.drawRoundRect(arcRect, 18f, 18f, overlayBorderPaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val game = engine ?: return super.onTouchEvent(event)
        val isModalOverlay = game.state == GameState.TITLE ||
            game.state == GameState.LEVEL_CLEARED ||
            game.state == GameState.GAME_OVER ||
            game.state == GameState.VICTORY
        val canDoubleTapToggle = game.state == GameState.PLAYING ||
            game.state == GameState.READY ||
            game.state == GameState.PAUSED

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                touchStartX = event.x
                touchStartY = event.y
                downOriginX = event.x
                downOriginY = event.y
                swipeConsumed = false
                if (isModalOverlay) {
                    lastTapUpTimeMs = 0L
                    onTapOverlay?.invoke()
                    swipeConsumed = true
                }
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                if (game.state == GameState.PLAYING || game.state == GameState.READY) {
                    val dx = event.x - touchStartX
                    val dy = event.y - touchStartY
                    if (abs(dx) >= swipeThresholdPx || abs(dy) >= swipeThresholdPx) {
                        val dir = if (abs(dx) > abs(dy)) {
                            if (dx > 0) Direction.RIGHT else Direction.LEFT
                        } else {
                            if (dy > 0) Direction.DOWN else Direction.UP
                        }
                        onSwipeDirection?.invoke(dir)
                        touchStartX = event.x
                        touchStartY = event.y
                        swipeConsumed = true
                        lastTapUpTimeMs = 0L
                    }
                }
                return true
            }

            MotionEvent.ACTION_UP -> {
                if (!swipeConsumed && canDoubleTapToggle) {
                    val moveDist = hypot(event.x - downOriginX, event.y - downOriginY)
                    if (moveDist <= touchSlopPx) {
                        val now = SystemClock.uptimeMillis()
                        val tapDist = hypot(event.x - lastTapUpX, event.y - lastTapUpY)
                        if (now - lastTapUpTimeMs <= doubleTapTimeoutMs && tapDist <= doubleTapSlopPx) {
                            lastTapUpTimeMs = 0L
                            onDoubleTapPauseToggle?.invoke()
                        } else {
                            lastTapUpTimeMs = now
                            lastTapUpX = event.x
                            lastTapUpY = event.y
                        }
                    } else {
                        lastTapUpTimeMs = 0L
                    }
                }
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                lastTapUpTimeMs = 0L
                return true
            }
        }
        return super.onTouchEvent(event)
    }
}
