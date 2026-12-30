package com.mintbox.app.ui.book

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mintbox.app.Store
import com.mintbox.app.core.AvgCalc
import com.mintbox.app.core.AvgStatResult
import com.mintbox.app.core.Money
import com.mintbox.app.data.KIND_EXPENSE
import com.mintbox.app.data.KIND_INCOME
import com.mintbox.app.data.Repo
import com.mintbox.app.data.TxnRow
import com.mintbox.app.ui.kit.CardBox
import com.mintbox.app.ui.kit.SegTabs
import com.mintbox.app.ui.theme.Ink
import com.mintbox.app.ui.theme.IncomeC
import com.mintbox.app.ui.theme.Sub
import com.mintbox.app.ui.theme.SurfaceSoft
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 均收支卡片：左上角切换日均/周均/月均/年均，右上角切换收入/支出；
 * 数据图采用渐变圆环仪表 + 平滑曲线面积图（带均值参考虚线），无柱状图。
 */
@Composable
fun AvgStatsCard(
    periodIdx: Int,
    onPeriodChange: (Int) -> Unit,
    avgKind: Int,
    onAvgKindChange: (Int) -> Unit,
    res: AvgStatResult
) {
    var selectedIdx by remember(periodIdx, avgKind) { mutableStateOf<Int?>(null) }

    val isIncome = avgKind == 1
    val accent = if (isIncome) Color(0xFF12B76A) else Color(0xFF6D5DF6)
    val accent2 = if (isIncome) Color(0xFF4CE0A8) else Color(0xFF4D8BFF)

    CardBox(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // 顶部左：日/周/月/年；右：收入/支出
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(Modifier.weight(1f)) {
                SegTabs(listOf("日均", "周均", "月均", "年均"), periodIdx) { onPeriodChange(it) }
            }
            Box(Modifier.width(100.dp)) {
                SegTabs(listOf("收入", "支出"), if (isIncome) 0 else 1) { idx ->
                    onAvgKindChange(if (idx == 0) 1 else 0)
                }
            }
        }

        // 中部：左侧大数字与环比胶囊，右侧渐变圆环仪表
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    listOf("日均", "周均", "月均", "年均")[periodIdx] + (if (isIncome) "收入" else "支出"),
                    fontSize = 12.sp,
                    color = Sub,
                    fontWeight = FontWeight.Medium
                )
                val amountText = "¥ ${Money.group(res.avgCents)}"
                val fs = when {
                    amountText.length > 14 -> 21.sp
                    amountText.length > 11 -> 26.sp
                    else -> 31.sp
                }
                Text(
                    amountText,
                    fontSize = fs,
                    fontWeight = FontWeight.Bold,
                    color = Ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                val diffCents = res.avgCents - res.prevAvgCents
                val diffFg = when {
                    diffCents == 0L -> Sub
                    (diffCents > 0L) == isIncome -> IncomeC
                    else -> Color(0xFFE5484D)
                }
                val diffText = when {
                    res.prevAvgCents == 0L -> "上期暂无均值"
                    diffCents > 0L -> "比上期多 ¥${Money.group(diffCents)}"
                    diffCents < 0L -> "比上期少 ¥${Money.group(-diffCents)}"
                    else -> "与上期持平"
                }
                Text(
                    diffText,
                    fontSize = 10.sp,
                    color = diffFg,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .clip(RoundedCornerShape(percent = 50))
                        .background(diffFg.copy(alpha = 0.10f))
                        .padding(horizontal = 9.dp, vertical = 4.dp)
                )
            }

            Spacer(Modifier.width(8.dp))

            Box(
                Modifier.size(108.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    val sw = 10.dp.toPx()
                    val inset = sw / 2
                    val arcSize = Size(size.width - sw, size.height - sw)
                    drawArc(
                        color = accent.copy(alpha = 0.13f),
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(width = sw, cap = StrokeCap.Round)
                    )
                    val pctVal = res.changePct
                    val arcRatio = if (pctVal != null) (abs(pctVal) / 100.0).toFloat().coerceIn(0.03f, 1f) else 0f
                    if (arcRatio > 0f) {
                        drawArc(
                            brush = Brush.linearGradient(listOf(accent2, accent)),
                            startAngle = -90f,
                            sweepAngle = 360f * arcRatio,
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = arcSize,
                            style = Stroke(width = sw, cap = StrokeCap.Round)
                        )
                    }
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    val pctNow = res.changePct
                    val ringMain = when {
                        pctNow == null -> "--"
                        abs(pctNow) <= 0.05 -> "0.0%"
                        pctNow > 0 -> "↑${String.format(Locale.CHINA, "%.1f", abs(pctNow))}%"
                        else -> "↓${String.format(Locale.CHINA, "%.1f", abs(pctNow))}%"
                    }
                    Text(
                        ringMain,
                        fontSize = if (ringMain.length >= 8) 13.sp else 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = accent,
                        maxLines = 1
                    )
                    Text(
                        if (pctNow == null) "上期无对比" else res.compareLabel,
                        fontSize = 9.sp,
                        color = Sub,
                        maxLines = 1
                    )
                }
            }
        }

        // 数据图区：平滑曲线 + 渐变面积 + 均值参考虚线
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    res.chartTitle,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = Ink,
                    modifier = Modifier.weight(1f)
                )
                Canvas(Modifier.width(16.dp).height(4.dp)) {
                    drawLine(
                        color = accent,
                        start = Offset(0f, size.height / 2),
                        end = Offset(size.width, size.height / 2),
                        strokeWidth = 2.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
                    )
                }
                Spacer(Modifier.width(4.dp))
                Text("均值线", fontSize = 10.sp, color = Sub)
            }

            if (res.windowTotalCents == 0L && res.series.all { it == 0L }) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(if (isIncome) "💳" else "🧾", fontSize = 24.sp)
                    Text(
                        "该周期暂无${if (isIncome) "收入" else "支出"}记录",
                        fontSize = 12.sp,
                        color = Sub
                    )
                }
            } else {
                val meanY = res.avgCents.toFloat()
                val values = res.series.map { it.toFloat() }
                val peakF = values.maxOrNull() ?: 1f
                val yMax = (maxOf(peakF, meanY) * 1.18f).coerceAtLeast(1f)

                // 顶部预留浮层空间，曲线本体 108.dp，支持点按与滑动连续查看各节点金额
                BoxWithConstraints(
                    Modifier
                        .fillMaxWidth()
                        .height(166.dp)
                ) {
                    val density = LocalDensity.current
                    val boxWPx = with(density) { maxWidth.toPx() }
                    val canvasHPx = with(density) { 108.dp.toPx() }
                    val padT = with(density) { 8.dp.toPx() }
                    val padB = with(density) { 8.dp.toPx() }
                    val padX = with(density) { 6.dp.toPx() }
                    val usableH = canvasHPx - padT - padB
                    val bubbleW = 154.dp
                    val bubbleWPx = with(density) { bubbleW.toPx() }

                    fun xAt(i: Int): Float =
                        if (values.size == 1) boxWPx / 2f else padX + i * (boxWPx - padX * 2) / (values.size - 1)
                    fun yAt(i: Int): Float =
                        (padB + usableH * (1f - (values[i] / yMax).coerceIn(0f, 1f)))
                            .coerceIn(padB * 0.4f, canvasHPx - padB * 0.4f)

                    val sel = selectedIdx
                    if (sel != null && sel in values.indices) {
                        val bx = (xAt(sel) - bubbleWPx / 2f)
                            .coerceIn(0f, (boxWPx - bubbleWPx).coerceAtLeast(0f))
                        Column(
                            Modifier
                                .align(Alignment.TopStart)
                                .offset { IntOffset(bx.roundToInt(), 0) }
                                .width(bubbleW)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xF21C2036))
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(1.dp)
                        ) {
                            Text(
                                res.pointLabels.getOrElse(sel) { "" },
                                fontSize = 10.sp,
                                color = Color(0xFFC8CEE8),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                "¥ ${Money.group(res.series[sel])}",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Canvas(
                        Modifier
                            .fillMaxWidth()
                            .height(108.dp)
                            .align(Alignment.BottomStart)
                            .semantics { contentDescription = "均值走势曲线图" }
                            .pointerInput(values) {
                                awaitPointerEventScope {
                                    while (true) {
                                        val ev = awaitPointerEvent()
                                        val pressedList = ev.changes.filter { it.pressed }
                                        if (pressedList.isNotEmpty()) {
                                            val px = pressedList.first().position.x
                                            val best = values.indices.minByOrNull { abs(xAt(it) - px) } ?: 0
                                            selectedIdx = best
                                            pressedList.forEach { ch ->
                                                if (abs(ch.position.x - ch.previousPosition.x) >= abs(ch.position.y - ch.previousPosition.y)) {
                                                    ch.consume()
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                    ) {
                        val w = size.width
                        val h = size.height

                        listOf(0.0f, 0.5f, 1.0f).forEach { gp ->
                            val gy = padT + usableH * gp
                            drawLine(
                                color = Color(0x186D5DF6),
                                start = Offset(0f, gy),
                                end = Offset(w, gy),
                                strokeWidth = 1.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 8f), 0f)
                            )
                        }

                        val pts = values.indices.map { Offset(xAt(it), yAt(it)) }
                        val my = (padB + usableH * (1f - (meanY / yMax).coerceIn(0f, 1f))).coerceIn(0f, h)
                        drawLine(
                            color = accent.copy(alpha = 0.8f),
                            start = Offset(0f, my),
                            end = Offset(w, my),
                            strokeWidth = 1.4.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(11f, 8f), 0f)
                        )

                        val linePath = Path()
                        if (pts.size == 1) {
                            linePath.moveTo(0f, pts[0].y)
                            linePath.lineTo(w, pts[0].y)
                        } else {
                            linePath.moveTo(pts[0].x, pts[0].y)
                            for (i in 0 until pts.size - 1) {
                                val p1 = pts[i]
                                val p2 = pts[i + 1]
                                val dx = (p2.x - p1.x) * 0.42f
                                linePath.cubicTo(p1.x + dx, p1.y, p2.x - dx, p2.y, p2.x, p2.y)
                            }
                        }
                        val areaPath = Path().apply {
                            addPath(linePath)
                            lineTo(w, h)
                            lineTo(0f, h)
                            close()
                        }
                        drawPath(
                            path = areaPath,
                            brush = Brush.verticalGradient(
                                listOf(accent.copy(alpha = 0.26f), accent.copy(alpha = 0.02f)),
                                startY = 0f,
                                endY = h
                            )
                        )
                        drawPath(
                            path = linePath,
                            brush = Brush.horizontalGradient(listOf(accent2, accent)),
                            style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
                        )

                        val selNow = selectedIdx
                        if (selNow != null && selNow in pts.indices) {
                            drawLine(
                                color = accent.copy(alpha = 0.5f),
                                start = Offset(pts[selNow].x, 0f),
                                end = Offset(pts[selNow].x, h),
                                strokeWidth = 1.2.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(7f, 6f), 0f)
                            )
                        }

                        val r = if (values.size <= 6) 4.dp.toPx() else 3.2.dp.toPx()
                        pts.forEachIndexed { idx, pt ->
                            when {
                                idx == selNow -> {
                                    drawCircle(accent.copy(alpha = 0.22f), 13.dp.toPx(), pt)
                                    drawCircle(accent, 6.dp.toPx(), pt)
                                    drawCircle(Color.White, 2.4.dp.toPx(), pt)
                                }
                                idx == pts.lastIndex -> {
                                    drawCircle(accent.copy(alpha = 0.18f), r * 2.1f, pt)
                                    drawCircle(accent, r, pt)
                                }
                                else -> {
                                    drawCircle(Color.White, r, pt)
                                    drawCircle(accent, r, pt, style = Stroke(width = 1.8.dp.toPx()))
                                }
                            }
                        }
                    }
                }

                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    res.axisLabels.forEach { lbl ->
                        Text(lbl, fontSize = 10.sp, color = Sub)
                    }
                }
            }
        }

        // 底部三项指标条
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(SurfaceSoft)
                .padding(vertical = 9.dp)
        ) {
            listOf(
                Triple(res.totalLabel, res.windowTotalCents, 0),
                Triple("上期均值", res.prevAvgCents, 1),
                Triple(res.peakLabel, res.peakCents, 2)
            ).forEach { (label, value, _) ->
                Column(
                    Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(label, fontSize = 10.sp, color = Sub)
                    Text(
                        "¥${Money.plain(value)}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
