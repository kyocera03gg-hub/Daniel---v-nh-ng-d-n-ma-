package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.CandleBar
import com.example.domain.DateUtils
import com.example.ui.theme.CoralDown
import com.example.ui.theme.EmeraldUp
import com.example.ui.theme.LineBorder
import com.example.ui.theme.PanelInput
import com.example.ui.theme.SkyAccent
import com.example.ui.theme.TextMuted
import com.example.ui.theme.VioletAccent
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

@Composable
fun SparklineChart(
    values: List<Double>,
    lineColor: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.height(36.dp).fillMaxWidth()) {
        if (values.size < 2) return@Canvas
        val mn = values.min()
        val mx = values.max()
        val span = (mx - mn).takeIf { it > 0.0 } ?: 1.0
        val pad = 4f
        val w = size.width - pad * 2
        val h = size.height - pad * 2
        val path = Path()
        val area = Path()
        values.forEachIndexed { idx, v ->
            val x = pad + (idx.toFloat() / (values.size - 1)) * w
            val y = pad + h - (((v - mn) / span).toFloat() * h)
            if (idx == 0) {
                path.moveTo(x, y)
                area.moveTo(x, size.height)
                area.lineTo(x, y)
            } else {
                path.lineTo(x, y)
                area.lineTo(x, y)
            }
            if (idx == values.lastIndex) {
                area.lineTo(x, size.height)
                area.close()
            }
        }
        drawPath(
            path = area,
            brush = Brush.verticalGradient(listOf(lineColor.copy(alpha = 0.25f), Color.Transparent)),
        )
        drawPath(
            path = path,
            color = lineColor,
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
        )
    }
}

@Composable
fun CandlestickChart(
    candles: List<CandleBar>,
    modifier: Modifier = Modifier,
) {
    if (candles.isEmpty()) {
        EmptyChartPlaceholder("Chưa có đủ dữ liệu để vẽ nến 12 tuần")
        return
    }
    val mn = candles.minOf { min(it.low, it.open) }
    val mx = candles.maxOf { max(it.high, it.close) }
    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(modifier = Modifier.fillMaxWidth().height(190.dp)) {
            val leftPad = 8.dp.toPx()
            val rightPad = 8.dp.toPx()
            val topPad = 10.dp.toPx()
            val bottomPad = 10.dp.toPx()
            val chartW = size.width - leftPad - rightPad
            val chartH = size.height - topPad - bottomPad
            val span = (mx - mn).takeIf { it > 0.0 } ?: 1.0
            fun yOf(v: Double): Float = topPad + chartH - (((v - mn) / span).toFloat() * chartH)

            for (g in 0..3) {
                val gy = topPad + (g / 3f) * chartH
                drawLine(LineBorder.copy(alpha = 0.6f), Offset(leftPad, gy), Offset(size.width - rightPad, gy), strokeWidth = 1f)
            }
            if (mn < 0 && mx > 0) {
                val zy = yOf(0.0)
                drawLine(
                    color = SkyAccent.copy(alpha = 0.5f),
                    start = Offset(leftPad, zy),
                    end = Offset(size.width - rightPad, zy),
                    strokeWidth = 1.5f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f)),
                )
            }

            val step = chartW / candles.size
            val bodyW = (step * 0.56f).coerceIn(4.dp.toPx(), 18.dp.toPx())
            candles.forEachIndexed { idx, c ->
                val cx = leftPad + step * (idx + 0.5f)
                val up = c.close >= c.open
                val col = if (up) EmeraldUp else CoralDown
                drawLine(col, Offset(cx, yOf(c.high)), Offset(cx, yOf(c.low)), strokeWidth = 1.8.dp.toPx())
                val yOpen = yOf(c.open)
                val yClose = yOf(c.close)
                val top = min(yOpen, yClose)
                val height = max(3f, abs(yClose - yOpen))
                drawRect(
                    color = col,
                    topLeft = Offset(cx - bodyW / 2f, top),
                    size = Size(bodyW, height),
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(DateUtils.fmtCompact(mn), style = MaterialTheme.typography.labelSmall, color = TextMuted)
            Text("${candles.first().label} → ${candles.last().label}", style = MaterialTheme.typography.labelSmall, color = TextMuted)
            Text(DateUtils.fmtCompact(mx), style = MaterialTheme.typography.labelSmall, color = TextMuted)
        }
    }
}

@Composable
fun CumulativeLineChart(
    current: List<Double?>,
    previous: List<Double?>,
    budgetLimit: Long,
    modifier: Modifier = Modifier,
) {
    val allVals = current.filterNotNull() + previous.filterNotNull() +
        if (budgetLimit > 0L) listOf(budgetLimit.toDouble()) else emptyList()
    if (allVals.isEmpty()) {
        EmptyChartPlaceholder("Chưa có chi tiêu trong kỳ")
        return
    }
    val mx = max(1.0, allVals.max() * 1.08)
    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(modifier = Modifier.fillMaxWidth().height(175.dp)) {
            val pad = 8.dp.toPx()
            val w = size.width - pad * 2
            val h = size.height - pad * 2
            val n = max(2, max(current.size, previous.size))
            fun xOf(i: Int) = pad + (i.toFloat() / (n - 1)) * w
            fun yOf(v: Double) = pad + h - ((v / mx).toFloat().coerceIn(0f, 1f) * h)

            for (g in 0..3) {
                val gy = pad + (g / 3f) * h
                drawLine(LineBorder.copy(alpha = 0.55f), Offset(pad, gy), Offset(size.width - pad, gy), 1f)
            }
            if (budgetLimit > 0L) {
                val ly = yOf(budgetLimit.toDouble())
                drawLine(
                    color = CoralDown.copy(alpha = 0.7f),
                    start = Offset(pad, ly),
                    end = Offset(size.width - pad, ly),
                    strokeWidth = 1.5.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)),
                )
            }
            val prevPath = Path()
            var startedPrev = false
            previous.forEachIndexed { idx, v ->
                if (v != null) {
                    val x = xOf(idx); val y = yOf(v)
                    if (!startedPrev) { prevPath.moveTo(x, y); startedPrev = true } else prevPath.lineTo(x, y)
                }
            }
            if (startedPrev) {
                drawPath(prevPath, TextMuted.copy(alpha = 0.75f), style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))))
            }

            val curPath = Path()
            var startedCur = false
            current.forEachIndexed { idx, v ->
                if (v != null) {
                    val x = xOf(idx); val y = yOf(v)
                    if (!startedCur) { curPath.moveTo(x, y); startedCur = true } else curPath.lineTo(x, y)
                }
            }
            if (startedCur) {
                drawPath(curPath, CoralDown, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            LegendDot(CoralDown, "Kỳ này")
            LegendDot(TextMuted, "Kỳ trước")
            if (budgetLimit > 0L) LegendDot(CoralDown.copy(alpha = 0.7f), "Hạn mức ${DateUtils.fmtCompact(budgetLimit.toDouble())}")
        }
    }
}

data class DonutSlice(val label: String, val value: Double, val color: Color)

@Composable
fun DonutChart(
    slices: List<DonutSlice>,
    centerLabel: String,
    modifier: Modifier = Modifier,
) {
    val total = slices.sumOf { it.value }
    if (total <= 0.0) {
        EmptyChartPlaceholder("Chưa có dữ liệu phân bổ danh mục")
        return
    }
    Box(modifier = modifier.size(188.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokeW = 28.dp.toPx()
            val inset = strokeW / 2f + 4.dp.toPx()
            val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
            var startAngle = -90f
            slices.forEach { s ->
                val sweep = ((s.value / total) * 360.0).toFloat()
                drawArc(
                    color = s.color,
                    startAngle = startAngle,
                    sweepAngle = (sweep - 1.5f).coerceAtLeast(1f),
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = strokeW, cap = StrokeCap.Butt),
                )
                startAngle += sweep
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Tổng chi", style = MaterialTheme.typography.labelSmall, color = TextMuted)
            Text(centerLabel, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun DailyComparisonLineChart(
    dates: List<String>,
    actualMap: Map<String, Double>,
    predMap: Map<String, Double>,
    modifier: Modifier = Modifier,
) {
    if (dates.isEmpty()) return
    val vals = dates.flatMap { listOf(actualMap[it] ?: 0.0, predMap[it] ?: 0.0) }
    val mx = max(1.0, (vals.maxOrNull() ?: 0.0) * 1.1)
    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(modifier = Modifier.fillMaxWidth().height(170.dp)) {
            val pad = 8.dp.toPx()
            val w = size.width - pad * 2
            val h = size.height - pad * 2
            val n = max(2, dates.size)
            fun xOf(i: Int) = pad + (i.toFloat() / (n - 1)) * w
            fun yOf(v: Double) = pad + h - ((v / mx).toFloat().coerceIn(0f, 1f) * h)

            for (g in 0..3) {
                val gy = pad + (g / 3f) * h
                drawLine(LineBorder.copy(alpha = 0.55f), Offset(pad, gy), Offset(size.width - pad, gy), 1f)
            }
            val predPath = Path()
            dates.forEachIndexed { idx, d ->
                val x = xOf(idx); val y = yOf(predMap[d] ?: 0.0)
                if (idx == 0) predPath.moveTo(x, y) else predPath.lineTo(x, y)
            }
            drawPath(predPath, VioletAccent, style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))))

            val today = DateUtils.today()
            val actPath = Path()
            var started = false
            dates.forEachIndexed { idx, d ->
                if (d <= today) {
                    val x = xOf(idx); val y = yOf(actualMap[d] ?: 0.0)
                    if (!started) { actPath.moveTo(x, y); started = true } else actPath.lineTo(x, y)
                }
            }
            if (started) {
                drawPath(actPath, CoralDown, style = Stroke(2.4.dp.toPx(), cap = StrokeCap.Round))
            }
        }
        Row(modifier = Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            LegendDot(CoralDown, "Thực chi")
            LegendDot(VioletAccent, "Dự báo v4")
        }
    }
}

@Composable
fun MonthlyHeatmapGrid(
    ym: String,
    dayExpenses: Map<String, Double>,
    modifier: Modifier = Modifier,
) {
    val parts = ym.split("-")
    val y = parts.getOrNull(0)?.toIntOrNull() ?: return
    val m = parts.getOrNull(1)?.toIntOrNull() ?: return
    val first = DateUtils.monthDate(y, m - 1, 1)
    val dim = DateUtils.parseDate(first).getActualMaximum(java.util.Calendar.DAY_OF_MONTH)
    val offset = DateUtils.weekdayMon0(first)
    val maxVal = max(1.0, (1..dim).maxOf { d -> dayExpenses[DateUtils.monthDate(y, m - 1, d)] ?: 0.0 })
    val today = DateUtils.today()
    val weekdays = listOf("T2", "T3", "T4", "T5", "T6", "T7", "CN")

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            weekdays.forEach { wd ->
                Text(wd, modifier = Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall, color = TextMuted)
            }
        }
        val cells = List(offset) { null } + (1..dim).map { it }
        cells.chunked(7).forEach { row ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (i in 0 until 7) {
                    val day = row.getOrNull(i)
                    if (day == null) {
                        Spacer(Modifier.weight(1f).aspectRatio(1f))
                    } else {
                        val dStr = DateUtils.monthDate(y, m - 1, day)
                        val v = dayExpenses[dStr] ?: 0.0
                        val ratio = (v / maxVal).toFloat().coerceIn(0f, 1f)
                        val bg = if (v <= 0.0) PanelInput else CoralDown.copy(alpha = 0.14f + 0.58f * ratio)
                        val border = if (dStr == today) SkyAccent else LineBorder
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(bg)
                                .border(if (dStr == today) 1.5.dp else 1.dp, border, RoundedCornerShape(8.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = day.toString(),
                                fontSize = 11.sp,
                                color = if (dStr == today) SkyAccent else MaterialTheme.colorScheme.onSurface,
                                fontWeight = if (dStr == today) FontWeight.Bold else FontWeight.Normal,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(modifier = Modifier.size(8.dp).clip(RoundedCornerShape(4.dp)).background(color))
        Text(label, style = MaterialTheme.typography.labelSmall, color = TextMuted)
    }
}

@Composable
private fun EmptyChartPlaceholder(msg: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(120.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(PanelInput)
            .border(1.dp, LineBorder, RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Text(msg, style = MaterialTheme.typography.bodyMedium, color = TextMuted)
    }
}
