package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.LedgerSnapshot
import com.example.domain.DateUtils
import com.example.domain.FinanceAnalytics
import com.example.domain.ForecastEngine
import com.example.domain.PeriodType
import com.example.ui.LedgerUiControls
import com.example.ui.components.AlertBanner
import com.example.ui.components.CandlestickChart
import com.example.ui.components.CumulativeLineChart
import com.example.ui.components.FintechCard
import com.example.ui.components.KpiCard
import com.example.ui.components.MonthlyHeatmapGrid
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CoralDown
import com.example.ui.theme.EmeraldUp
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LineBorder
import com.example.ui.theme.PanelInput
import com.example.ui.theme.SkyAccent
import com.example.ui.theme.TextMuted
import com.example.ui.theme.VioletAccent
import kotlin.math.roundToInt

@Composable
fun OverviewScreen(
    snap: LedgerSnapshot,
    controls: LedgerUiControls,
    onSetPeriod: (PeriodType) -> Unit,
    onShiftPeriod: (Int) -> Unit,
    onJumpToday: () -> Unit,
    onApplyAdviceAction: (String) -> Unit,
    onOpenQuickAdd: () -> Unit,
    onOpenAllTransactions: () -> Unit,
) {
    val range = remember(controls.periodType, controls.anchorDate) {
        DateUtils.periodRange(controls.periodType, controls.anchorDate)
    }
    val prevAnchor = remember(controls.periodType, controls.anchorDate) {
        DateUtils.shiftPeriod(controls.periodType, controls.anchorDate, -1)
    }
    val prevRange = remember(controls.periodType, prevAnchor) {
        DateUtils.periodRange(controls.periodType, prevAnchor)
    }
    val buckets = remember(controls.periodType, controls.anchorDate) {
        DateUtils.buckets(controls.periodType, controls.anchorDate, 6)
    }

    val totalBal = remember(snap) { FinanceAnalytics.totalBalance(snap) }
    val inc = remember(snap.transactions, range) { FinanceAnalytics.sumRange(snap.transactions, range, "income") }
    val exp = remember(snap.transactions, range) { FinanceAnalytics.sumRange(snap.transactions, range, "expense") }
    val prevInc = remember(snap.transactions, prevRange) { FinanceAnalytics.sumRange(snap.transactions, prevRange, "income") }
    val prevExp = remember(snap.transactions, prevRange) { FinanceAnalytics.sumRange(snap.transactions, prevRange, "expense") }
    val net = inc - exp
    val forecast = remember(snap, controls.periodType, controls.anchorDate) {
        ForecastEngine.forecastPeriod(snap, controls.periodType, controls.anchorDate)
    }
    val alerts = remember(snap, controls.periodType, controls.anchorDate) {
        FinanceAnalytics.buildAlerts(snap, controls.periodType, controls.anchorDate)
    }
    val advice = remember(snap) { FinanceAnalytics.buildAdvice(snap) }
    val candles = remember(snap) { FinanceAnalytics.candles12Weeks(snap) }
    val cumCur = remember(snap.transactions, range) { FinanceAnalytics.cumulativeSpending(snap.transactions, range, range.days) }
    val cumPrev = remember(snap.transactions, prevRange, range) { FinanceAnalytics.cumulativeSpending(snap.transactions, prevRange, range.days) }
    val spendInfo = remember(snap) { FinanceAnalytics.spendInfo(snap) }

    val balSpark = remember(snap, buckets) { buckets.map { FinanceAnalytics.balAt(snap, it.end) } }
    val incSpark = remember(snap.transactions, buckets) { buckets.map { FinanceAnalytics.sumRange(snap.transactions, it, "income") } }
    val expSpark = remember(snap.transactions, buckets) { buckets.map { FinanceAnalytics.sumRange(snap.transactions, it, "expense") } }
    val netSpark = remember(incSpark, expSpark) { incSpark.indices.map { i -> incSpark[i] - expSpark[i] } }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("overview_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(PanelInput)
                    .border(1.dp, LineBorder, RoundedCornerShape(12.dp))
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                TickerStat("Số dư", DateUtils.fmtCompact(totalBal.toDouble()), SkyAccent)
                TickerStat("Chi/ngày còn lại", "${DateUtils.fmtCompact(spendInfo.perDay)}/n", EmeraldUp)
                TickerStat("Hôm nay", DateUtils.fmtCompact(FinanceAnalytics.todaySpent(snap)), CoralDown)
                if (forecast != null) {
                    TickerStat("Dự báo cuối kỳ", DateUtils.fmtCompact(forecast.projBal), VioletAccent)
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PeriodType.entries.forEach { p ->
                        FilterChip(
                            selected = controls.periodType == p,
                            onClick = { onSetPeriod(p) },
                            label = { Text(p.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SkyAccent.copy(alpha = 0.2f),
                                selectedLabelColor = SkyAccent,
                            ),
                            modifier = Modifier.testTag("period_chip_${p.name.lowercase()}"),
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(PanelInput)
                        .border(1.dp, LineBorder, RoundedCornerShape(12.dp))
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    IconButton(onClick = { onShiftPeriod(-1) }, modifier = Modifier.testTag("period_prev_button")) {
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Kỳ trước")
                    }
                    Text(
                        text = range.label,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Row {
                        IconButton(onClick = onJumpToday, modifier = Modifier.testTag("period_today_button")) {
                            Icon(Icons.Rounded.Today, contentDescription = "Về hôm nay", tint = SkyAccent)
                        }
                        IconButton(onClick = { onShiftPeriod(1) }, modifier = Modifier.testTag("period_next_button")) {
                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Kỳ sau")
                        }
                    }
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KpiCard(
                        label = "Tổng số dư",
                        value = DateUtils.fmtCompact(totalBal.toDouble()),
                        deltaText = "${snap.wallets.size} ví & tài khoản",
                        accent = SkyAccent,
                        sparkValues = balSpark,
                        modifier = Modifier.weight(1f),
                    )
                    KpiCard(
                        label = "Thu ${range.label}",
                        value = DateUtils.fmtCompact(inc),
                        deltaText = deltaPct(inc, prevInc),
                        accent = EmeraldUp,
                        sparkValues = incSpark,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KpiCard(
                        label = "Chi ${range.label}",
                        value = DateUtils.fmtCompact(exp),
                        deltaText = deltaPct(exp, prevExp),
                        accent = CoralDown,
                        sparkValues = expSpark,
                        modifier = Modifier.weight(1f),
                    )
                    KpiCard(
                        label = "Chênh lệch ròng",
                        value = DateUtils.fmtCompact(net),
                        deltaText = if (inc > 0) "Tiết kiệm ${((net / inc) * 100).roundToInt()}%" else "Chưa có thu",
                        accent = VioletAccent,
                        sparkValues = netSpark,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        if (forecast != null) {
            item {
                FintechCard(borderColor = SkyAccent.copy(alpha = 0.4f)) {
                    SectionHeader(
                        title = "Thuật toán Dự báo thích ứng v4",
                        trailing = {
                            StatusPill(
                                text = forecast.fitPct?.let { "${forecast.model} · khớp ~$it%" } ?: forecast.model,
                                color = SkyAccent,
                            )
                        },
                    )
                    ForecastMetricRow("Số dư dự kiến cuối kỳ", DateUtils.fmtVnd(forecast.projBal), if (forecast.projBal >= 0) EmeraldUp else CoralDown, highlight = true)
                    ForecastMetricRow("Khoảng tin cậy P10 – P90", "${DateUtils.fmtCompact(forecast.low)} → ${DateUtils.fmtCompact(forecast.high)}", TextMuted)
                    ForecastMetricRow("Tổng chi dự kiến cả kỳ", DateUtils.fmtVnd(forecast.projExp), CoralDown)
                    ForecastMetricRow("Thu dự kiến còn lại", DateUtils.fmtVnd(forecast.remainInc), EmeraldUp)
                    ForecastMetricRow("Nhịp chi dự báo (${forecast.remain} ngày)", "${DateUtils.fmtVnd(forecast.rate)}/ngày", AmberGold)
                    ForecastMetricRow(
                        "Xác suất số dư âm",
                        "${(forecast.probNeg * 100).roundToInt()}%",
                        if (forecast.probNeg >= 0.25) CoralDown else EmeraldUp,
                    )
                    if (forecast.runOutDays != null) {
                        ForecastMetricRow("Đếm ngược cạn số dư", "${forecast.runOutDays.roundToInt()} ngày", CoralDown)
                    }
                    if (!forecast.weights.isNullOrEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            forecast.weights.forEach { w ->
                                StatusPill("${w.name}: ${(w.weight * 100).roundToInt()}%", VioletAccent)
                            }
                        }
                    }
                    if (forecast.catBreak.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        Text("Dự báo chi còn lại theo danh mục", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                        Spacer(Modifier.height(6.dp))
                        forecast.catBreak.take(5).forEach { c ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Box(modifier = Modifier.size(8.dp).clip(RoundedCornerShape(3.dp)).background(Color(DateUtils.parseHexColor(c.color))))
                                    Text(c.name, style = MaterialTheme.typography.bodyMedium)
                                }
                                Text(DateUtils.fmtVnd(c.total), fontFamily = JetBrainsMono, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }
        }

        item {
            FintechCard {
                SectionHeader("Cảnh báo & Nhịp chi tiêu", subtitle = "${alerts.size} mục")
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    alerts.take(4).forEach { a -> AlertBanner(alert = a) }
                }
            }
        }

        item {
            FintechCard {
                SectionHeader("Trợ lý nhận xét tài chính")
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    advice.take(4).forEach { a ->
                        AlertBanner(
                            alert = a,
                            onAction = a.actionId?.let { id -> { onApplyAdviceAction(id) } },
                        )
                    }
                }
            }
        }

        item {
            FintechCard {
                SectionHeader("Biểu đồ nến dòng tiền 12 tuần")
                CandlestickChart(candles = candles)
            }
        }

        item {
            val scaledLimit = (snap.settings.limit * controls.periodType.monthFactor).roundToInt().toLong()
            FintechCard {
                SectionHeader("Chi tiêu lũy kế trong kỳ")
                CumulativeLineChart(current = cumCur, previous = cumPrev, budgetLimit = scaledLimit)
            }
        }

        item {
            val calMonth = controls.anchorDate.take(7)
            val monthRange = DateUtils.periodRange(PeriodType.MONTH, controls.anchorDate)
            val dayExp = remember(snap.transactions, monthRange) { FinanceAnalytics.dayExpenses(snap.transactions, monthRange) }
            FintechCard {
                SectionHeader("Bản đồ nhiệt chi tiêu", subtitle = calMonth)
                MonthlyHeatmapGrid(ym = calMonth, dayExpenses = dayExp)
            }
        }

        item {
            FintechCard {
                SectionHeader(
                    title = "Giao dịch gần đây",
                    trailing = {
                        Row {
                            TextButton(onClick = onOpenQuickAdd) { Text("Nhập nhanh") }
                            TextButton(onClick = onOpenAllTransactions) { Text("Tất cả") }
                        }
                    },
                )
                if (snap.transactions.isEmpty()) {
                    Text(
                        "Chưa có giao dịch nào. Vào tab Nhập nhanh để nhắn tự nhiên hoặc tạo dữ liệu mẫu 180 ngày ở Cài đặt.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextMuted,
                    )
                } else {
                    val catMap = remember(snap.categories) { snap.categories.associateBy { it.id } }
                    val walMap = remember(snap.wallets) { snap.wallets.associateBy { it.id } }
                    snap.transactions.take(8).forEachIndexed { idx, t ->
                        if (idx > 0) HorizontalDivider(color = LineBorder, modifier = Modifier.padding(vertical = 6.dp))
                        val amtColor = when (t.type) {
                            "income" -> EmeraldUp
                            "transfer" -> VioletAccent
                            else -> CoralDown
                        }
                        val sign = when (t.type) {
                            "income" -> "+"
                            "transfer" -> "⇄ "
                            else -> "−"
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(t.note.ifBlank { catMap[t.cat]?.name ?: "Giao dịch" }, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                                Text(
                                    "${DateUtils.dmy(t.date)} · ${catMap[t.cat]?.name ?: t.cat} · ${walMap[t.wallet]?.name ?: t.wallet}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted,
                                )
                            }
                            Text(
                                text = "$sign${DateUtils.fmtVnd(t.amount)}",
                                color = amtColor,
                                fontFamily = JetBrainsMono,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TickerStat(label: String, value: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = TextMuted)
        Text(value, style = MaterialTheme.typography.labelLarge, fontFamily = JetBrainsMono, color = color)
    }
}

@Composable
private fun ForecastMetricRow(label: String, value: String, color: Color, highlight: Boolean = false) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (highlight) Modifier.clip(RoundedCornerShape(10.dp)).background(SkyAccent.copy(alpha = 0.08f)).padding(10.dp) else Modifier.padding(vertical = 5.dp)),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
        Text(value, fontFamily = JetBrainsMono, fontWeight = if (highlight) FontWeight.Bold else FontWeight.SemiBold, color = color)
    }
}

private fun deltaPct(cur: Double, prev: Double): String {
    if (prev <= 0.0) return if (cur > 0.0) "Kỳ trước: 0" else "Chưa biến động"
    val pct = (((cur - prev) / prev) * 100.0).roundToInt()
    return if (pct >= 0) "+$pct% so với kỳ trước" else "$pct% so với kỳ trước"
}
