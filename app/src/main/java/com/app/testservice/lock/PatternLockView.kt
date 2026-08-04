package com.app.testservice.lock

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.hypot

class PatternLockView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val rows = 3
    private val cols = 3

    private val normalDotColor = Color.GRAY
    private val selectedDotColor = Color.GREEN
    private val errorDotColor = Color.RED
    private val lineColor = Color.GREEN

    private val dotRadius = 40f
    private val hitRadius = 80f

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 15f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = lineColor
    }

    private val points = Array(rows) { Array(cols) { Point(0f, 0f) } }
    private val pattern = mutableListOf<Int>()
    private var inProgressX = -1f
    private var inProgressY = -1f
    private var isInputEnabled = true
    private var isErrorState = false

    var onPatternComplete: ((String) -> Unit)? = null

    data class Point(var x: Float, var y: Float)

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val cellWidth = w / cols
        val cellHeight = h / rows
        for (i in 0 until rows) {
            for (j in 0 until cols) {
                points[i][j].x = cellWidth * j + cellWidth / 2f
                points[i][j].y = cellHeight * i + cellHeight / 2f
            }
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        // Draw lines
        if (pattern.isNotEmpty()) {
            val path = Path()
            var first = true
            for (index in pattern) {
                val row = index / cols
                val col = index % cols
                val p = points[row][col]
                if (first) {
                    path.moveTo(p.x, p.y)
                    first = false
                } else {
                    path.lineTo(p.x, p.y)
                }
            }
            if (inProgressX != -1f && inProgressY != -1f && isInputEnabled) {
                path.lineTo(inProgressX, inProgressY)
            }
            linePaint.color = if (isErrorState) errorDotColor else lineColor
            canvas.drawPath(path, linePaint)
        }

        // Draw dots
        for (i in 0 until rows) {
            for (j in 0 until cols) {
                val index = i * cols + j
                val p = points[i][j]
                if (pattern.contains(index)) {
                    paint.color = if (isErrorState) errorDotColor else selectedDotColor
                } else {
                    paint.color = normalDotColor
                }
                canvas.drawCircle(p.x, p.y, dotRadius, paint)
            }
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!isInputEnabled) return false

        val x = event.x
        val y = event.y

        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                resetPattern()
                val index = getHitPoint(x, y)
                if (index != -1) {
                    pattern.add(index)
                    inProgressX = x
                    inProgressY = y
                    invalidate()
                }
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                inProgressX = x
                inProgressY = y
                val index = getHitPoint(x, y)
                if (index != -1 && !pattern.contains(index)) {
                    if (pattern.isNotEmpty()) {
                        val lastIndex = pattern.last()
                        val r1 = lastIndex / cols
                        val c1 = lastIndex % cols
                        val r2 = index / cols
                        val c2 = index % cols
                        
                        // Nếu khoảng cách giữa 2 điểm (theo row và col) là số chẵn, 
                        // nghĩa là có một điểm nằm chính giữa chúng trên grid 3x3.
                        if (kotlin.math.abs(r1 - r2) % 2 == 0 && kotlin.math.abs(c1 - c2) % 2 == 0) {
                            val midRow = (r1 + r2) / 2
                            val midCol = (c1 + c2) / 2
                            val midIndex = midRow * cols + midCol
                            if (!pattern.contains(midIndex)) {
                                pattern.add(midIndex)
                            }
                        }
                    }
                    pattern.add(index)
                }
                invalidate()
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                inProgressX = -1f
                inProgressY = -1f
                if (pattern.isNotEmpty()) {
                    onPatternComplete?.invoke(pattern.joinToString(""))
                }
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun getHitPoint(x: Float, y: Float): Int {
        for (i in 0 until rows) {
            for (j in 0 until cols) {
                val p = points[i][j]
                val dist = hypot(p.x - x, p.y - y)
                if (dist <= hitRadius) {
                    return i * cols + j
                }
            }
        }
        return -1
    }

    fun resetPattern() {
        pattern.clear()
        isErrorState = false
        inProgressX = -1f
        inProgressY = -1f
        isInputEnabled = true
        invalidate()
    }

    fun setErrorState() {
        isErrorState = true
        isInputEnabled = false
        invalidate()
    }
}
