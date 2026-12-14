package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.IdGen
import com.example.data.model.Campaign
import com.example.data.model.DefaultSeeds
import com.example.data.model.LedgerSnapshot
import com.example.data.model.SavingsGoal
import com.example.domain.DateUtils
import com.example.domain.FinanceAnalytics
import com.example.ui.components.AlertBanner
import com.example.ui.components.FintechCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.BgObsidian
import com.example.ui.theme.CoralDown
import com.example.ui.theme.EmeraldUp
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LineBorder
import com.example.ui.theme.PanelInput
import com.example.ui.theme.SkyAccent
import com.example.ui.theme.TextMuted
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AssistantGoalsScreen(
    snap: LedgerSnapshot,
    onDismissReminder: (String) -> Unit,
    onApplySavingPlan: (Map<String, Long>) -> Unit,
    onSaveGoal: (SavingsGoal, Boolean) -> Unit,
    onContributeGoal: (SavingsGoal, Long, String) -> Unit,
    onDeleteGoal: (String) -> Unit,
    onSaveCampaign: (Campaign, Boolean) -> Unit,
    onToggleCampaignStep: (Campaign, Int) -> Unit,
    onDeleteCampaign: (String) -> Unit,
) {
    val reminders = remember(snap) { FinanceAnalytics.buildReminders(snap) }
    val plans = remember(snap) { FinanceAnalytics.savingPlans(snap) }
    var showAddGoal by remember { mutableStateOf(false) }
    var contribTarget by remember { mutableStateOf<SavingsGoal?>(null) }
    var showAddCamp by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (reminders.isNotEmpty()) {
            item {
                FintechCard {
                    SectionHeader("Nhắc nhở hôm nay", subtitle = "${reminders.size} việc")
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        reminders.forEach { r ->
                            AlertBanner(alert = r, onDismiss = r.dismissKey?.let { k -> { onDismissReminder(k) } })
                        }
                    }
                }
            }
        }

        item {
            FintechCard {
                SectionHeader("3 Phương án tiết kiệm từ thu chi 60 ngày")
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    plans.forEachIndexed { idx, p ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(PanelInput)
                                .border(1.dp, if (idx == 1) EmeraldUp.copy(alpha = 0.5f) else LineBorder, RoundedCornerShape(12.dp))
                                .padding(12.dp),
                        ) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(p.name, fontWeight = FontWeight.Bold)
                                StatusPill(
                                    text = if (p.saveMonthly >= 0) "Dư ${DateUtils.fmtCompact(p.saveMonthly)}/th" else "Âm ${DateUtils.fmtCompact(-p.saveMonthly)}",
                                    color = if (p.saveMonthly >= 0) EmeraldUp else CoralDown,
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "Chi dự kiến ${DateUtils.fmtVnd(p.spendMonthly)}/tháng" +
                                    (p.monthsToGoal?.let { " · Đạt mục tiêu sau $it tháng" } ?: ""),
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextMuted,
                            )
                            if (p.budgets.isNotEmpty()) {
                                Spacer(Modifier.height(6.dp))
                                OutlinedButton(onClick = { onApplySavingPlan(p.budgets) }) {
                                    Text("Áp dụng ngân sách phương án này")
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            FintechCard {
                SectionHeader(
                    title = "Mục tiêu tài chính (${snap.goals.size})",
                    trailing = {
                        TextButton(onClick = { showAddGoal = true }) {
                            Icon(Icons.Rounded.Add, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("Tạo mục tiêu")
                        }
                    },
                )
                if (snap.goals.isEmpty()) {
                    Text("Chưa có mục tiêu tích lũy (quỹ dự phòng, du lịch, mua sắm...).", color = TextMuted)
                } else {
                    snap.goals.forEach { g ->
                        val savedTot = FinanceAnalytics.goalSavedTotal(g)
                        val pct = (savedTot.toFloat() / g.target.toFloat()).coerceIn(0f, 1f)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(PanelInput)
                                .border(1.dp, LineBorder, RoundedCornerShape(12.dp))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column {
                                    StatusPill(DefaultSeeds.goalTypeLabels[g.goalType] ?: g.goalType, SkyAccent)
                                    Spacer(Modifier.height(4.dp))
                                    Text(g.name, fontWeight = FontWeight.Bold)
                                }
                                IconButton(onClick = { onDeleteGoal(g.id) }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Xoá mục tiêu", tint = CoralDown)
                                }
                            }
                            LinearProgressIndicator(
                                progress = { pct },
                                color = EmeraldUp,
                                trackColor = LineBorder,
                                modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(99.dp)),
                            )
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${DateUtils.fmtVnd(savedTot)} / ${DateUtils.fmtVnd(g.target)}", fontFamily = JetBrainsMono)
                                Text("${(pct * 100).roundToInt()}%", fontFamily = JetBrainsMono, color = EmeraldUp, fontWeight = FontWeight.Bold)
                            }
                            Button(
                                onClick = { contribTarget = g },
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldUp, contentColor = BgObsidian),
                            ) { Text("+ Góp tiền vào mục tiêu") }
                        }
                    }
                }
            }
        }

        item {
            FintechCard {
                SectionHeader(
                    title = "Chiến dịch tiết kiệm (${snap.campaigns.size})",
                    trailing = {
                        TextButton(onClick = { showAddCamp = true }) {
                            Icon(Icons.Rounded.Add, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("Tạo chiến dịch")
                        }
                    },
                )
                if (snap.campaigns.isEmpty()) {
                    Text("Tạo thử thách tiết kiệm 30 ngày hoặc 52 tuần leo thang.", color = TextMuted)
                } else {
                    snap.campaigns.forEach { camp ->
                        val steps = FinanceAnalytics.campaignSteps(camp)
                        val doneTotal = steps.filter { it.index.toString() in camp.done }.sumOf { it.amount }
                        val allTotal = steps.sumOf { it.amount }.coerceAtLeast(1L)
                        val today = DateUtils.today()
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(PanelInput)
                                .border(1.dp, LineBorder, RoundedCornerShape(12.dp))
                                .padding(12.dp),
                        ) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column {
                                    Text(camp.name, fontWeight = FontWeight.Bold)
                                    Text(
                                        "${camp.done.size}/${steps.size} mốc · Đã gom ${DateUtils.fmtVnd(doneTotal)} / ${DateUtils.fmtVnd(allTotal)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextMuted,
                                    )
                                }
                                IconButton(onClick = { onDeleteCampaign(camp.id) }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Xoá chiến dịch", tint = CoralDown)
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                steps.forEach { st ->
                                    val isDone = st.index.toString() in camp.done
                                    val isToday = st.date == today
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (isDone) EmeraldUp.copy(alpha = 0.2f) else BgObsidian)
                                            .border(
                                                1.dp,
                                                when {
                                                    isDone -> EmeraldUp
                                                    isToday -> SkyAccent
                                                    else -> LineBorder
                                                },
                                                RoundedCornerShape(8.dp),
                                            )
                                            .clickable { onToggleCampaignStep(camp, st.index) }
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                    ) {
                                        Text(
                                            text = "#${st.index + 1} ${DateUtils.fmtCompact(st.amount.toDouble())}",
                                            fontFamily = JetBrainsMono,
                                            color = if (isDone) EmeraldUp else MaterialTheme.colorScheme.onSurface,
                                            style = MaterialTheme.typography.labelSmall,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddGoal) {
        AddGoalDialog(
            onDismiss = { showAddGoal = false },
            onSave = { g -> onSaveGoal(g, true); showAddGoal = false },
        )
    }
    contribTarget?.let { g ->
        ContributeGoalDialog(
            goal = g,
            onDismiss = { contribTarget = null },
            onConfirm = { amt, note -> onContributeGoal(g, amt, note); contribTarget = null },
        )
    }
    if (showAddCamp) {
        AddCampaignDialog(
            onDismiss = { showAddCamp = false },
            onSave = { c -> onSaveCampaign(c, true); showAddCamp = false },
        )
    }
}

@Composable
private fun AddGoalDialog(onDismiss: () -> Unit, onSave: (SavingsGoal) -> Unit) {
    var name by remember { mutableStateOf("") }
    var targetText by remember { mutableStateOf("") }
    var savedText by remember { mutableStateOf("0") }
    var goalType by remember { mutableStateOf("emergency") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tạo mục tiêu tài chính") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Tên mục tiêu") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("emergency" to "Dự phòng", "travel" to "Du lịch", "purchase" to "Mua sắm").forEach { (k, label) ->
                        FilterChip(selected = goalType == k, onClick = { goalType = k }, label = { Text(label) })
                    }
                }
                OutlinedTextField(
                    value = targetText,
                    onValueChange = { targetText = it.filter { c -> c.isDigit() } },
                    label = { Text("Số tiền mục tiêu (VND)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = savedText,
                    onValueChange = { savedText = it.filter { c -> c.isDigit() } },
                    label = { Text("Đã có sẵn (VND)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val target = targetText.toLongOrNull() ?: 0L
                    if (name.isNotBlank() && target > 0L) {
                        onSave(
                            SavingsGoal(
                                id = IdGen.newId("goal"),
                                name = name.trim(),
                                goalType = goalType,
                                target = target,
                                saved = savedText.toLongOrNull() ?: 0L,
                            )
                        )
                    }
                }
            ) { Text("Tạo") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Huỷ") } },
    )
}

@Composable
private fun ContributeGoalDialog(goal: SavingsGoal, onDismiss: () -> Unit, onConfirm: (Long, String) -> Unit) {
    var amtText by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("Góp quỹ") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Góp vào ${goal.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = amtText,
                    onValueChange = { amtText = it.filter { c -> c.isDigit() } },
                    label = { Text("Số tiền góp (VND)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Ghi chú") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(onClick = { amtText.toLongOrNull()?.takeIf { it > 0L }?.let { onConfirm(it, note) } }) { Text("Góp") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Huỷ") } },
    )
}

@Composable
private fun AddCampaignDialog(onDismiss: () -> Unit, onSave: (Campaign) -> Unit) {
    var name by remember { mutableStateOf("Thử thách 30 ngày") }
    var campType by remember { mutableStateOf("goal") }
    var targetText by remember { mutableStateOf("3000000") }
    var unitText by remember { mutableStateOf("20000") }
    var daysText by remember { mutableStateOf("30") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tạo chiến dịch tiết kiệm") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = campType == "goal", onClick = { campType = "goal" }, label = { Text("Chia đều ngày") })
                    FilterChip(selected = campType == "ladder", onClick = { campType = "ladder"; daysText = "12" }, label = { Text("Leo thang tuần") })
                }
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Tên chiến dịch") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (campType == "goal") {
                    OutlinedTextField(value = targetText, onValueChange = { targetText = it.filter { c -> c.isDigit() } }, label = { Text("Mục tiêu (VND)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                } else {
                    OutlinedTextField(value = unitText, onValueChange = { unitText = it.filter { c -> c.isDigit() } }, label = { Text("Bước tăng mỗi tuần") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                OutlinedTextField(value = daysText, onValueChange = { daysText = it.filter { c -> c.isDigit() } }, label = { Text(if (campType == "goal") "Số ngày" else "Số tuần") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val days = (daysText.toLongOrNull() ?: 30L).coerceIn(1L, 3660L)
                    onSave(
                        Campaign(
                            id = IdGen.newId("camp"),
                            name = name.ifBlank { "Chiến dịch" },
                            campType = campType,
                            target = if (campType == "goal") targetText.toLongOrNull() ?: 1_000_000L else 0L,
                            unit = if (campType == "ladder") unitText.toLongOrNull() ?: 20_000L else 0L,
                            days = days,
                            start = DateUtils.today(),
                        )
                    )
                }
            ) { Text("Tạo") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Huỷ") } },
    )
}
