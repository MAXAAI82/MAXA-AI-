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
 * Flagship 60fps 3D Glossy Floating Mini-Orb rendered inside [android.view.WindowManager].
 *
 * Features:
 * - Multi-layered 3D radial glass sphere, bright cyan/electric-blue core, top specular highlight,
 *   tilted 3D rotating orbital rings, and distinct voice-state animations:
 *     - LISTENING: Dual staggered emerald-cyan sonar pulse rings + audio-level reactive core pulse
 *     - SPEAKING: Dual harmonic cyan/sky voice waves + luminous shimmering aura + buoyant core beat
 *     - THINKING: High-speed counter-rotating 3D orbital energy rings
 *     - IDLE: Gentle breathing holographic cyan glass sphere
 * - Smooth drag-anywhere touch handling, single-tap action, and long-press to open MAXA AI.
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
    private var smoothedAudioLevel: Float = 0f
    private var animPhase: Float = 0f

    private val density = context.resources.displayMetrics.density
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop

    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val spherePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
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
        duration = 2800L
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener { va ->
            animPhase = va.animatedValue as Float
            smoothedAudioLevel += (audioLevel - smoothedAudioLevel) * 0.24f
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
                animate().scaleX(0.90f).scaleY(0.90f).setDuration(85L).start()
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
        val slowBreathe = (sin(rad * 2.0).toFloat() * 0.5f + 0.5f)
        val speakHarmonic = (sin(rad * 4.0).toFloat() * 0.5f + 0.5f) * 0.65f +
            (cos(rad * 6.0).toFloat() * 0.5f + 0.5f) * 0.35f

        val orbRadius = maxRadius * (0.58f + when (voiceState) {
            OrbVoiceState.LISTENING -> 0.04f + slowBreathe * 0.025f + smoothedAudioLevel * 0.085f
            OrbVoiceState.SPEAKING -> 0.035f + speakHarmonic * 0.065f
            OrbVoiceState.THINKING -> 0.02f + slowBreathe * 0.02f
            OrbVoiceState.IDLE -> slowBreathe * 0.018f
        })

        val (primaryGlow, ringAccent, coreHighlight) = when (voiceState) {
            OrbVoiceState.LISTENING -> Triple(
                Color.parseColor("#10B981"),
                Color.parseColor("#34D399"),
                Color.parseColor("#D1FAE5")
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

        // 1. Ambient outer 3D holographic halo glow
        val haloAlpha = when (voiceState) {
            OrbVoiceState.LISTENING -> (180 + (smoothedAudioLevel * 65).toInt()).coerceAtMost(245)
            OrbVoiceState.SPEAKING -> (170 + (speakHarmonic * 70).toInt()).coerceAtMost(245)
            OrbVoiceState.THINKING -> 175
            OrbVoiceState.IDLE -> 115
        }
        glowPaint.shader = RadialGradient(
            cx,
            cy,
            maxRadius,
            intArrayOf(
                withAlpha(primaryGlow, haloAlpha),
                withAlpha(Color.parseColor("#1D4ED8"), 68),
                Color.TRANSPARENT
            ),
            floatArrayOf(0.42f, 0.76f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, maxRadius, glowPaint)

        // 2. Dual staggered 3D sonar pulse waves when LISTENING or SPEAKING
        if (voiceState == OrbVoiceState.LISTENING || voiceState == OrbVoiceState.SPEAKING) {
            val isSpeaking = voiceState == OrbVoiceState.SPEAKING
            val speedCycle = if (isSpeaking) 144f else 180f
            for (waveIdx in 0..1) {
                val offsetPhase = (animPhase + waveIdx * (speedCycle * 0.5f)) % speedCycle
                val waveProgress = offsetPhase / speedCycle
                val boost = if (isSpeaking) speakHarmonic * 0.14f else smoothedAudioLevel * 0.16f
                val waveRadius = orbRadius + (maxRadius - orbRadius) * (waveProgress * (0.90f + boost)).coerceAtMost(1f)
                val waveAlpha = ((1f - waveProgress) * (if (isSpeaking) 220f else 205f)).toInt()
                wavePaint.color = withAlpha(
                    if (waveIdx == 0) ringAccent else coreHighlight,
                    waveAlpha
                )
                wavePaint.strokeWidth = (2.4f * density) * (1f - waveProgress * 0.55f)
                canvas.drawCircle(cx, cy, waveRadius, wavePaint)
            }
        }

        // 3. Deep 3D Glossy Glass Sphere Body
        spherePaint.shader = RadialGradient(
            cx - orbRadius * 0.28f,
            cy - orbRadius * 0.32f,
            orbRadius * 1.35f,
            when (voiceState) {
                OrbVoiceState.LISTENING -> intArrayOf(
                    Color.parseColor("#6EE7B7"),
                    Color.parseColor("#0D9488"),
                    Color.parseColor("#0F2D3A"),
                    Color.parseColor("#050D17")
                )
                OrbVoiceState.SPEAKING -> intArrayOf(
                    Color.parseColor("#A5F3FC"),
                    Color.parseColor("#0284C7"),
                    Color.parseColor("#102A5C"),
                    Color.parseColor("#060B18")
                )
                else -> intArrayOf(
                    Color.parseColor("#67E8F9"),
                    Color.parseColor("#2563EB"),
                    Color.parseColor("#0F2454"),
                    Color.parseColor("#060B18")
                )
            },
            floatArrayOf(0f, 0.36f, 0.74f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, orbRadius, spherePaint)

        // Subtle luminous outer glass rim bevel
        rimPaint.color = withAlpha(
            ringAccent,
            if (voiceState == OrbVoiceState.IDLE) 130 else 225
        )
        rimPaint.strokeWidth = 1.3f * density
        canvas.drawCircle(cx, cy, orbRadius - (0.6f * density), rimPaint)

        // 4. Inner Glowing Energy Core
        val corePulse = when (voiceState) {
            OrbVoiceState.LISTENING -> 0.38f + slowBreathe * 0.08f + smoothedAudioLevel * 0.16f
            OrbVoiceState.SPEAKING -> 0.40f + speakHarmonic * 0.16f
            OrbVoiceState.THINKING -> 0.36f + slowBreathe * 0.09f
            OrbVoiceState.IDLE -> 0.34f + slowBreathe * 0.06f
        }
        val coreR = orbRadius * corePulse
        corePaint.shader = RadialGradient(
            cx,
            cy,
            coreR,
            intArrayOf(
                coreHighlight,
                withAlpha(ringAccent, 225),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.54f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, coreR, corePaint)

        // 5. Tilted 3D Rotating Orbital Rings
        val speedMultiplier = when (voiceState) {
            OrbVoiceState.THINKING -> 3.6f
            OrbVoiceState.SPEAKING -> 2.1f
            OrbVoiceState.LISTENING -> 1.65f
            OrbVoiceState.IDLE -> 1.1f
        }
        val spinAngle = (animPhase * speedMultiplier) % 360f

        canvas.save()
        canvas.rotate(-24f + sin(rad).toFloat() * 7f, cx, cy)
        ringRect.set(cx - orbRadius * 1.18f, cy - orbRadius * 0.40f, cx + orbRadius * 1.18f, cy + orbRadius * 0.40f)
        val ringShader1 = SweepGradient(
            cx,
            cy,
            intArrayOf(
                Color.TRANSPARENT,
                withAlpha(ringAccent, 240),
                Color.WHITE,
                withAlpha(primaryGlow, 165),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.28f, 0.48f, 0.72f, 1f)
        )
        shaderMatrix.setRotate(spinAngle, cx, cy)
        ringShader1.setLocalMatrix(shaderMatrix)
        ringPaint.shader = ringShader1
        ringPaint.strokeWidth = 2.1f * density
        canvas.drawOval(ringRect, ringPaint)
        canvas.restore()

        canvas.save()
        canvas.rotate(34f + cos(rad).toFloat() * 6f, cx, cy)
        ringRect.set(cx - orbRadius * 1.08f, cy - orbRadius * 0.34f, cx + orbRadius * 1.08f, cy + orbRadius * 0.34f)
        val ringShader2 = SweepGradient(
            cx,
            cy,
            intArrayOf(
                Color.TRANSPARENT,
                withAlpha(Color.parseColor("#60A5FA"), 205),
                Color.WHITE,
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.35f, 0.52f, 1f)
        )
        shaderMatrix.setRotate(-spinAngle * 1.25f, cx, cy)
        ringShader2.setLocalMatrix(shaderMatrix)
        ringPaint.shader = ringShader2
        ringPaint.strokeWidth = 1.6f * density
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
                Color.argb(225, 255, 255, 255),
                Color.argb(72, 224, 242, 254),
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
