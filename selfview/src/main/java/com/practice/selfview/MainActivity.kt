package com.practice.selfview

import android.graphics.Color
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.practice.selfview.ui.theme.KotlinPracticeTheme
import com.practice.selfview.widget.FigmaOverlayImageView
import com.practice.selfview.widget.FigmaScaleType
import com.practice.selfview.widget.FigmaTextSpec
import com.practice.selfview.widget.ImageText
import com.practice.selfview.widget.SimpleTextImageView
import com.practice.selfview.widget.TextHorizontalAlign
import com.practice.selfview.widget.TextVerticalAlign

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            KotlinPracticeTheme {
                FigmaOverlayDemoScreen()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FigmaOverlayDemoScreen() {
    val context = LocalContext.current
    var titleText by remember { mutableStateOf("2026 开发者年度峰会") }
    var subtitleText by remember { mutableStateOf("探索端侧 AI 与高性能移动架构") }
    var debugBounds by remember { mutableStateOf(true) }
    var overlayViewRef by remember { mutableStateOf<FigmaOverlayImageView?>(null) }

    val specs = remember(titleText, subtitleText) {
        buildPosterSpecs(title = titleText, subtitle = subtitleText)
    }

    Scaffold(
        topBar = {
            TopAppBar(title = { Text("Figma 坐标贴字自定义 View") })
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("精简版 SimpleTextImageView")
            AndroidView(
                modifier = Modifier.fillMaxWidth(),
                factory = { ctx ->
                    SimpleTextImageView(ctx).apply {
                        setImage(R.drawable.bg_poster_template, 360f, 220f)
                        texts = listOf(
                            // 不传宽高：(38, 62) 是文字左上角
                            ImageText("坐标是文字左上角", x = 38f, y = 62f, fontSize = 22f),
                            // 传宽高：(286, 168) 是右下角方框的左上角，文字在框内居中
                            ImageText(
                                text = "居中",
                                x = 286f,
                                y = 168f,
                                fontSize = 12f,
                                width = 50f,
                                height = 36f
                            )
                        )
                    }
                }
            )

            Text("完整版 FigmaOverlayImageView")
            Text(
                text = "设计稿基准：360 × 220（直接填入 Figma 左上角 X/Y、宽高与字号，自动适配屏幕）",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
            ) {
                AndroidView(
                    modifier = Modifier.fillMaxWidth(),
                    factory = { ctx ->
                        FigmaOverlayImageView(ctx).apply {
                            setImageResource(R.drawable.bg_poster_template)
                            setDesignSize(360f, 220f)
                            setScaleType(FigmaScaleType.FIT_CENTER)
                            overlayViewRef = this
                        }
                    },
                    update = { view ->
                        view.setDebugShowBounds(debugBounds)
                        view.setTextSpecs(specs)
                    }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "显示 Figma 调试区域框 (debugShowBounds)",
                    style = MaterialTheme.typography.bodyMedium
                )
                Switch(
                    checked = debugBounds,
                    onCheckedChange = { debugBounds = it }
                )
            }

            OutlinedTextField(
                value = titleText,
                onValueChange = { titleText = it },
                label = { Text("主标题（开启了 autoFitTextSize）") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            OutlinedTextField(
                value = subtitleText,
                onValueChange = { subtitleText = it },
                label = { Text("副标题（最多 2 行，超出自动省略）") },
                modifier = Modifier.fillMaxWidth(),
                maxLines = 2
            )

            Button(
                onClick = {
                    val bmp = overlayViewRef?.exportBitmap(outputWidth = 1080)
                    val msg = if (bmp != null) {
                        "合成导出成功：${bmp.width} × ${bmp.height} px"
                    } else {
                        "导出失败"
                    }
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("测试导出合成图 (exportBitmap)")
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

private fun buildPosterSpecs(title: String, subtitle: String): List<FigmaTextSpec> = listOf(
    // 左上角胶囊标签
    FigmaTextSpec(
        id = "badge",
        text = "VIP 邀请函",
        x = 24f,
        y = 22f,
        width = 86f,
        height = 24f,
        fontSize = 11f,
        textColor = Color.parseColor("#1A237E"),
        isBold = true,
        horizontalAlign = TextHorizontalAlign.CENTER,
        verticalAlign = TextVerticalAlign.CENTER,
        backgroundColor = Color.parseColor("#FFCA28"),
        cornerRadius = 12f
    ),
    // 右上角斜向角标（支持旋转）
    FigmaTextSpec(
        id = "corner_tag",
        text = "LIMITED",
        x = 264f,
        y = 20f,
        width = 74f,
        height = 22f,
        fontSize = 10f,
        textColor = Color.WHITE,
        isBold = true,
        letterSpacing = 0.08f,
        horizontalAlign = TextHorizontalAlign.CENTER,
        verticalAlign = TextVerticalAlign.CENTER,
        rotation = 8f,
        backgroundColor = Color.parseColor("#44FFFFFF"),
        cornerRadius = 6f
    ),
    // 主标题区域（开启 autoFitTextSize，文案很长时自动缩字号）
    FigmaTextSpec(
        id = "title",
        text = title,
        x = 38f,
        y = 60f,
        width = 286f,
        height = 34f,
        fontSize = 22f,
        textColor = Color.WHITE,
        isBold = true,
        maxLines = 1,
        autoFitTextSize = true,
        minFontSize = 12f,
        verticalAlign = TextVerticalAlign.CENTER
    ),
    // 副标题区域（固定 2 行 + 行高）
    FigmaTextSpec(
        id = "subtitle",
        text = subtitle,
        x = 38f,
        y = 98f,
        width = 270f,
        height = 36f,
        fontSize = 13f,
        lineHeight = 18f,
        textColor = Color.parseColor("#E0F7FA"),
        maxLines = 2
    ),
    // 底部时间地点
    FigmaTextSpec(
        id = "footer_info",
        text = "2026.12.29  ·  成都天府国际会议中心",
        x = 24f,
        y = 172f,
        width = 248f,
        height = 26f,
        fontSize = 12f,
        textColor = Color.parseColor("#B2EBF2"),
        verticalAlign = TextVerticalAlign.CENTER,
        maxLines = 1
    ),
    // 右下角占位框内居中文字
    FigmaTextSpec(
        id = "qr_hint",
        text = "扫码签到",
        x = 286f,
        y = 168f,
        width = 50f,
        height = 36f,
        fontSize = 10f,
        textColor = Color.WHITE,
        horizontalAlign = TextHorizontalAlign.CENTER,
        verticalAlign = TextVerticalAlign.CENTER,
        maxLines = 2
    )
)
