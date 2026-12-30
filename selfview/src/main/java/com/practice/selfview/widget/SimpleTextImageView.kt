package com.practice.selfview.widget

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.Drawable
import android.util.AttributeSet
import android.view.View
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat

/**
 * 描述一段要贴在图片上的文字，所有坐标和尺寸都直接填 Figma 里的标注值。
 *
 * 两种定位模式：
 * 1. 不传 width / height：(x, y) 代表文字自身的左上角。
 * 2. 传了 width / height：(x, y) 代表“文本区域”的左上角，文字会自动在这个区域内水平、垂直居中。
 */
data class ImageText(
    val text: String,             // 要显示的文字内容
    val x: Float,                 // 左上角 X 坐标（Figma 坐标系）
    val y: Float,                 // 左上角 Y 坐标（Figma 坐标系）
    val fontSize: Float,          // 字体大小（Figma 里的字号）
    val width: Float? = null,     // 文本区域宽度；null 表示不指定区域，直接按文字左上角画
    val height: Float? = null,    // 文本区域高度；null 表示不指定区域，直接按文字左上角画
    val color: Int = Color.WHITE  // 文字颜色，默认白色
)

/**
 * 精简版自定义 View：在一张背景图上，按 Figma 坐标精准贴单行文字。
 *
 * @JvmOverloads 的作用：
 * Kotlin 自动帮我们生成 2 个 Java 构造函数：
 * - SimpleTextImageView(context)        -> 代码里直接 new / 实例化时用
 * - SimpleTextImageView(context, attrs) -> 写在 XML 布局文件里时，系统反射调用这个构造
 */
class SimpleTextImageView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    // 画笔：开启 ANTI_ALIAS_FLAG（抗锯齿），让文字边缘平滑不锯齿。
    // 定义成成员变量是为了复用，绝对不要在 onDraw() 里频繁 new Paint()，否则会引发 GC 卡顿。
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    // 背景图 Drawable（支持 png/webp/vector 等所有常见资源）
    private var image: Drawable? = null

    // 设计稿的基准宽高（默认 1f 避免除以 0），用来计算“实际屏幕 vs 设计稿”的缩放比例
    private var designWidth = 1f
    private var designHeight = 1f

    // 要绘制的所有文字列表；使用自定义 setter，外部一赋值就自动触发重绘
    var texts: List<ImageText> = emptyList()
        set(value) {
            field = value
            // 只改了文字，控件本身大小没变，所以只需要 invalidate() 触发 onDraw() 重绘
            invalidate()
        }

    /**
     * 设置背景图，以及这张图在 Figma 设计稿里的宽高。
     * @DrawableRes 注解让 IDE 在传错资源 ID（比如传了 R.string.xxx）时直接标红报错。
     */
    fun setImage(@DrawableRes resId: Int, designWidth: Float, designHeight: Float) {
        // 防御性校验：后面要做除法（width / designWidth），必须保证大于 0
        require(designWidth > 0f && designHeight > 0f) { "设计稿宽高必须大于 0" }
        image = ContextCompat.getDrawable(context, resId)
        this.designWidth = designWidth
        this.designHeight = designHeight
        // 换图后宽高比可能变了，必须 requestLayout() 通知父布局重新走 onMeasure()
        requestLayout()
        // 同时请求重绘，把新图片画出来
        invalidate()
    }

    /**
     * 测量阶段：决定这个 View 最终占多大空间。
     * 思路：宽度听父布局的（比如 match_parent），高度按设计稿宽高比等比算出，保证图片绝不变形。
     */
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        // 从父布局传入的 MeasureSpec 中解包出可用宽度（单位：px）
        val w = MeasureSpec.getSize(widthMeasureSpec)
        // 按 designHeight / designWidth 的比例算出对应高度，并上报给系统
        setMeasuredDimension(w, (w * designHeight / designWidth).toInt())
    }

    /**
     * 绘制阶段：先画底图，再画文字。
     */
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        // 1. 先把背景图铺满整个 View 区域（0, 0 到 width, height）
        image?.setBounds(0, 0, width, height)
        image?.draw(canvas)

        // 2. 计算“实际 View 宽度 / 设计稿宽度”的缩放比
        val scale = width / designWidth
        // 把画布整体缩放 scale 倍：
        // 缩放之后，画布坐标系就和 Figma 设计稿 1:1 对应了，后面所有 x、y、width、height、fontSize
        // 都可以直接拿 Figma 的原始数字来画，不用每个数值都手动乘以 scale。
        canvas.scale(scale, scale)

        // 3. 逐个绘制每一段文字
        texts.forEach { drawText(canvas, it) }
    }

    /**
     * 在已经缩放好的 Figma 坐标系画布上，绘制单段文字。
     */
    private fun drawText(canvas: Canvas, item: ImageText) {
        // 设置当前这段文字的字号和颜色
        paint.textSize = item.fontSize
        paint.color = item.color

        // 测量文字的实际宽度
        val textWidth = paint.measureText(item.text)
        // 获取当前字号下的字体度量信息（包含 ascent、descent 等）
        val metrics = paint.fontMetrics
        // 文字的视觉总高度 = descent（基线到底部，正数） - ascent（基线到顶部，负数）
        val textHeight = metrics.descent - metrics.ascent

        // 计算文字最终绘制的左上角 (left, top)：
        // - 传了 width：水平居中偏移 = (区域宽 - 文字宽) / 2
        // - 没传 width：偏移为 0，left 直接等于 item.x（即文字自己的左边界）
        val left = item.x + if (item.width != null) (item.width - textWidth) / 2 else 0f
        // - 传了 height：垂直居中偏移 = (区域高 - 文字高) / 2
        // - 没传 height：偏移为 0，top 直接等于 item.y（即文字自己的上边界）
        val top = item.y + if (item.height != null) (item.height - textHeight) / 2 else 0f

        // 关键点：Canvas.drawText(text, x, y, paint) 的 y 参数不是文字顶部，而是“基线（baseline）”！
        // 在 Android 坐标系中（向下为正）：
        //   ascent 是基线到文字顶部的距离，因为顶部在基线上方，所以 ascent 是负数；
        //   因此 baseline = top - ascent（减去一个负数 = 往下移动 |ascent| 距离）。
        canvas.drawText(item.text, left, top - metrics.ascent, paint)
    }
}
