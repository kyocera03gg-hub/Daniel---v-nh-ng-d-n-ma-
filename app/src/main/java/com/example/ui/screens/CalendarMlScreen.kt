package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.LedgerSnapshot
import com.example.domain.DateUtils
import com.example.domain.FinanceAnalytics
import com.example.domain.ForecastEngine
import com.example.domain.PeriodType
import com.example.ui.LedgerUiControls
import com.example.ui.components.DailyComparisonLineChart
import com.example.ui.components.FintechCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.CoralDown
import com.example.ui.theme.EmeraldUp
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LineBorder
import com.example.ui.theme.PanelInput
import com.example.ui.theme.SkyAccent
import com.example.ui.theme.TextMuted
import com.example.ui.theme.VioletAccent

@Composable
fun CalendarMlScreen(
    snap: LedgerSnapshot,
    controls: LedgerUiControls,
    onSetMonth: (String) -> Unit,
    onTogglePred: (Boolean) -> Unit,
) {
    val ym = controls.calendarMonth
    val ml = remember(snap, ym) { ForecastEngine.monthML(snap, ym) }
    val monthRange = remember(ym) { DateUtils.periodRange(PeriodType.MONTH, "$ym-01") }
    val actualExp = remember(snap.transactions, monthRange) { FinanceAnalytics.dayExpenses(snap.transactions, monthRange) }
    val actualInc = remember(snap.transactions, monthRange) {
        val m = mutableMapOf<String, Double>()
        snap.transactions.filter { it.type == "income" && it.date in monthRange.start..monthRange.end }.forEach {
            m[it.date] = (m[it.date] ?: 0.0) + it.amount
        }
        m
    }
    val today = DateUtils.today()
    val weekdays = listOf("T2", "T3", "T4", "T5", "T6", "T7", "CN")

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            FintechCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { onSetMonth(DateUtils.shiftPeriod(PeriodType.MONTH, "$ym-01", -1).take(7)) }) {
                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Tháng trước")
                        }
                        Text("Tháng $ym", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        IconButton(onClick = { onSetMonth(DateUtils.shiftPeriod(PeriodType.MONTH, "$ym-01", 1).take(7)) }) {
                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Tháng sau")
                        }
                    }
                    FilterChip(
                        selected = controls.calendarShowPred,
                        onClick = { onTogglePred(!controls.calendarShowPred) },
                        label = { Text("Dự báo v4") },
                    )
                }
                StatusPill(ml.model, VioletAccent)
                Spacer(Modifier.height(10.dp))

                val firstOffset = DateUtils.weekdayMon0(ml.allDates.first())
                val cells = List(firstOffset) { null } + ml.allDates
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    weekdays.forEach { w ->
                        Text(w, modifier = Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall, color = TextMuted)
                    }
                }
                Spacer(Modifier.height(4.dp))
                cells.chunked(7).forEach { row ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        for (i in 0 until 7) {
                            val d = row.getOrNull(i)
                            if (d == null) {
                                Spacer(Modifier.weight(1f).height(62.dp))
                            } else {
                                val exp = actualExp[d] ?: 0.0
                                val inc = actualInc[d] ?: 0.0
                                val pred = ml.map[d] ?: 0.0
                                val isToday = d == today
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(62.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (exp > 0) CoralDown.copy(alpha = 0.08f) else PanelInput)
                                        .border(if (isToday) 1.5.dp else 1.dp, if (isToday) SkyAccent else LineBorder, RoundedCornerShape(8.dp))
                                        .padding(4.dp),
                                    verticalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(d.substring(8, 10), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = if (isToday) SkyAccent else TextMuted)
                                    Column {
                                        if (exp > 0) Text("−${DateUtils.fmtCompact(exp)}", fontSize = 9.sp, color = CoralDown, maxLines = 1)
                                        if (inc > 0) Text("+${DateUtils.fmtCompact(inc)}", fontSize = 9.sp, color = EmeraldUp, maxLines = 1)
                                        if (controls.calendarShowPred && pred > 0) {
                                            Text("~${DateUtils.fmtCompact(pred)}", fontSize = 9.sp, color = VioletAccent, maxLines = 1)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                }
            }
        }

        item {
            FintechCard {
                SectionHeader("Thực chi vs Dự báo v4 từng ngày")
                DailyComparisonLineChart(dates = ml.allDates, actualMap = actualExp, predMap = ml.map)
            }
        }

        item {
            val historyMonths = remember(snap.transactions) {
                DateUtils.buckets(PeriodType.MONTH, DateUtils.today(), 12).reversed()
            }
            FintechCard {
                SectionHeader("Tổng hợp 12 tháng gần đây")
                historyMonths.forEachIndexed { idx, mr ->
                    val inc = FinanceAnalytics.sumRange(snap.transactions, mr, "income")
                    val exp = FinanceAnalytics.sumRange(snap.transactions, mr, "expense")
                    if (idx > 0) HorizontalDivider(color = LineBorder, modifier = Modifier.padding(vertical = 6.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(mr.label, fontWeight = FontWeight.Medium)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("+${DateUtils.fmtCompact(inc)}", fontFamily = JetBrainsMono, color = EmeraldUp)
                            Text("−${DateUtils.fmtCompact(exp)}", fontFamily = JetBrainsMono, color = CoralDown)
                        }
                    }
                }
            }
        }
    }
}
