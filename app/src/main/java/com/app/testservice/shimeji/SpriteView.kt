package com.app.testservice.shimeji

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.util.AttributeSet
import android.util.Log
import android.view.View

class SpriteView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    var bitmap: Bitmap? = null
        set(value) {
            if (field != value) {
                field = value
                currentFrame = 0
                currentRow = 0
                if (value != null) {
                    columns = Math.max(1, value.width / value.height)
                    frameCount = columns
                }
            }
            postInvalidate()
        }

    var columns = 4
    var rows = 1

    var currentRow = 0
        set(value) {
            if (field != value) {
                field = value
                currentFrame = 0
            }
        }
    var currentFrame = 0
    var frameCount = 1

    private val srcRect = Rect()
    private val dstRect = Rect()

    fun nextFrame() {
        currentFrame = (currentFrame + 1) % frameCount
        invalidate()
    }

    var spriteScaleX = 1f
    var spriteScaleY = 1f
    var spriteRotation = 0f

    private val pixelPaint = Paint().apply {
        isFilterBitmap = false
        isAntiAlias = false
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        val b = bitmap ?: return

        val frameWidth = b.width / columns
        val frameHeight = b.height / rows

        val x = currentFrame * frameWidth
        val y = currentRow * frameHeight

        srcRect.set(x, y, x + frameWidth, y + frameHeight)

        val aspect = frameWidth.toFloat() / frameHeight.toFloat()
        val drawWidth: Int
        val drawHeight: Int
        if (width / aspect <= height) {
            drawWidth = width
            drawHeight = (width / aspect).toInt()
        } else {
            drawHeight = height
            drawWidth = (height * aspect).toInt()
        }

        val offsetX = (width - drawWidth) / 2
        val offsetY = (height - drawHeight) / 2
        dstRect.set(offsetX, offsetY, offsetX + drawWidth, offsetY + drawHeight)

        canvas.save()
        canvas.rotate(spriteRotation, width / 2f, height / 2f)
        canvas.scale(spriteScaleX, spriteScaleY, width / 2f, height / 2f)
        canvas.drawBitmap(b, srcRect, dstRect, pixelPaint)
        canvas.restore()
    }
}