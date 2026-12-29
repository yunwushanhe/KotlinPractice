package com.practice.selfview.widget

import android.graphics.Color
import android.graphics.Typeface
import android.text.TextUtils
import androidx.annotation.ColorInt

/**
 * 背景图缩放模式，与 Figma 设计稿坐标系联动。
 */
enum class FigmaScaleType {
    /** 等比完整显示底图，可能上下或左右留白 */
    FIT_CENTER,

    /** 等比铺满控件，超出部分裁剪 */
    CENTER_CROP,

    /** 拉伸填满控件（宽高比不一致时可能变形） */
    FIT_XY
}

enum class TextHorizontalAlign {
    START,
    CENTER,
    END
}

enum class TextVerticalAlign {
    TOP,
    CENTER,
    BOTTOM
}

/**
 * 对应 Figma 中单个文本框的标注信息。
 *
 * 所有坐标与尺寸（x、y、width、height、fontSize、lineHeight、cornerRadius、padding）
 * 均直接填写 Figma 设计稿中的数值，控件会根据实际渲染尺寸自动换算。
 */
data class FigmaTextSpec(
    val id: String = "",
    val text: CharSequence,
    /** 文本框左上角 X（Figma 坐标） */
    val x: Float,
    /** 文本框左上角 Y（Figma 坐标） */
    val y: Float,
    /** 文本框宽度（Figma 尺寸）；<= 0 表示自动延伸到底图右边缘 */
    val width: Float = 0f,
    /** 文本框高度（Figma 尺寸）；<= 0 表示按内容自适应高度 */
    val height: Float = 0f,
    /** Figma 标注字号 */
    val fontSize: Float = 16f,
    /** Figma 行高；<= 0 表示使用默认行高 */
    val lineHeight: Float = 0f,
    @param:ColorInt val textColor: Int = Color.WHITE,
    val typeface: Typeface? = null,
    val isBold: Boolean = false,
    val letterSpacing: Float = 0f,
    val horizontalAlign: TextHorizontalAlign = TextHorizontalAlign.START,
    val verticalAlign: TextVerticalAlign = TextVerticalAlign.TOP,
    val maxLines: Int = Int.MAX_VALUE,
    val ellipsize: TextUtils.TruncateAt? = TextUtils.TruncateAt.END,
    /** 文本超出固定宽高时是否自动缩小字号以完整显示 */
    val autoFitTextSize: Boolean = false,
    /** autoFitTextSize 开启时的最小字号（Figma 单位） */
    val minFontSize: Float = 8f,
    /** 绕文本框中心顺时针旋转角度（度） */
    val rotation: Float = 0f,
    /** 可选文本框背景色（如标签/角标），默认透明 */
    @param:ColorInt val backgroundColor: Int = Color.TRANSPARENT,
    val cornerRadius: Float = 0f,
    val paddingHorizontal: Float = 0f,
    val paddingVertical: Float = 0f
)
