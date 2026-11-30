package com.zivvoz.dashx360.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import kotlin.math.sin

/**
 * Recria o fundo 3D animado oficial do Xbox 360:
 * Fitas de luz verdes e translúcidas que fluem lentamente na tela a 60 FPS.
 */
class XboxRibbonsBackgroundView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val ribbonPaint1 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 32f
    }

    private val ribbonPaint2 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 24f
    }

    private val ribbonPaint3 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 14f
    }

    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val path1 = Path()
    private val path2 = Path()
    private val path3 = Path()

    private var time = 0f

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val shader1 = LinearGradient(
            0f, 0f, w.toFloat(), h.toFloat(),
            intArrayOf(
                Color.argb(0, 16, 124, 16),
                Color.argb(160, 93, 194, 30),
                Color.argb(220, 120, 255, 60),
                Color.argb(0, 16, 124, 16)
            ),
            floatArrayOf(0f, 0.4f, 0.6f, 1f),
            Shader.TileMode.CLAMP
        )
        ribbonPaint1.shader = shader1

        val shader2 = LinearGradient(
            0f, h.toFloat(), w.toFloat(), 0f,
            intArrayOf(
                Color.argb(0, 10, 80, 10),
                Color.argb(140, 52, 208, 88),
                Color.argb(180, 93, 194, 30),
                Color.argb(0, 10, 80, 10)
            ),
            floatArrayOf(0f, 0.35f, 0.65f, 1f),
            Shader.TileMode.CLAMP
        )
        ribbonPaint2.shader = shader2

        val shader3 = LinearGradient(
            0f, 0f, w.toFloat(), 0f,
            intArrayOf(
                Color.argb(0, 140, 255, 90),
                Color.argb(190, 200, 255, 160),
                Color.argb(0, 140, 255, 90)
            ),
            null,
            Shader.TileMode.CLAMP
        )
        ribbonPaint3.shader = shader3
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w == 0f || h == 0f) return

        time += 0.02f

        // Desenha a primeira fita curva ondulante
        path1.reset()
        val yStart1 = h * 0.75f + sin(time) * 45f
        path1.moveTo(-50f, yStart1)
        path1.cubicTo(
            w * 0.25f, h * 0.40f + sin(time * 0.8f) * 60f,
            w * 0.65f, h * 0.85f + sin(time * 1.2f) * 50f,
            w + 50f, h * 0.30f + sin(time * 0.9f) * 40f
        )
        canvas.drawPath(path1, ribbonPaint1)

        // Segunda fita (cruzando em profundidade)
        path2.reset()
        val yStart2 = h * 0.35f + sin(time * 1.1f) * 35f
        path2.moveTo(-50f, yStart2)
        path2.cubicTo(
            w * 0.35f, h * 0.80f + sin(time * 0.7f) * 55f,
            w * 0.70f, h * 0.25f + sin(time * 1.3f) * 45f,
            w + 50f, h * 0.65f + sin(time * 1.0f) * 50f
        )
        canvas.drawPath(path2, ribbonPaint2)

        // Terceira fita (feixe de luz sutil no topo)
        path3.reset()
        path3.moveTo(-50f, h * 0.50f + sin(time * 0.6f) * 25f)
        path3.cubicTo(
            w * 0.40f, h * 0.55f + sin(time * 1.4f) * 35f,
            w * 0.60f, h * 0.45f + sin(time * 0.5f) * 40f,
            w + 50f, h * 0.52f + sin(time * 1.1f) * 30f
        )
        canvas.drawPath(path3, ribbonPaint3)

        // Continua o loop de animação constante
        postInvalidateOnAnimation()
    }
}
