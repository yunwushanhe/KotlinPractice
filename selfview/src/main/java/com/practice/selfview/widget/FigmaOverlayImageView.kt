package com.practice.selfview.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.AttributeSet
import android.view.View
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withSave
import com.practice.selfview.R
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 支持按 Figma 设计稿坐标在背景图上精准贴字的自定义 View。
 *
 * 核心能力：
 * 1. 基于 Figma 设计稿尺寸（designWidth x designHeight）自动换算坐标、宽高与字号，适配任意屏幕。
 * 2. 支持 FIT_CENTER / CENTER_CROP / FIT_XY 三种底图缩放模式，文字始终与底图保持相对位置一致。
 * 3. 支持多区域贴字、多行排版、水平/垂直对齐、省略号截断、自动缩小字号（autoFitTextSize）与旋转。
 * 4. 支持调试辅助框（debugShowBounds）方便与设计稿逐像素核对。
 * 5. 支持 exportBitmap() 导出「底图 + 贴字」合成后的 Bitmap，便于分享或保存。
 */
class FigmaOverlayImageView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var backgroundDrawable: Drawable? = null
    private var designWidth: Float = 0f
    private var designHeight: Float = 0f
    private var scaleType: FigmaScaleType = FigmaScaleType.FIT_CENTER
    private var debugShowBounds: Boolean = false

    private val textSpecs = mutableListOf<FigmaTextSpec>()

    // 背景图在当前 View 中的实际绘制区域
    private val imageRect = RectF()
    private var scaleX: Float = 1f
    private var scaleY: Float = 1f

    // 复用的绘制对象，避免在 onDraw 中频繁分配内存
    private val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val boxBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val debugStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.parseColor("#FF4081")
        strokeWidth = 2f
        pathEffect = DashPathEffect(floatArrayOf(8f, 6f), 0f)
    }
    private val debugLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FF4081")
        textSize = 24f
    }
    private val tempRect = RectF()

    init {
        if (attrs != null) {
            val ta = context.obtainStyledAttributes(attrs, R.styleable.FigmaOverlayImageView)
            try {
                val drawableRes = ta.getResourceId(R.styleable.FigmaOverlayImageView_figmaSrc, 0)
                if (drawableRes != 0) {
                    backgroundDrawable = ContextCompat.getDrawable(context, drawableRes)
                }
                designWidth = ta.getFloat(R.styleable.FigmaOverlayImageView_figmaDesignWidth, 0f)
                designHeight = ta.getFloat(R.styleable.FigmaOverlayImageView_figmaDesignHeight, 0f)
                scaleType = when (ta.getInt(R.styleable.FigmaOverlayImageView_figmaScaleType, 0)) {
                    1 -> FigmaScaleType.CENTER_CROP
                    2 -> FigmaScaleType.FIT_XY
                    else -> FigmaScaleType.FIT_CENTER
                }
                debugShowBounds = ta.getBoolean(
                    R.styleable.FigmaOverlayImageView_figmaDebugBounds,
                    false
                )

                val xmlText = ta.getString(R.styleable.FigmaOverlayImageView_figmaText)
                if (!xmlText.isNullOrEmpty()) {
                    textSpecs.add(
                        FigmaTextSpec(
                            text = xmlText,
                            x = ta.getFloat(R.styleable.FigmaOverlayImageView_figmaTextX, 0f),
                            y = ta.getFloat(R.styleable.FigmaOverlayImageView_figmaTextY, 0f),
                            width = ta.getFloat(
                                R.styleable.FigmaOverlayImageView_figmaTextWidth,
                                0f
                            ),
                            height = ta.getFloat(
                                R.styleable.FigmaOverlayImageView_figmaTextHeight,
                                0f
                            ),
                            fontSize = ta.getFloat(
                                R.styleable.FigmaOverlayImageView_figmaTextSize,
                                16f
                            ),
                            textColor = ta.getColor(
                                R.styleable.FigmaOverlayImageView_figmaTextColor,
                                Color.WHITE
                            )
                        )
                    )
                }
            } finally {
                ta.recycle()
            }
        }
    }

    /** 设置背景图资源 */
    fun setImageResource(@DrawableRes resId: Int) {
        backgroundDrawable = ContextCompat.getDrawable(context, resId)
        requestLayout()
        invalidate()
    }

    /** 设置背景图 Drawable */
    fun setImageDrawable(drawable: Drawable?) {
        backgroundDrawable = drawable
        requestLayout()
        invalidate()
    }

    /** 设置背景图 Bitmap */
    fun setImageBitmap(bitmap: Bitmap?) {
        backgroundDrawable = bitmap?.let { BitmapDrawable(resources, it) }
        requestLayout()
        invalidate()
    }

    /**
     * 设置 Figma 设计稿基准宽高（例如 360f, 220f）。
     * 若不设置，默认使用背景图自身的固有宽高。
     */
    fun setDesignSize(width: Float, height: Float) {
        require(width > 0f && height > 0f) { "designWidth and designHeight must be > 0" }
        designWidth = width
        designHeight = height
        updateTransform()
        requestLayout()
        invalidate()
    }

    fun setScaleType(type: FigmaScaleType) {
        if (scaleType != type) {
            scaleType = type
            updateTransform()
            invalidate()
        }
    }

    /** 开启后在每个文字区域绘制虚线边界与坐标提示，便于联调 */
    fun setDebugShowBounds(show: Boolean) {
        if (debugShowBounds != show) {
            debugShowBounds = show
            invalidate()
        }
    }

    /** 设置多个贴字区域 */
    fun setTextSpecs(specs: List<FigmaTextSpec>) {
        textSpecs.clear()
        textSpecs.addAll(specs)
        invalidate()
    }

    /** 快捷设置单个贴字区域 */
    fun setSingleTextSpec(spec: FigmaTextSpec) {
        textSpecs.clear()
        textSpecs.add(spec)
        invalidate()
    }

    /** 按 id 局部更新某一个贴字区域的文案 */
    fun updateTextById(id: String, newText: CharSequence) {
        val index = textSpecs.indexOfFirst { it.id == id }
        if (index >= 0) {
            textSpecs[index] = textSpecs[index].copy(text = newText)
            invalidate()
        }
    }

    /**
     * 导出「背景图 + 所有贴字」合成后的 Bitmap。
     * @param outputWidth 输出宽度（像素），<= 0 时使用当前控件宽度
     */
    fun exportBitmap(outputWidth: Int = width): Bitmap? {
        val targetWidth = if (outputWidth > 0) outputWidth else width
        if (targetWidth <= 0 || width <= 0 || height <= 0) return null
        val targetHeight = (targetWidth.toFloat() * height / width).roundToInt().coerceAtLeast(1)
        val bitmap = createBitmap(targetWidth, targetHeight)
        val canvas = Canvas(bitmap)
        val scale = targetWidth.toFloat() / width
        canvas.scale(scale, scale)
        val previousDebug = debugShowBounds
        debugShowBounds = false
        draw(canvas)
        debugShowBounds = previousDebug
        return bitmap
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val refW = resolveDesignWidth()
        val refH = resolveDesignHeight()

        val widthMode = MeasureSpec.getMode(widthMeasureSpec)
        val widthSize = MeasureSpec.getSize(widthMeasureSpec)
        val heightMode = MeasureSpec.getMode(heightMeasureSpec)
        val heightSize = MeasureSpec.getSize(heightMeasureSpec)

        val measuredW: Int
        val measuredH: Int

        when {
            widthMode == MeasureSpec.EXACTLY && heightMode == MeasureSpec.EXACTLY -> {
                measuredW = widthSize
                measuredH = heightSize
            }

            widthMode == MeasureSpec.EXACTLY && refW > 0f && refH > 0f -> {
                measuredW = widthSize
                val contentW = (widthSize - paddingLeft - paddingRight).coerceAtLeast(0)
                val idealH = (contentW * (refH / refW)).roundToInt() + paddingTop + paddingBottom
                measuredH = if (heightMode == MeasureSpec.AT_MOST) {
                    min(idealH, heightSize)
                } else {
                    idealH
                }
            }

            heightMode == MeasureSpec.EXACTLY && refW > 0f && refH > 0f -> {
                measuredH = heightSize
                val contentH = (heightSize - paddingTop - paddingBottom).coerceAtLeast(0)
                val idealW = (contentH * (refW / refH)).roundToInt() + paddingLeft + paddingRight
                measuredW = if (widthMode == MeasureSpec.AT_MOST) {
                    min(idealW, widthSize)
                } else {
                    idealW
                }
            }

            else -> {
                val fallbackW = (if (refW > 0f) refW.roundToInt() else suggestedMinimumWidth) +
                    paddingLeft + paddingRight
                val fallbackH = (if (refH > 0f) refH.roundToInt() else suggestedMinimumHeight) +
                    paddingTop + paddingBottom
                measuredW = resolveSize(fallbackW, widthMeasureSpec)
                measuredH = resolveSize(fallbackH, heightMeasureSpec)
            }
        }

        setMeasuredDimension(measuredW, measuredH)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        updateTransform()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (imageRect.isEmpty) {
            updateTransform()
        }
        val drawable = backgroundDrawable ?: return

        canvas.withSave {
            clipRect(
                paddingLeft,
                paddingTop,
                width - paddingRight,
                height - paddingBottom
            )
            drawable.setBounds(
                imageRect.left.roundToInt(),
                imageRect.top.roundToInt(),
                imageRect.right.roundToInt(),
                imageRect.bottom.roundToInt()
            )
            drawable.draw(this)

            for (spec in textSpecs) {
                drawTextSpec(this, spec)
            }
        }
    }

    private fun drawTextSpec(canvas: Canvas, spec: FigmaTextSpec) {
        val refW = resolveDesignWidth()
        val refH = resolveDesignHeight()
        if (refW <= 0f || refH <= 0f) return

        val uniformScale = min(scaleX, scaleY)
        val boxLeft = imageRect.left + spec.x * scaleX
        val boxTop = imageRect.top + spec.y * scaleY
        val boxWidth = if (spec.width > 0f) {
            spec.width * scaleX
        } else {
            (imageRect.right - boxLeft).coerceAtLeast(1f)
        }
        val boxHeight = if (spec.height > 0f) {
            spec.height * scaleY
        } else {
            0f
        }

        val padH = spec.paddingHorizontal * scaleX
        val padV = spec.paddingVertical * scaleY
        val contentWidth = (boxWidth - padH * 2f).roundToInt().coerceAtLeast(1)

        var currentFontSizePx = spec.fontSize * uniformScale
        val minFontSizePx = spec.minFontSize * uniformScale

        var layout = buildStaticLayout(spec, currentFontSizePx, contentWidth, uniformScale)
        if (spec.autoFitTextSize && boxHeight > 0f) {
            val maxContentHeight = (boxHeight - padV * 2f).coerceAtLeast(1f)
            while (
                (layout.height > maxContentHeight || layout.lineCount > spec.maxLines) &&
                currentFontSizePx > minFontSizePx
            ) {
                currentFontSizePx = max(minFontSizePx, currentFontSizePx - 1f)
                layout = buildStaticLayout(spec, currentFontSizePx, contentWidth, uniformScale)
            }
        }

        val finalBoxHeight = if (boxHeight > 0f) {
            boxHeight
        } else {
            layout.height + padV * 2f
        }

        tempRect.set(boxLeft, boxTop, boxLeft + boxWidth, boxTop + finalBoxHeight)

        canvas.withSave {
            if (spec.rotation != 0f) {
                rotate(spec.rotation, tempRect.centerX(), tempRect.centerY())
            }

            if (spec.backgroundColor != Color.TRANSPARENT) {
                boxBgPaint.color = spec.backgroundColor
                val radius = spec.cornerRadius * uniformScale
                drawRoundRect(tempRect, radius, radius, boxBgPaint)
            }

            // 将文字裁剪在固定区域内，防止超框溢出
            clipRect(tempRect)

            val contentTop = when (spec.verticalAlign) {
                TextVerticalAlign.TOP -> tempRect.top + padV
                TextVerticalAlign.CENTER -> tempRect.top + (tempRect.height() - layout.height) / 2f
                TextVerticalAlign.BOTTOM -> tempRect.bottom - padV - layout.height
            }

            translate(tempRect.left + padH, contentTop)
            layout.draw(this)
        }

        if (debugShowBounds) {
            canvas.withSave {
                if (spec.rotation != 0f) {
                    rotate(spec.rotation, tempRect.centerX(), tempRect.centerY())
                }
                drawRect(tempRect, debugStrokePaint)
                val label = "(${spec.x.toInt()},${spec.y.toInt()})"
                drawText(label, tempRect.left + 4f, max(tempRect.top - 4f, 24f), debugLabelPaint)
            }
        }
    }

    private fun buildStaticLayout(
        spec: FigmaTextSpec,
        textSizePx: Float,
        contentWidthPx: Int,
        uniformScale: Float
    ): StaticLayout {
        textPaint.reset()
        textPaint.isAntiAlias = true
        textPaint.textSize = textSizePx
        textPaint.color = spec.textColor
        textPaint.letterSpacing = spec.letterSpacing
        textPaint.typeface = when {
            spec.typeface != null -> spec.typeface
            spec.isBold -> Typeface.DEFAULT_BOLD
            else -> Typeface.DEFAULT
        }

        val alignment = when (spec.horizontalAlign) {
            TextHorizontalAlign.START -> Layout.Alignment.ALIGN_NORMAL
            TextHorizontalAlign.CENTER -> Layout.Alignment.ALIGN_CENTER
            TextHorizontalAlign.END -> Layout.Alignment.ALIGN_OPPOSITE
        }

        val builder = StaticLayout.Builder.obtain(
            spec.text,
            0,
            spec.text.length,
            textPaint,
            contentWidthPx
        )
            .setAlignment(alignment)
            .setIncludePad(false)
            .setMaxLines(spec.maxLines)

        if (spec.ellipsize != null) {
            builder.setEllipsize(spec.ellipsize)
        }

        if (spec.lineHeight > 0f) {
            val targetLineHeightPx = spec.lineHeight * uniformScale
            val fontMetrics = textPaint.fontMetrics
            val defaultLineHeight = fontMetrics.descent - fontMetrics.ascent
            val extra = (targetLineHeightPx - defaultLineHeight).coerceAtLeast(0f)
            builder.setLineSpacing(extra, 1f)
        }

        return builder.build()
    }

    private fun updateTransform() {
        val availW = (width - paddingLeft - paddingRight).toFloat().coerceAtLeast(0f)
        val availH = (height - paddingTop - paddingBottom).toFloat().coerceAtLeast(0f)
        val refW = resolveDesignWidth()
        val refH = resolveDesignHeight()

        if (availW <= 0f || availH <= 0f || refW <= 0f || refH <= 0f) {
            imageRect.setEmpty()
            scaleX = 1f
            scaleY = 1f
            return
        }

        when (scaleType) {
            FigmaScaleType.FIT_CENTER -> {
                val scale = min(availW / refW, availH / refH)
                val drawW = refW * scale
                val drawH = refH * scale
                val left = paddingLeft + (availW - drawW) / 2f
                val top = paddingTop + (availH - drawH) / 2f
                imageRect.set(left, top, left + drawW, top + drawH)
                scaleX = scale
                scaleY = scale
            }

            FigmaScaleType.CENTER_CROP -> {
                val scale = max(availW / refW, availH / refH)
                val drawW = refW * scale
                val drawH = refH * scale
                val left = paddingLeft + (availW - drawW) / 2f
                val top = paddingTop + (availH - drawH) / 2f
                imageRect.set(left, top, left + drawW, top + drawH)
                scaleX = scale
                scaleY = scale
            }

            FigmaScaleType.FIT_XY -> {
                imageRect.set(
                    paddingLeft.toFloat(),
                    paddingTop.toFloat(),
                    paddingLeft + availW,
                    paddingTop + availH
                )
                scaleX = availW / refW
                scaleY = availH / refH
            }
        }
    }

    private fun resolveDesignWidth(): Float {
        if (designWidth > 0f) return designWidth
        val intrinsic = backgroundDrawable?.intrinsicWidth ?: 0
        return if (intrinsic > 0) intrinsic.toFloat() else 0f
    }

    private fun resolveDesignHeight(): Float {
        if (designHeight > 0f) return designHeight
        val intrinsic = backgroundDrawable?.intrinsicHeight ?: 0
        return if (intrinsic > 0) intrinsic.toFloat() else 0f
    }
}
