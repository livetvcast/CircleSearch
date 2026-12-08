package com.circlesearch

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.max
import kotlin.math.min

/**
 * Full-screen view that shows the screenshot and lets the user:
 * - drag to create a selection (rectangle, or a circle inside it),
 * - drag a corner handle to adjust the selection,
 * - drag inside the selection to move it.
 *
 * The selection is stored in BITMAP coordinates so CropActivity can cut
 * the exact pixels from the original screenshot.
 */
class CropView(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {

    var bitmap: Bitmap? = null
        private set

    var circleMode: Boolean = false
        set(value) {
            field = value
            invalidate()
        }

    private var bmpLeft = 0f
    private var bmpTop = 0f
    private var scale = 1f

    /** Selection in bitmap coordinates. */
    private var sel: RectF? = null

    private var dragMode = DRAG_NONE
    private var activeCorner = -1
    private var lastBmpX = 0f
    private var lastBmpY = 0f
    private var startBmpX = 0f
    private var startBmpY = 0f

    private val imgPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val dimPaint = Paint().apply { color = 0x99000000.toInt() }
    private val borderPaint = Paint().apply {
        color = Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = 3f
    }
    private val handlePaint = Paint().apply {
        color = Color.WHITE
        style = Paint.Style.FILL
    }
    private val handleStrokePaint = Paint().apply {
        color = 0xFF333333.toInt()
        style = Paint.Style.STROKE
        strokeWidth = 2f
    }

    fun setBitmap(b: Bitmap) {
        bitmap = b
        sel = null
        invalidate()
    }

    /** Returns a copy of the selection in bitmap coordinates, or null. */
    fun getSelection(): RectF? = sel?.let { RectF(it) }

    private fun computeTransform() {
        val b = bitmap ?: return
        if (width == 0 || height == 0) return
        scale = min(width.toFloat() / b.width, height.toFloat() / b.height)
        bmpLeft = (width - b.width * scale) / 2f
        bmpTop = (height - b.height * scale) / 2f
    }

    private fun toBmpX(viewX: Float): Float {
        val b = bitmap ?: return 0f
        return ((viewX - bmpLeft) / scale).coerceIn(0f, b.width.toFloat())
    }

    private fun toBmpY(viewY: Float): Float {
        val b = bitmap ?: return 0f
        return ((viewY - bmpTop) / scale).coerceIn(0f, b.height.toFloat())
    }

    private fun toViewX(bmpX: Float) = bmpLeft + bmpX * scale
    private fun toViewY(bmpY: Float) = bmpTop + bmpY * scale

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val b = bitmap ?: return
        computeTransform()
        val dst = RectF(bmpLeft, bmpTop, bmpLeft + b.width * scale, bmpTop + b.height * scale)
        canvas.drawBitmap(b, null, dst, imgPaint)

        val s = sel ?: return
        val vs = RectF(toViewX(s.left), toViewY(s.top), toViewX(s.right), toViewY(s.bottom))

        // Dim everything outside the selection.
        canvas.drawRect(dst.left, dst.top, dst.right, vs.top, dimPaint)
        canvas.drawRect(dst.left, vs.bottom, dst.right, dst.bottom, dimPaint)
        canvas.drawRect(dst.left, vs.top, vs.left, vs.bottom, dimPaint)
        canvas.drawRect(vs.right, vs.top, dst.right, vs.bottom, dimPaint)

        if (circleMode) {
            canvas.drawOval(vs, borderPaint)
        } else {
            canvas.drawRect(vs, borderPaint)
        }

        // Corner handles.
        val corners = arrayOf(
            vs.left to vs.top,
            vs.right to vs.top,
            vs.right to vs.bottom,
            vs.left to vs.bottom
        )
        for ((x, y) in corners) {
            canvas.drawCircle(x, y, HANDLE_RADIUS, handlePaint)
            canvas.drawCircle(x, y, HANDLE_RADIUS, handleStrokePaint)
        }
    }

    private fun cornerAt(viewX: Float, viewY: Float, s: RectF): Int {
        val corners = arrayOf(
            toViewX(s.left) to toViewY(s.top),
            toViewX(s.right) to toViewY(s.top),
            toViewX(s.right) to toViewY(s.bottom),
            toViewX(s.left) to toViewY(s.bottom)
        )
        for (i in corners.indices) {
            val dx = viewX - corners[i].first
            val dy = viewY - corners[i].second
            if (dx * dx + dy * dy <= HANDLE_TOUCH * HANDLE_TOUCH) return i
        }
        return -1
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val b = bitmap ?: return false
        computeTransform()
        val bx = toBmpX(event.x)
        val by = toBmpY(event.y)

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lastBmpX = bx
                lastBmpY = by
                val s = sel
                val corner = if (s != null) cornerAt(event.x, event.y, s) else -1
                when {
                    corner >= 0 -> {
                        dragMode = DRAG_CORNER
                        activeCorner = corner
                    }
                    s != null && s.contains(bx, by) -> dragMode = DRAG_MOVE
                    else -> {
                        dragMode = DRAG_NEW
                        startBmpX = bx
                        startBmpY = by
                        sel = RectF(bx, by, bx, by)
                    }
                }
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val s = sel ?: return true
                when (dragMode) {
                    DRAG_NEW -> {
                        s.left = min(startBmpX, bx)
                        s.right = max(startBmpX, bx)
                        s.top = min(startBmpY, by)
                        s.bottom = max(startBmpY, by)
                    }
                    DRAG_MOVE -> {
                        val dx = bx - lastBmpX
                        val dy = by - lastBmpY
                        var ndx = dx
                        var ndy = dy
                        if (s.left + ndx < 0) ndx = -s.left
                        if (s.top + ndy < 0) ndy = -s.top
                        if (s.right + ndx > b.width) ndx = b.width - s.right
                        if (s.bottom + ndy > b.height) ndy = b.height - s.bottom
                        s.offset(ndx, ndy)
                    }
                    DRAG_CORNER -> adjustCorner(s, activeCorner, bx, by)
                }
                lastBmpX = bx
                lastBmpY = by
                invalidate()
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                sel?.let {
                    if (it.width() < MIN_SIZE || it.height() < MIN_SIZE) sel = null
                }
                dragMode = DRAG_NONE
                activeCorner = -1
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun adjustCorner(s: RectF, corner: Int, bx: Float, by: Float) {
        when (corner) {
            0 -> {
                s.left = bx
                s.top = by
            }
            1 -> {
                s.right = bx
                s.top = by
            }
            2 -> {
                s.right = bx
                s.bottom = by
            }
            3 -> {
                s.left = bx
                s.bottom = by
            }
        }
        // Keep a minimum size and a valid rectangle.
        if (s.right - s.left < MIN_SIZE) {
            if (corner == 0 || corner == 3) s.left = s.right - MIN_SIZE else s.right = s.left + MIN_SIZE
        }
        if (s.bottom - s.top < MIN_SIZE) {
            if (corner == 0 || corner == 1) s.top = s.bottom - MIN_SIZE else s.bottom = s.top + MIN_SIZE
        }
    }

    companion object {
        private const val DRAG_NONE = 0
        private const val DRAG_NEW = 1
        private const val DRAG_MOVE = 2
        private const val DRAG_CORNER = 3
        private const val HANDLE_RADIUS = 14f
        private const val HANDLE_TOUCH = 64f
        private const val MIN_SIZE = 10f
    }
}
