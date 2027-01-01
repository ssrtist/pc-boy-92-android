package com.ssrtist.pythman.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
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
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Version 2 Canvas renderer for PC-Boy.
 * - Brief launch splash screen with game metadata (UI-only, zero gameplay changes)
 * - Strictly centered 1024x768 4:3 playfield framed by a subtle retro blueprint bezel
 * - Solid-filled PC-Boy and ghost sprites (matching the original 1992 Pascal FLOODFILL)
 * - Instant swipe steering + zero-lag double-tap pause/unpause
 */
class GameView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var engine: GameEngine? = null
    var onSwipeDirection: ((Direction) -> Unit)? = null
    var onTapOverlay: (() -> Unit)? = null
    var onDoubleTapPauseToggle: (() -> Unit)? = null
    var onSplashFinished: (() -> Unit)? = null

    private var frameCounter: Long = 0

    // Brief launch splash state (purely visual presentation before TITLE screen)
    private var splashActive = true
    private var splashStartMs = SystemClock.uptimeMillis()
    private val splashDurationMs = 2000L
    private val splashFadeMs = 250L
    private val splashSkipGuardMs = 350L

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
    private val viewportRect = RectF()
    private val splashRect = RectF()
    private val ghostPath = Path()
    private val bezelPath = Path()

    // Pronounced yet non-distracting outer midnight-navy vignette + retro blueprint grid
    private val outerVignettePaint = Paint().apply {
        style = Paint.Style.FILL
    }

    private val outerGridPaint = Paint().apply {
        color = Color.argb(24, 135, 206, 235) // ~9% opacity subtle uniform blueprint grid
        style = Paint.Style.STROKE
        strokeWidth = max(1f, resources.displayMetrics.density * 0.8f)
    }

    private val bezelGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(64, 54, 189, 242)
        style = Paint.Style.STROKE
        strokeWidth = 7f * resources.displayMetrics.density
        strokeCap = Paint.Cap.BUTT
    }

    private val bezelBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(235, 54, 189, 242)
        style = Paint.Style.STROKE
        strokeWidth = 2.2f * resources.displayMetrics.density
        strokeCap = Paint.Cap.BUTT
    }

    private val cornerTickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(145, 96, 198, 240)
        style = Paint.Style.STROKE
        strokeWidth = 1.4f * resources.displayMetrics.density
        strokeCap = Paint.Cap.SQUARE
    }

    private val playfieldBgPaint = Paint().apply {
        color = Color.BLACK
        style = Paint.Style.FILL
    }

    // 3-pass hollow double-rail neon-cyan maze wall paints (matching landscape mockup)
    private val wallGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(52, 50, 194, 244)
        style = Paint.Style.STROKE
        strokeWidth = 14f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private val wallOuterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(50, 194, 244) // crisp arcade cyan
        style = Paint.Style.STROKE
        strokeWidth = 9f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private val wallInnerCutoutPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        style = Paint.Style.STROKE
        strokeWidth = 4.6f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private val boxFillPaint = Paint().apply {
        color = Color.BLACK
        style = Paint.Style.FILL
    }

    private val doorGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(72, 0, 255, 85)
        style = Paint.Style.STROKE
        strokeWidth = 9f
        strokeCap = Paint.Cap.ROUND
    }

    private val doorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(0, 245, 90) // classic green door
        style = Paint.Style.STROKE
        strokeWidth = (WALL_WIDTH + 1.5f)
        strokeCap = Paint.Cap.ROUND
    }

    private val beanPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(255, 215, 0) // classic gold
        style = Paint.Style.FILL
    }

    // Solid-filled PC-Boy and Ghost paints (matching 1992 Pascal FLOODFILL)
    private val pacSolidPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.YELLOW
        style = Paint.Style.FILL
    }

    private val ghostRedSolidPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(255, 46, 46)
        style = Paint.Style.FILL
    }

    private val ghostFleeSolidPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(0, 230, 90)
        style = Paint.Style.FILL
    }

    private val ghostEyeWhitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.FILL
    }

    private val ghostPupilPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(10, 22, 64)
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
        color = Color.rgb(10, 15, 30)
        style = Paint.Style.FILL
    }

    private val overlayBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(135, 206, 235)
        style = Paint.Style.STROKE
        strokeWidth = 3f
    }

    private val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.YELLOW
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
        textSize = 72f
    }

    private val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.CYAN
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        textAlign = Paint.Align.CENTER
        textSize = 27f
    }

    private val dimHintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(185, 173, 216, 230)
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        textAlign = Paint.Align.CENTER
        textSize = 22f
    }

    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
        textSize = 32f
    }

    private val progressTrackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(16, 24, 46)
        style = Paint.Style.FILL
    }

    private val progressBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(135, 206, 235)
        style = Paint.Style.STROKE
        strokeWidth = 2.5f
    }

    private val progressFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(255, 215, 0)
        style = Paint.Style.FILL
    }

    private val paradeTrackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(60, 135, 206, 235)
        style = Paint.Style.FILL
    }

    val isShowingSplash: Boolean
        get() = splashActive

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && h > 0) {
            outerVignettePaint.shader = RadialGradient(
                w / 2f,
                h / 2f,
                max(w, h) * 0.75f,
                intArrayOf(
                    Color.rgb(20, 34, 68),
                    Color.rgb(12, 22, 48),
                    Color.rgb(6, 11, 26)
                ),
                floatArrayOf(0f, 0.56f, 1f),
                Shader.TileMode.CLAMP
            )
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        frameCounter++

        // 1. Pronounced yet non-distracting outer background (midnight vignette + blueprint grid)
        drawOuterBackground(canvas)

        val game = engine ?: return

        val marginPx = 8f * resources.displayMetrics.density
        val availW = max(1f, width - marginPx * 2f)
        val availH = max(1f, height - marginPx * 2f)
        val scale = min(availW / SCREEN_WIDTH.toFloat(), availH / SCREEN_HEIGHT.toFloat())
        val vpW = SCREEN_WIDTH * scale
        val vpH = SCREEN_HEIGHT * scale
        val offsetX = (width - vpW) / 2f
        val offsetY = (height - vpH) / 2f

        // Check splash screen timer
        if (splashActive) {
            val elapsed = SystemClock.uptimeMillis() - splashStartMs
            val totalMs = splashDurationMs + splashFadeMs
            if (elapsed >= totalMs) {
                finishSplash()
            } else {
                // Draw the underlying centered game viewport first so fade-out transitions smoothly
                drawCenteredGameViewport(canvas, game, offsetX, offsetY, vpW, vpH, scale)
                val alpha = if (elapsed <= splashDurationMs) {
                    255
                } else {
                    val fadeProgress = (elapsed - splashDurationMs).toFloat() / splashFadeMs
                    ((1f - fadeProgress).coerceIn(0f, 1f) * 255).toInt()
                }
                val progress = (elapsed.toFloat() / splashDurationMs).coerceIn(0f, 1f)
                drawSplashOverlay(canvas, offsetX, offsetY, scale, progress, alpha)
                return
            }
        }

        drawCenteredGameViewport(canvas, game, offsetX, offsetY, vpW, vpH, scale)
    }

    private fun drawOuterBackground(canvas: Canvas) {
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), outerVignettePaint)

        // Subtle uniform retro blueprint grid (matching landscape mockup)
        val step = 32f * resources.displayMetrics.density
        val cx = width / 2f
        val cy = height / 2f
        val halfCols = kotlin.math.ceil(cx / step).toInt()
        val halfRows = kotlin.math.ceil(cy / step).toInt()

        for (col in -halfCols..halfCols) {
            val x = cx + col * step
            if (x in 0f..width.toFloat()) {
                canvas.drawLine(x, 0f, x, height.toFloat(), outerGridPaint)
            }
        }
        for (row in -halfRows..halfRows) {
            val y = cy + row * step
            if (y in 0f..height.toFloat()) {
                canvas.drawLine(0f, y, width.toFloat(), y, outerGridPaint)
            }
        }
    }

    private fun drawCenteredGameViewport(
        canvas: Canvas,
        game: GameEngine,
        offsetX: Float,
        offsetY: Float,
        vpW: Float,
        vpH: Float,
        scale: Float
    ) {
        val cornerRadius = 10f * resources.displayMetrics.density
        viewportRect.set(offsetX, offsetY, offsetX + vpW, offsetY + vpH)

        // Pure-black 4:3 playfield clipped cleanly inside bezel
        canvas.drawRoundRect(viewportRect, cornerRadius, cornerRadius, playfieldBgPaint)

        canvas.save()
        canvas.clipRect(viewportRect)
        canvas.translate(offsetX, offsetY)
        canvas.scale(scale, scale)

        drawHud(canvas, game)
        drawMaze(canvas, game)
        drawPellets(canvas, game)

        if (game.state != GameState.TITLE) {
            drawEntities(canvas, game)
            drawLives(canvas, game)
        }

        drawOverlay(canvas, game)
        canvas.restore()

        // Glowing light-blue arcade bezel with open left/right gaps for the Row 6 side portals
        val portalTopY = offsetY + 6f * ATOM * scale
        val portalBottomY = offsetY + 7f * ATOM * scale
        buildOpenPortalBezelPath(viewportRect, cornerRadius, portalTopY, portalBottomY)
        canvas.drawPath(bezelPath, bezelGlowPaint)
        canvas.drawPath(bezelPath, bezelBorderPaint)
        drawCornerBrackets(canvas, viewportRect)
    }

    private fun buildOpenPortalBezelPath(
        rect: RectF,
        cr: Float,
        portalTopY: Float,
        portalBottomY: Float
    ) {
        val l = rect.left
        val t = rect.top
        val r = rect.right
        val b = rect.bottom
        val d = cr * 2f

        bezelPath.reset()
        // Upper U-arch: left portal top -> top-left corner -> top edge -> top-right corner -> right portal top
        bezelPath.moveTo(l, portalTopY)
        bezelPath.lineTo(l, t + cr)
        arcRect.set(l, t, l + d, t + d)
        bezelPath.arcTo(arcRect, 180f, 90f, false)
        bezelPath.lineTo(r - cr, t)
        arcRect.set(r - d, t, r, t + d)
        bezelPath.arcTo(arcRect, 270f, 90f, false)
        bezelPath.lineTo(r, portalTopY)

        // Lower U-arch: right portal bottom -> bottom-right corner -> bottom edge -> bottom-left corner -> left portal bottom
        bezelPath.moveTo(r, portalBottomY)
        bezelPath.lineTo(r, b - cr)
        arcRect.set(r - d, b - d, r, b)
        bezelPath.arcTo(arcRect, 0f, 90f, false)
        bezelPath.lineTo(l + cr, b)
        arcRect.set(l, b - d, l + d, b)
        bezelPath.arcTo(arcRect, 90f, 90f, false)
        bezelPath.lineTo(l, portalBottomY)
    }

    private fun drawCornerBrackets(canvas: Canvas, rect: RectF) {
        val pad = 6f * resources.displayMetrics.density
        val len = 12f * resources.displayMetrics.density
        val l = rect.left - pad
        val t = rect.top - pad
        val r = rect.right + pad
        val b = rect.bottom + pad

        // Top-left
        canvas.drawLine(l, t, l + len, t, cornerTickPaint)
        canvas.drawLine(l, t, l, t + len, cornerTickPaint)
        // Top-right
        canvas.drawLine(r - len, t, r, t, cornerTickPaint)
        canvas.drawLine(r, t, r, t + len, cornerTickPaint)
        // Bottom-left
        canvas.drawLine(l, b, l + len, b, cornerTickPaint)
        canvas.drawLine(l, b - len, l, b, cornerTickPaint)
        // Bottom-right
        canvas.drawLine(r - len, b, r, b, cornerTickPaint)
        canvas.drawLine(r, b - len, r, b, cornerTickPaint)
    }

    private fun drawSplashOverlay(
        canvas: Canvas,
        offsetX: Float,
        offsetY: Float,
        scale: Float,
        progress: Float,
        alpha: Int
    ) {
        val saveCount = if (alpha < 255) {
            canvas.saveLayerAlpha(0f, 0f, width.toFloat(), height.toFloat(), alpha)
        } else {
            canvas.save()
        }

        // Cover outer screen cleanly with the subtle backdrop during splash
        drawOuterBackground(canvas)

        canvas.translate(offsetX, offsetY)
        canvas.scale(scale, scale)

        val cx = SCREEN_WIDTH / 2f
        splashRect.set(112f, 88f, SCREEN_WIDTH - 112f, SCREEN_HEIGHT - 88f)
        canvas.drawRoundRect(splashRect, 20f, 20f, overlayCardPaint)
        canvas.drawRoundRect(splashRect, 20f, 20f, overlayBorderPaint)

        // Logo
        canvas.drawText("PC-BOY", cx, 210f, titlePaint)

        // Character parade track
        arcRect.set(cx - 230f, 342f, cx + 230f, 356f)
        canvas.drawRoundRect(arcRect, 7f, 7f, paradeTrackPaint)

        val splashPose = ((frameCounter / 4) % 5).toInt() + 1
        drawPacMan(canvas, cx - 155f, 305f, Direction.RIGHT, splashPose, 34f)

        // 3 gold pellets
        for (i in 0..2) {
            val px = cx - 78f + i * 38f
            canvas.drawRoundRect(px - 6f, 299f, px + 6f, 311f, 2f, 2f, beanPaint)
        }

        // Solid-filled red & green ghosts
        drawGhost(canvas, cx + 78f, 305f, Direction.LEFT, isFlee = false, radius = 32f)
        drawGhost(canvas, cx + 162f, 305f, Direction.LEFT, isFlee = true, radius = 32f)

        // Game metadata
        canvas.drawText("Version 2.1  •  By ssrtist", cx, 428f, subtitlePaint)
        canvas.drawText("Classic 1992 Pascal Edition  •  Android Port", cx, 472f, subtitlePaint)
        canvas.drawText("Copyright SillyMelon Inc. 1992-2025", cx, 516f, subtitlePaint)

        // Segmented retro loading progress bar
        val barLeft = cx - 250f
        val barRight = cx + 250f
        val barTop = 562f
        val barBottom = 584f
        arcRect.set(barLeft, barTop, barRight, barBottom)
        canvas.drawRoundRect(arcRect, 8f, 8f, progressTrackPaint)

        val totalSegments = 20
        val filledSegments = (progress * totalSegments).toInt().coerceIn(0, totalSegments)
        val innerPad = 5f
        val gap = 3f
        val segWidth = ((barRight - barLeft - innerPad * 2f) - gap * (totalSegments - 1)) / totalSegments
        for (i in 0 until filledSegments) {
            val sl = barLeft + innerPad + i * (segWidth + gap)
            arcRect.set(sl, barTop + innerPad, sl + segWidth, barBottom - innerPad)
            canvas.drawRoundRect(arcRect, 2f, 2f, progressFillPaint)
        }
        arcRect.set(barLeft, barTop, barRight, barBottom)
        canvas.drawRoundRect(arcRect, 8f, 8f, progressBorderPaint)

        canvas.drawText("Double-tap anytime to pause", cx, 628f, dimHintPaint)

        canvas.restoreToCount(saveCount)
    }

    private fun finishSplash() {
        if (!splashActive) return
        splashActive = false
        onSplashFinished?.invoke()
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
        val boxCorner = 6f

        // Pass 1: Soft outer cyan glow behind walls and rounded boxes
        for (edge in maze.horizontalWalls) {
            val x1 = edge.col * atomF
            val y = edge.row * atomF
            canvas.drawLine(x1, y, x1 + atomF, y, wallGlowPaint)
        }
        for (edge in maze.verticalWalls) {
            val x = (edge.col + 1) * atomF
            val y1 = edge.row * atomF
            canvas.drawLine(x, y1, x, y1 + atomF, wallGlowPaint)
        }
        for (box in maze.boxes) {
            arcRect.set(box.sl * atomF, box.su * atomF, box.sr * atomF, box.sd * atomF)
            canvas.drawRoundRect(arcRect, boxCorner, boxCorner, wallGlowPaint)
        }

        // Pass 2: Crisp neon-cyan outer tube stroke
        for (edge in maze.horizontalWalls) {
            val x1 = edge.col * atomF
            val y = edge.row * atomF
            canvas.drawLine(x1, y, x1 + atomF, y, wallOuterPaint)
        }
        for (edge in maze.verticalWalls) {
            val x = (edge.col + 1) * atomF
            val y1 = edge.row * atomF
            canvas.drawLine(x, y1, x, y1 + atomF, wallOuterPaint)
        }
        for (box in maze.boxes) {
            arcRect.set(box.sl * atomF, box.su * atomF, box.sr * atomF, box.sd * atomF)
            canvas.drawRoundRect(arcRect, boxCorner, boxCorner, boxFillPaint)
            canvas.drawRoundRect(arcRect, boxCorner, boxCorner, wallOuterPaint)
        }

        // Pass 3: Black inner cutout carving walls and boxes into hollow double-rail tubes
        for (edge in maze.horizontalWalls) {
            val x1 = edge.col * atomF
            val y = edge.row * atomF
            canvas.drawLine(x1, y, x1 + atomF, y, wallInnerCutoutPaint)
        }
        for (edge in maze.verticalWalls) {
            val x = (edge.col + 1) * atomF
            val y1 = edge.row * atomF
            canvas.drawLine(x, y1, x, y1 + atomF, wallInnerCutoutPaint)
        }
        for (box in maze.boxes) {
            arcRect.set(box.sl * atomF, box.su * atomF, box.sr * atomF, box.sd * atomF)
            canvas.drawRoundRect(arcRect, boxCorner, boxCorner, wallInnerCutoutPaint)
        }

        // Ghost house door with subtle green glow
        val door = maze.doorEdge
        val dx1 = door.col * atomF
        val dx2 = (door.col + 1) * atomF
        val dy = door.row * atomF
        canvas.drawLine(dx1, dy, dx2, dy, doorGlowPaint)
        canvas.drawLine(dx1, dy, dx2, dy, doorPaint)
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
                    dir = ghost.dir,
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
        canvas.drawArc(arcRect, startAngle, sweepAngle, true, pacSolidPaint)
    }

    private fun drawGhost(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        dir: Direction,
        isFlee: Boolean,
        radius: Float = UNIT1.toFloat()
    ) {
        val u = radius
        val bodyPaint = if (isFlee) ghostFleeSolidPaint else ghostRedSolidPaint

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

        canvas.drawPath(ghostPath, bodyPaint)

        // Solid white eyes + dark pupils shifted gently toward movement direction
        val eyeOffsetX = u * 0.36f
        val eyeY = cy - u * 0.14f
        val eyeRx = u * 0.25f
        val eyeRy = u * 0.31f
        val pupilR = u * 0.13f
        val lookX = dir.dx * (u * 0.09f)
        val lookY = dir.dy * (u * 0.09f)

        arcRect.set(cx - eyeOffsetX - eyeRx, eyeY - eyeRy, cx - eyeOffsetX + eyeRx, eyeY + eyeRy)
        canvas.drawOval(arcRect, ghostEyeWhitePaint)
        canvas.drawCircle(cx - eyeOffsetX + lookX, eyeY + lookY, pupilR, ghostPupilPaint)

        arcRect.set(cx + eyeOffsetX - eyeRx, eyeY - eyeRy, cx + eyeOffsetX + eyeRx, eyeY + eyeRy)
        canvas.drawOval(arcRect, ghostEyeWhitePaint)
        canvas.drawCircle(cx + eyeOffsetX + lookX, eyeY + lookY, pupilR, ghostPupilPaint)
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
                canvas.drawText("Version 2.1  •  By ssrtist", cx, 305f, subtitlePaint)
                canvas.drawText("Copyright SillyMelon Inc. 1992-2025", cx, 348f, subtitlePaint)

                drawPacMan(canvas, cx - 95f, 425f, Direction.RIGHT, 2, 26f)
                drawGhost(canvas, cx + 10f, 425f, Direction.LEFT, isFlee = false)
                drawGhost(canvas, cx + 95f, 425f, Direction.LEFT, isFlee = true)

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
        if (splashActive) {
            if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                val elapsed = SystemClock.uptimeMillis() - splashStartMs
                if (elapsed >= splashSkipGuardMs) {
                    finishSplash()
                    invalidate()
                }
            }
            return true
        }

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
