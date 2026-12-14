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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.LedgerSnapshot
import com.example.domain.DateUtils
import com.example.domain.FinanceAnalytics
import com.example.domain.PeriodType
import com.example.ui.components.DonutChart
import com.example.ui.components.DonutSlice
import com.example.ui.components.FintechCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.AmberGold
import com.example.ui.theme.BgObsidian
import com.example.ui.theme.CoralDown
import com.example.ui.theme.EmeraldUp
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LineBorder
import com.example.ui.theme.PanelInput
import com.example.ui.theme.SkyAccent
import com.example.ui.theme.TextMuted
import kotlin.math.pow
import kotlin.math.roundToInt

@Composable
fun BudgetAnalysisScreen(
    snap: LedgerSnapshot,
    onApplySmartLimits: (Map<String, Long>, Long?) -> Unit,
    onUpdateCategoryBudget: (String, Long) -> Unit,
) {
    val curMonth = remember { DateUtils.periodRange(PeriodType.MONTH, DateUtils.today()) }
    val (smartRows, scaledDown) = remember(snap) { FinanceAnalytics.smartLimits(snap) }
    val expCats = remember(snap.categories) { snap.categories.filter { it.type == "expense" } }
    val catSpent = remember(snap.transactions, expCats, curMonth) {
        expCats.map { c -> c to FinanceAnalytics.sumRange(snap.transactions, curMonth, "expense", c.id) }
    }
    val totalMonthExp = remember(catSpent) { catSpent.sumOf { it.second } }
    val donutSlices = remember(catSpent) {
        catSpent.filter { it.second > 0.0 }
            .sortedByDescending { it.second }
            .map { (c, v) -> DonutSlice(c.name, v, Color(DateUtils.parseHexColor(c.color))) }
    }
    val anomalies = remember(snap, curMonth) { FinanceAnalytics.anomalies(snap, curMonth) }
    val patterns = remember(snap) { FinanceAnalytics.recurringPatterns(snap) }

    var simMonthlyText by remember { mutableStateOf("2000000") }
    var simYearsText by remember { mutableStateOf("5") }
    var simRateText by remember { mutableStateOf("7") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (smartRows.isNotEmpty()) {
            item {
                FintechCard(borderColor = SkyAccent.copy(alpha = 0.4f)) {
                    SectionHeader(
                        title = "Hạn mức thông minh v4",
                        trailing = { if (scaledDown) StatusPill("Đã tối ưu tiết kiệm 20%", EmeraldUp) },
                    )
                    smartRows.forEach { row ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(row.category.name)
                            Text(DateUtils.fmtVnd(row.suggested), fontFamily = JetBrainsMono, color = SkyAccent, fontWeight = FontWeight.Bold)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = {
                            val map = smartRows.associate { it.category.id to it.suggested }
                            val totLimit = smartRows.sumOf { it.suggested } + FinanceAnalytics.fixedMonthly(snap).toLong()
                            onApplySmartLimits(map, totLimit)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = SkyAccent, contentColor = BgObsidian),
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Áp dụng toàn bộ hạn mức gợi ý", fontWeight = FontWeight.Bold) }
                }
            }
        }

        item {
            FintechCard {
                SectionHeader("Phân bổ chi tiêu tháng này")
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    DonutChart(slices = donutSlices, centerLabel = DateUtils.fmtCompact(totalMonthExp))
                }
                Spacer(Modifier.height(12.dp))
                catSpent.forEach { (c, spent) ->
                    val b = c.budget
                    val ratio = if (b > 0L) (spent / b.toDouble()).toFloat().coerceIn(0f, 1f) else 0f
                    val col = Color(DateUtils.parseHexColor(c.color))
                    var editBudget by remember(c.id, c.budget) { mutableStateOf(if (c.budget > 0L) c.budget.toString() else "") }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 5.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(PanelInput)
                            .border(1.dp, LineBorder, RoundedCornerShape(12.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Box(modifier = Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(col))
                                Text(c.name, fontWeight = FontWeight.SemiBold)
                            }
                            Text(
                                "${DateUtils.fmtCompact(spent)}${if (b > 0) " / ${DateUtils.fmtCompact(b.toDouble())}" else ""}",
                                fontFamily = JetBrainsMono,
                                color = if (b > 0 && spent > b) CoralDown else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        if (b > 0L) {
                            LinearProgressIndicator(
                                progress = { ratio },
                                color = if (spent > b) CoralDown else col,
                                trackColor = LineBorder,
                                modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(99.dp)),
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = editBudget,
                                onValueChange = { editBudget = it.filter { ch -> ch.isDigit() } },
                                label = { Text("Ngân sách/tháng") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                            OutlinedButton(
                                onClick = { onUpdateCategoryBudget(c.id, editBudget.toLongOrNull() ?: 0L) },
                            ) { Text("Lưu") }
                        }
                    }
                }
            }
        }

        if (anomalies.isNotEmpty() || patterns.isNotEmpty()) {
            item {
                FintechCard {
                    SectionHeader("Khoản chi bất thường & Lặp lại")
                    anomalies.take(4).forEach { an ->
                        Text(
                            "• Bất thường: ${an.tx.note} (${DateUtils.fmtVnd(an.tx.amount)}, z=${String.format("%.1f", an.zScore)})",
                            color = AmberGold,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    patterns.forEach { pt ->
                        Text(
                            "• Lặp ${pt.monthsCount} tháng: ${pt.note} (~${DateUtils.fmtVnd(pt.avgAmount)})",
                            color = TextMuted,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
        }

        item {
            val m = simMonthlyText.toDoubleOrNull() ?: 0.0
            val y = (simYearsText.toIntOrNull() ?: 5).coerceIn(1, 50)
            val r = (simRateText.toDoubleOrNull() ?: 7.0) / 100.0 / 12.0
            val months = y * 12
            val futureVal = if (r > 0) m * (((1 + r).pow(months) - 1) / r) else m * months
            val principal = m * months
            FintechCard {
                SectionHeader("Mô phỏng tích lũy lãi kép")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = simMonthlyText,
                        onValueChange = { simMonthlyText = it.filter { c -> c.isDigit() } },
                        label = { Text("Góp/tháng") },
                        singleLine = true,
                        modifier = Modifier.weight(1.3f),
                    )
                    OutlinedTextField(
                        value = simYearsText,
                        onValueChange = { simYearsText = it.filter { c -> c.isDigit() } },
                        label = { Text("Số năm") },
                        singleLine = true,
                        modifier = Modifier.weight(0.8f),
                    )
                    OutlinedTextField(
                        value = simRateText,
                        onValueChange = { simRateText = it },
                        label = { Text("%/năm") },
                        singleLine = true,
                        modifier = Modifier.weight(0.8f),
                    )
                }
                Spacer(Modifier.height(10.dp))
                HorizontalDivider(color = LineBorder)
                Spacer(Modifier.height(8.dp))
                Text("Sau $y năm nhận được: ${DateUtils.fmtVnd(futureVal)}", fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold, color = EmeraldUp)
                Text("Tiền gốc: ${DateUtils.fmtVnd(principal)} · Tiền lãi: ${DateUtils.fmtVnd(futureVal - principal)}", style = MaterialTheme.typography.bodyMedium, color = TextMuted)
            }
        }
    }
}
