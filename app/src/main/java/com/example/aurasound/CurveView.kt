package com.example.aurasound

import android.content.Context
import android.content.SharedPreferences
import android.graphics.*
import android.view.View
import kotlin.math.*

val SOUNDS = listOf("bass", "treble", "surround", "preamp")
val COLORS = intArrayOf(0xFFFF6B6B.toInt(), 0xFFFFD166.toInt(), 0xFF06D6A0.toInt(), 0xFF4CC9F0.toInt())

// Orbit rings above, one moving curve per sound below, and a white curve for the combined result
class CurveView(context: Context, private val prefs: SharedPreferences) : View(context) {
    var focus = ""
    private val shown = FloatArray(4)
    private val eq = FloatArray(10)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val dp = resources.displayMetrics.density

    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(MeasureSpec.getSize(w), (400 * dp).toInt())

    override fun onDraw(c: Canvas) {
        val targets = floatArrayOf(prefs.getInt("bass", 30).toFloat(), prefs.getInt("treble", 0).toFloat(),
            prefs.getInt("surround", 50).toFloat(), prefs.getInt("preamp", 0).toFloat())
        // ease towards the new settings so changes are visible
        for (i in 0..3) shown[i] += (targets[i] - shown[i]) * 0.12f
        for (i in 0..9) eq[i] += (prefs.getInt("eq$i", 0) - eq[i]) * 0.12f
        val time = (System.currentTimeMillis() % 100000) / 1000f

        val fill = floatArrayOf(shown[0] / 100, (shown[1] + 10) / 20, shown[2] / 100, (shown[3] + 15) / 30)
        for (i in 0..3) {
            val r = (92 - i * 19) * dp
            val oval = RectF(width / 2f - r, 100 * dp - r, width / 2f + r, 100 * dp + r)
            paint.strokeWidth = (if (focus == SOUNDS[i]) 14 else 10) * dp
            paint.color = COLORS[i] and 0x00FFFFFF or 0x30000000
            c.drawOval(oval, paint)
            paint.color = COLORS[i]
            c.drawArc(oval, -90f, 360 * fill[i].coerceIn(0f, 1f), false, paint)
        }

        val mid = 300 * dp
        paint.strokeWidth = dp
        paint.color = 0x33FFFFFF
        c.drawLine(0f, mid, width.toFloat(), mid, paint)
        fun curve(color: Int, thick: Float, level: (Float) -> Float) {
            val path = Path()
            for (step in 0..90) {
                val x = step / 90f
                val y = mid - level(x).coerceIn(-20f, 20f) * 4.5f * dp
                if (step == 0) path.moveTo(0f, y) else path.lineTo(x * width, y)
            }
            paint.strokeWidth = thick * dp
            paint.color = color
            c.drawPath(path, paint)
        }
        // x runs from low to high frequencies
        val low = { x: Float -> shown[0] / 100 * 12 / (1 + exp((x - 0.3f) * 14)) }
        val high = { x: Float -> shown[1] / (1 + exp((0.7f - x) * 14)) }
        val wide = { x: Float -> shown[2] / 100 * 4 * sin(x * 18 - time * 3) }
        val volume = { _: Float -> shown[3] }
        listOf(low, high, wide, volume).forEachIndexed { i, f -> curve(COLORS[i], if (focus == SOUNDS[i]) 4f else 2f, f) }
        curve(Color.WHITE, 3f) { x ->
            val at = x * 9
            val band = at.toInt().coerceAtMost(8)
            eq[band] + (eq[band + 1] - eq[band]) * (at - band) + low(x) + high(x) + volume(x) + 0.3f * sin(x * 30 - time * 4)
        }
        paint.style = Paint.Style.FILL
        paint.textSize = 12 * dp
        paint.color = Color.LTGRAY
        c.drawText("Low", 4 * dp, 394 * dp, paint)
        c.drawText("White = combined", width / 2f - 48 * dp, 394 * dp, paint)
        c.drawText("High", width - 30 * dp, 394 * dp, paint)
        paint.style = Paint.Style.STROKE
        postInvalidateOnAnimation()
    }
}
