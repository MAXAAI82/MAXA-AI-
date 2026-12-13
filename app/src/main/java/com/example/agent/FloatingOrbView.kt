package com.example.agent

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.animation.LinearInterpolator
import com.example.ui.components.OrbVoiceState
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Lightweight 60fps 3D Glossy Floating Mini-Orb rendered inside [android.view.WindowManager].
 *
 * Features:
 * - Multi-layered 3D radial glass sphere, bright cyan/electric-blue core, specular highlight,
 *   tilted 3D rotating orbital rings, and voice-state-reactive ambient ripples.
 * - Smooth drag-anywhere touch handling, single-tap to toggle listening, and long-press to open Nexus AI.
 */
@SuppressLint("ViewConstructor")
class FloatingOrbView(
    context: Context,
    private val onSingleTap: () -> Unit,
    private val onLongPressOpenApp: () -> Unit,
    private val onDragMove: (dx: Int, dy: Int) -> Unit
) : View(context) {

    private var voiceState: OrbVoiceState = OrbVoiceState.IDLE
    private var audioLevel: Float = 0f
    private var animPhase: Float = 0f

    private val density = context.resources.displayMetrics.density
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop

    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val spherePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val corePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val specularPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val wavePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }

    private val ringRect = RectF()
    private val shaderMatrix = Matrix()

    private val animator = ValueAnimator.ofFloat(0f, 360f).apply {
        duration = 3200L
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener { va ->
            animPhase = va.animatedValue as Float
            invalidate()
        }
    }

    // Drag vs Tap vs Long-Press touch tracking
    private var downRawX = 0f
    private var downRawY = 0f
    private var lastRawX = 0f
    private var lastRawY = 0f
    private var isDragging = false
    private var longPressTriggered = false

    private val longPressRunnable = Runnable {
        if (!isDragging) {
            longPressTriggered = true
            performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
            onLongPressOpenApp()
        }
    }

    init {
        isClickable = true
        isFocusable = false
        contentDescription = "MAXA AI floating voice orb"
    }

    fun updateVoiceState(state: OrbVoiceState) {
        if (voiceState != state) {
            voiceState = state
            invalidate()
        }
    }

    fun updateAudioLevel(level: Float) {
        audioLevel = level.coerceIn(0f, 1f)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (!animator.isStarted) {
            animator.start()
        }
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(longPressRunnable)
        animator.cancel()
        super.onDetachedFromWindow()
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downRawX = event.rawX
                downRawY = event.rawY
                lastRawX = event.rawX
                lastRawY = event.rawY
                isDragging = false
                longPressTriggered = false
                animate().scaleX(0.92f).scaleY(0.92f).setDuration(90L).start()
                postDelayed(longPressRunnable, 520L)
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                val totalDx = event.rawX - downRawX
                val totalDy = event.rawY - downRawY
                if (!isDragging && (abs(totalDx) > touchSlop || abs(totalDy) > touchSlop)) {
                    isDragging = true
                    removeCallbacks(longPressRunnable)
                }
                if (isDragging) {
                    val stepDx = (event.rawX - lastRawX).toInt()
                    val stepDy = (event.rawY - lastRawY).toInt()
                    if (stepDx != 0 || stepDy != 0) {
                        onDragMove(stepDx, stepDy)
                        lastRawX = event.rawX
                        lastRawY = event.rawY
                    }
                }
                return true
            }

            MotionEvent.ACTION_UP -> {
                removeCallbacks(longPressRunnable)
                animate().scaleX(1f).scaleY(1f).setDuration(130L).start()
                if (!isDragging && !longPressTriggered) {
                    performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                    onSingleTap()
                }
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                removeCallbacks(longPressRunnable)
                animate().scaleX(1f).scaleY(1f).setDuration(130L).start()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width * 0.5f
        val cy = height * 0.5f
        val maxRadius = minOf(width, height) * 0.5f
        val rad = Math.toRadians(animPhase.toDouble())
        val breathe = (sin(rad * 2.0).toFloat() * 0.5f + 0.5f)

        val orbRadius = maxRadius * (0.64f + when (voiceState) {
            OrbVoiceState.LISTENING -> 0.04f + audioLevel * 0.06f
            OrbVoiceState.SPEAKING -> 0.03f + breathe * 0.04f
            OrbVoiceState.THINKING -> 0.02f
            OrbVoiceState.IDLE -> breathe * 0.015f
        })

        val (primaryGlow, ringAccent, coreHighlight) = when (voiceState) {
            OrbVoiceState.LISTENING -> Triple(
                Color.parseColor("#10B981"),
                Color.parseColor("#34D399"),
                Color.parseColor("#A7F3D0")
            )

            OrbVoiceState.THINKING -> Triple(
                Color.parseColor("#3B82F6"),
                Color.parseColor("#60A5FA"),
                Color.parseColor("#E0F2FE")
            )

            OrbVoiceState.SPEAKING -> Triple(
                Color.parseColor("#22D3EE"),
                Color.parseColor("#38BDF8"),
                Color.parseColor("#FFFFFF")
            )

            OrbVoiceState.IDLE -> Triple(
                Color.parseColor("#06B6D4"),
                Color.parseColor("#3B82F6"),
                Color.parseColor("#CFFAFE")
            )
        }

        // 1. Ambient outer holographic halo glow
        glowPaint.shader = RadialGradient(
            cx,
            cy,
            maxRadius,
            intArrayOf(
                withAlpha(primaryGlow, if (voiceState == OrbVoiceState.IDLE) 115 else 185),
                withAlpha(Color.parseColor("#1D4ED8"), 55),
                Color.TRANSPARENT
            ),
            floatArrayOf(0.45f, 0.78f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, maxRadius, glowPaint)

        // 2. Active voice ripple waves for Listening / Speaking
        if (voiceState == OrbVoiceState.LISTENING || voiceState == OrbVoiceState.SPEAKING) {
            val waveProgress = (animPhase % 180f) / 180f
            val waveRadius = orbRadius + (maxRadius - orbRadius) * waveProgress
            wavePaint.color = withAlpha(ringAccent, ((1f - waveProgress) * 195).toInt())
            wavePaint.strokeWidth = (2.2f * density) * (1f - waveProgress * 0.5f)
            canvas.drawCircle(cx, cy, waveRadius, wavePaint)
        }

        // 3. Deep 3D Glossy Glass Sphere Body
        spherePaint.shader = RadialGradient(
            cx - orbRadius * 0.28f,
            cy - orbRadius * 0.32f,
            orbRadius * 1.35f,
            intArrayOf(
                Color.parseColor("#67E8F9"),
                Color.parseColor("#2563EB"),
                Color.parseColor("#0F2454"),
                Color.parseColor("#060B18")
            ),
            floatArrayOf(0f, 0.36f, 0.74f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, orbRadius, spherePaint)

        // 4. Inner Glowing Energy Core
        val coreR = orbRadius * (0.36f + breathe * 0.08f + audioLevel * 0.10f)
        corePaint.shader = RadialGradient(
            cx,
            cy,
            coreR,
            intArrayOf(
                coreHighlight,
                withAlpha(ringAccent, 210),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.52f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, coreR, corePaint)

        // 5. Tilted 3D Rotating Orbital Rings
        val speedMultiplier = if (voiceState == OrbVoiceState.THINKING) 3.2f else 1.15f
        val spinAngle = (animPhase * speedMultiplier) % 360f

        canvas.save()
        canvas.rotate(-24f + sin(rad).toFloat() * 6f, cx, cy)
        ringRect.set(cx - orbRadius * 1.16f, cy - orbRadius * 0.40f, cx + orbRadius * 1.16f, cy + orbRadius * 0.40f)
        val ringShader1 = SweepGradient(
            cx,
            cy,
            intArrayOf(
                Color.TRANSPARENT,
                withAlpha(ringAccent, 235),
                Color.WHITE,
                withAlpha(primaryGlow, 150),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.28f, 0.48f, 0.72f, 1f)
        )
        shaderMatrix.setRotate(spinAngle, cx, cy)
        ringShader1.setLocalMatrix(shaderMatrix)
        ringPaint.shader = ringShader1
        ringPaint.strokeWidth = 2.0f * density
        canvas.drawOval(ringRect, ringPaint)
        canvas.restore()

        canvas.save()
        canvas.rotate(34f + cos(rad).toFloat() * 5f, cx, cy)
        ringRect.set(cx - orbRadius * 1.06f, cy - orbRadius * 0.34f, cx + orbRadius * 1.06f, cy + orbRadius * 0.34f)
        val ringShader2 = SweepGradient(
            cx,
            cy,
            intArrayOf(
                Color.TRANSPARENT,
                withAlpha(Color.parseColor("#60A5FA"), 195),
                Color.WHITE,
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.35f, 0.52f, 1f)
        )
        shaderMatrix.setRotate(-spinAngle * 1.2f, cx, cy)
        ringShader2.setLocalMatrix(shaderMatrix)
        ringPaint.shader = ringShader2
        ringPaint.strokeWidth = 1.5f * density
        canvas.drawOval(ringRect, ringPaint)
        canvas.restore()

        // 6. Glossy Top-Left Specular Glass Highlight
        val specCx = cx - orbRadius * 0.30f
        val specCy = cy - orbRadius * 0.34f
        val specR = orbRadius * 0.34f
        specularPaint.shader = RadialGradient(
            specCx,
            specCy,
            specR,
            intArrayOf(
                Color.argb(215, 255, 255, 255),
                Color.argb(65, 224, 242, 254),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(specCx, specCy, specR, specularPaint)
    }

    private fun withAlpha(color: Int, alpha: Int): Int {
        return Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))
    }
}
