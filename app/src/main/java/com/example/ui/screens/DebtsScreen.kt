package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.IdGen
import com.example.data.model.DebtItem
import com.example.data.model.LedgerSnapshot
import com.example.domain.DateUtils
import com.example.ui.components.FintechCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.BgObsidian
import com.example.ui.theme.CoralDown
import com.example.ui.theme.EmeraldUp
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LineBorder
import com.example.ui.theme.PanelInput
import com.example.ui.theme.TextMuted

@Composable
fun DebtsScreen(
    snap: LedgerSnapshot,
    onSaveDebt: (DebtItem, Boolean) -> Unit,
    onDeleteDebt: (String) -> Unit,
) {
    var showAdd by remember { mutableStateOf(false) }
    val today = DateUtils.today()
    val openLend = remember(snap.debts) { snap.debts.filter { it.dir == "lend" && !it.paid }.sumOf { it.amt } }
    val openBorrow = remember(snap.debts) { snap.debts.filter { it.dir == "borrow" && !it.paid }.sumOf { it.amt } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            FintechCard {
                SectionHeader("Sổ nợ (Cho vay & Đi vay)")
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(
                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(PanelInput).border(1.dp, EmeraldUp.copy(alpha = 0.4f), RoundedCornerShape(12.dp)).padding(12.dp)
                    ) {
                        Text("Cần thu (Cho vay)", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                        Text(DateUtils.fmtVnd(openLend), fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold, color = EmeraldUp)
                    }
                    Column(
                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(PanelInput).border(1.dp, CoralDown.copy(alpha = 0.4f), RoundedCornerShape(12.dp)).padding(12.dp)
                    ) {
                        Text("Cần trả (Đi vay)", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                        Text(DateUtils.fmtVnd(openBorrow), fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold, color = CoralDown)
                    }
                }
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = { showAdd = true },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldUp, contentColor = BgObsidian),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("add_debt_button"),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Ghi khoản nợ mới", fontWeight = FontWeight.Bold)
                }
            }
        }

        if (snap.debts.isEmpty()) {
            item { FintechCard { Text("Chưa có khoản vay/nợ nào.", color = TextMuted) } }
        } else {
            items(snap.debts.sortedBy { it.paid }, key = { it.id }) { d ->
                val col = if (d.dir == "lend") EmeraldUp else CoralDown
                val overdue = !d.paid && !d.due.isNullOrBlank() && d.due < today
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(if (d.paid) 0.55f else 1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, LineBorder, RoundedCornerShape(14.dp))
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            StatusPill(if (d.dir == "lend") "Cho vay" else "Đi vay", col)
                            if (d.paid) StatusPill("Đã tất toán", EmeraldUp)
                            if (overdue) StatusPill("Quá hạn", CoralDown)
                        }
                        Text(d.name, fontWeight = FontWeight.Bold)
                        if (!d.due.isNullOrBlank() || !d.note.isNullOrBlank()) {
                            Text(
                                listOfNotNull(d.due?.let { "Hẹn ${DateUtils.dmy(it)}" }, d.note).joinToString(" · "),
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted,
                            )
                        }
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(DateUtils.fmtVnd(d.amt), fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold, color = col)
                        Row {
                            OutlinedButton(onClick = { onSaveDebt(d.copy(paid = !d.paid), false) }) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text(if (d.paid) "Mở lại" else "Đã xong")
                            }
                            IconButton(onClick = { onDeleteDebt(d.id) }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Xoá khoản nợ", tint = CoralDown)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAdd) {
        AddDebtDialog(
            onDismiss = { showAdd = false },
            onSave = { d -> onSaveDebt(d, true); showAdd = false },
        )
    }
}

@Composable
private fun AddDebtDialog(onDismiss: () -> Unit, onSave: (DebtItem) -> Unit) {
    var dir by remember { mutableStateOf("lend") }
    var name by remember { mutableStateOf("") }
    var amtText by remember { mutableStateOf("") }
    var due by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Thêm khoản vay / nợ") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = dir == "lend", onClick = { dir = "lend" }, label = { Text("Cho vay (cần thu)") })
                    FilterChip(selected = dir == "borrow", onClick = { dir = "borrow" }, label = { Text("Đi vay (cần trả)") })
                }
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Tên người liên quan") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    value = amtText,
                    onValueChange = { amtText = it.filter { c -> c.isDigit() } },
                    label = { Text("Số tiền (VND)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(value = due, onValueChange = { due = it }, label = { Text("Ngày hẹn (YYYY-MM-DD, tùy chọn)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Ghi chú") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amt = amtText.toLongOrNull() ?: 0L
                    if (name.isNotBlank() && amt > 0L) {
                        onSave(
                            DebtItem(
                                id = IdGen.newId("debt"),
                                dir = dir,
                                name = name.trim(),
                                amt = amt,
                                due = due.takeIf { DateUtils.isDate(it) },
                                note = note.takeIf { it.isNotBlank() },
                                paid = false,
                            )
                        )
                    }
                }
            ) { Text("Lưu") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Huỷ") } },
    )
}
