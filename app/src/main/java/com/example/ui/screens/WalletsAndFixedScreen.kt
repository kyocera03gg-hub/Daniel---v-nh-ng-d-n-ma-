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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.IdGen
import com.example.data.model.DefaultSeeds
import com.example.data.model.LedgerSnapshot
import com.example.data.model.RecurringItem
import com.example.data.model.TransactionItem
import com.example.data.model.Wallet
import com.example.domain.DateUtils
import com.example.domain.FinanceAnalytics
import com.example.ui.components.FintechCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.AmberGold
import com.example.ui.theme.BgObsidian
import com.example.ui.theme.CoralDown
import com.example.ui.theme.EmeraldUp
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LineBorder
import com.example.ui.theme.PanelElevated
import com.example.ui.theme.PanelInput
import com.example.ui.theme.SkyAccent
import com.example.ui.theme.TextMuted
import com.example.ui.theme.VioletAccent
import kotlin.math.max

@Composable
fun WalletsAndFixedScreen(
    snap: LedgerSnapshot,
    onSaveWallet: (Wallet, Boolean) -> Unit,
    onDeleteWallet: (String) -> Unit,
    onReconcileWallet: (String, Long) -> Unit,
    onPayCreditCard: (TransactionItem) -> Unit,
    onSaveRecurring: (RecurringItem, Boolean) -> Unit,
    onDeleteRecurring: (String) -> Unit,
) {
    var editingWallet by remember { mutableStateOf<Wallet?>(null) }
    var showAddWallet by remember { mutableStateOf(false) }
    var reconWallet by remember { mutableStateOf<Wallet?>(null) }
    var payCardWallet by remember { mutableStateOf<Wallet?>(null) }
    var showAddRecurring by remember { mutableStateOf(false) }

    val totalBal = remember(snap) { FinanceAnalytics.totalBalance(snap) }
    val lockedDep = remember(snap) { FinanceAnalytics.lockedDeposit(snap) }
    val creditOwe = remember(snap) {
        snap.wallets.filter { it.kind == "credit" }.sumOf { max(0L, -FinanceAnalytics.walletBalance(snap, it.id)) }
    }
    val fixedExp = remember(snap) { snap.recurring.filter { it.type == "expense" }.sumOf { it.amt } }
    val fixedInc = remember(snap) { snap.recurring.filter { it.type == "income" }.sumOf { it.amt } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            FintechCard {
                SectionHeader("Tổng hợp tài khoản & Thẻ")
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MiniStatBox("Khả dụng", DateUtils.fmtCompact((totalBal - lockedDep).toDouble()), EmeraldUp, Modifier.weight(1f))
                    MiniStatBox("Tiền gửi khóa", DateUtils.fmtCompact(lockedDep), AmberGold, Modifier.weight(1f))
                    MiniStatBox("Dư nợ thẻ", DateUtils.fmtCompact(creditOwe.toDouble()), CoralDown, Modifier.weight(1f))
                }
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = { showAddWallet = true },
                    colors = ButtonDefaults.buttonColors(containerColor = SkyAccent, contentColor = BgObsidian),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("add_wallet_button"),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Thêm ví / thẻ / sổ tiết kiệm", fontWeight = FontWeight.Bold)
                }
            }
        }

        items(snap.wallets, key = { it.id }) { w ->
            val bal = FinanceAnalytics.walletBalance(snap, w.id)
            val accent = when (w.kind) {
                "bank" -> SkyAccent
                "credit" -> VioletAccent
                "deposit" -> AmberGold
                else -> EmeraldUp
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(PanelElevated)
                    .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        StatusPill(DefaultSeeds.kindLabels[w.kind] ?: w.kind, accent)
                        Spacer(Modifier.height(6.dp))
                        Text(w.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        if (!w.bank.isNullOrBlank()) {
                            Text("${w.bank} ${if (!w.tail.isNullOrBlank()) "•••• ${w.tail}" else ""}", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                        }
                    }
                    Text(
                        text = DateUtils.fmtVnd(bal),
                        fontFamily = JetBrainsMono,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleLarge,
                        color = if (bal >= 0) accent else CoralDown,
                    )
                }

                if (w.kind == "credit" && (w.limit ?: 0L) > 0L) {
                    val owe = max(0L, -bal)
                    val ratio = (owe.toFloat() / (w.limit ?: 1L).toFloat()).coerceIn(0f, 1f)
                    LinearProgressIndicator(
                        progress = { ratio },
                        color = if (ratio > 0.8f) CoralDown else VioletAccent,
                        trackColor = PanelInput,
                        modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(99.dp)),
                    )
                    Text(
                        "Đã dùng ${DateUtils.fmtCompact(owe.toDouble())} / Hạn mức ${DateUtils.fmtCompact((w.limit ?: 0L).toDouble())}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted,
                    )
                }

                if (w.kind == "deposit") {
                    val interest = FinanceAnalytics.depositInterest(w)
                    Text(
                        "Lãi suất ${w.rate ?: 0.0}%/năm · Đáo hạn ${DateUtils.dmy(w.mature ?: "")} · Lãi dự kiến ${DateUtils.fmtVnd(interest)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted,
                    )
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (w.kind == "cash" || w.kind == "bank") {
                        OutlinedButton(onClick = { reconWallet = w }) { Text("Đối soát") }
                    }
                    if (w.kind == "credit") {
                        OutlinedButton(onClick = { payCardWallet = w }) { Text("Thanh toán thẻ") }
                    }
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = { editingWallet = w }) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Sửa ví", tint = SkyAccent)
                    }
                    if (snap.wallets.size > 1) {
                        IconButton(onClick = { onDeleteWallet(w.id) }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Xoá ví", tint = CoralDown)
                        }
                    }
                }
            }
        }

        item {
            FintechCard {
                SectionHeader(
                    title = "Chi & Thu cố định hàng tháng",
                    trailing = {
                        TextButton(onClick = { showAddRecurring = true }, modifier = Modifier.testTag("add_recurring_button")) {
                            Text("+ Thêm lịch")
                        }
                    },
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MiniStatBox("Chi cố định/tháng", DateUtils.fmtVnd(fixedExp), CoralDown, Modifier.weight(1f))
                    MiniStatBox("Thu cố định/tháng", DateUtils.fmtVnd(fixedInc), EmeraldUp, Modifier.weight(1f))
                }
                Spacer(Modifier.height(10.dp))
                if (snap.recurring.isEmpty()) {
                    Text("Chưa có lịch định kỳ (tiền nhà, internet, lương cố định...).", style = MaterialTheme.typography.bodyMedium, color = TextMuted)
                } else {
                    snap.recurring.forEach { r ->
                        val col = if (r.type == "income") EmeraldUp else CoralDown
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(PanelInput)
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(r.note, fontWeight = FontWeight.SemiBold)
                                Text("Ngày ${r.day} hàng tháng · Kế tiếp ${DateUtils.dmy(r.next)}", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                            }
                            Text(DateUtils.fmtVnd(r.amt), fontFamily = JetBrainsMono, color = col, fontWeight = FontWeight.Bold)
                            IconButton(onClick = { onDeleteRecurring(r.id) }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Xoá lịch định kỳ", tint = CoralDown)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddWallet || editingWallet != null) {
        WalletEditorDialog(
            initial = editingWallet,
            onDismiss = { showAddWallet = false; editingWallet = null },
            onSave = { w ->
                onSaveWallet(w, editingWallet == null)
                showAddWallet = false
                editingWallet = null
            },
        )
    }

    reconWallet?.let { w ->
        ReconcileWalletDialog(
            wallet = w,
            currentBal = FinanceAnalytics.walletBalance(snap, w.id),
            onDismiss = { reconWallet = null },
            onConfirm = { actual ->
                onReconcileWallet(w.id, actual)
                reconWallet = null
            },
        )
    }

    payCardWallet?.let { card ->
        PayCardDialog(
            card = card,
            wallets = snap.wallets.filter { it.id != card.id },
            owe = max(0L, -FinanceAnalytics.walletBalance(snap, card.id)),
            onDismiss = { payCardWallet = null },
            onConfirm = { fromId, amt ->
                onPayCreditCard(
                    TransactionItem(
                        id = IdGen.newId("pay"),
                        type = "transfer",
                        amount = amt,
                        date = DateUtils.today(),
                        wallet = fromId,
                        toWallet = card.id,
                        cat = "khac",
                        note = "Thanh toán thẻ ${card.name}",
                        conf = 1.0,
                        why = listOf("trả thẻ"),
                    )
                )
                payCardWallet = null
            },
        )
    }

    if (showAddRecurring) {
        AddRecurringDialog(
            snap = snap,
            onDismiss = { showAddRecurring = false },
            onSave = { r ->
                onSaveRecurring(r, true)
                showAddRecurring = false
            },
        )
    }
}

@Composable
private fun MiniStatBox(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(PanelInput)
            .border(1.dp, LineBorder, RoundedCornerShape(12.dp))
            .padding(10.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = TextMuted)
        Spacer(Modifier.height(4.dp))
        Text(value, fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold, color = color)
    }
}

@Composable
private fun WalletEditorDialog(initial: Wallet?, onDismiss: () -> Unit, onSave: (Wallet) -> Unit) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var kind by remember { mutableStateOf(initial?.kind ?: "bank") }
    var openText by remember { mutableStateOf((initial?.open ?: 0L).toString()) }
    var bank by remember { mutableStateOf(initial?.bank ?: "") }
    var tail by remember { mutableStateOf(initial?.tail ?: "") }
    var limitText by remember { mutableStateOf((initial?.limit ?: 20_000_000L).toString()) }
    var dueText by remember { mutableStateOf((initial?.due ?: 15L).toString()) }
    var rateText by remember { mutableStateOf((initial?.rate ?: 5.5).toString()) }
    var mature by remember { mutableStateOf(initial?.mature ?: DateUtils.addDays(DateUtils.today(), 90)) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Thêm ví / tài khoản" else "Sửa ${initial.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DefaultSeeds.kindLabels.forEach { (k, label) ->
                        FilterChip(selected = kind == k, onClick = { kind = k }, label = { Text(label) })
                    }
                }
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Tên ví / thẻ") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    value = openText,
                    onValueChange = { openText = it.filter { ch -> ch.isDigit() || ch == '-' } },
                    label = { Text("Số dư ban đầu (VND)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (kind == "bank" || kind == "credit") {
                    OutlinedTextField(value = bank, onValueChange = { bank = it }, label = { Text("Ngân hàng") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = tail, onValueChange = { tail = it.take(4) }, label = { Text("4 số cuối") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                if (kind == "credit") {
                    OutlinedTextField(value = limitText, onValueChange = { limitText = it.filter { c -> c.isDigit() } }, label = { Text("Hạn mức thẻ") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = dueText, onValueChange = { dueText = it.filter { c -> c.isDigit() } }, label = { Text("Ngày đến hạn (1..31)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                if (kind == "deposit") {
                    OutlinedTextField(value = rateText, onValueChange = { rateText = it }, label = { Text("Lãi suất %/năm") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = mature, onValueChange = { mature = it }, label = { Text("Ngày đáo hạn (YYYY-MM-DD)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isNotBlank()) {
                        onSave(
                            Wallet(
                                id = initial?.id ?: IdGen.newId("w"),
                                name = name.trim(),
                                kind = kind,
                                open = openText.toLongOrNull() ?: 0L,
                                bank = bank.takeIf { it.isNotBlank() },
                                tail = tail.takeIf { it.isNotBlank() },
                                limit = if (kind == "credit") limitText.toLongOrNull() ?: 0L else null,
                                due = if (kind == "credit") (dueText.toLongOrNull() ?: 15L).coerceIn(1L, 31L) else null,
                                rate = if (kind == "deposit") rateText.toDoubleOrNull() ?: 0.0 else null,
                                start = if (kind == "deposit") DateUtils.today() else null,
                                mature = if (kind == "deposit") mature else null,
                            )
                        )
                    }
                }
            ) { Text("Lưu") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Huỷ") } },
    )
}

@Composable
private fun ReconcileWalletDialog(wallet: Wallet, currentBal: Long, onDismiss: () -> Unit, onConfirm: (Long) -> Unit) {
    var actualText by remember { mutableStateOf(currentBal.toString()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Đối soát ${wallet.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Số dư trên sổ: ${DateUtils.fmtVnd(currentBal)}")
                OutlinedTextField(
                    value = actualText,
                    onValueChange = { actualText = it.filter { c -> c.isDigit() || c == '-' } },
                    label = { Text("Số dư thực tế hiện có (VND)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(onClick = { actualText.toLongOrNull()?.let(onConfirm) }) { Text("Cập nhật") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Huỷ") } },
    )
}

@Composable
private fun PayCardDialog(card: Wallet, wallets: List<Wallet>, owe: Long, onDismiss: () -> Unit, onConfirm: (String, Long) -> Unit) {
    var fromId by remember { mutableStateOf(wallets.firstOrNull()?.id ?: "w2") }
    var amtText by remember { mutableStateOf(owe.coerceAtLeast(100_000L).toString()) }
    var expanded by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Thanh toán thẻ ${card.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box {
                    OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("Từ nguồn: ${wallets.firstOrNull { it.id == fromId }?.name ?: fromId}")
                    }
                    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        wallets.forEach { w ->
                            DropdownMenuItem(text = { Text(w.name) }, onClick = { fromId = w.id; expanded = false })
                        }
                    }
                }
                OutlinedTextField(
                    value = amtText,
                    onValueChange = { amtText = it.filter { c -> c.isDigit() } },
                    label = { Text("Số tiền thanh toán") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(onClick = { amtText.toLongOrNull()?.takeIf { it > 0L }?.let { onConfirm(fromId, it) } }) { Text("Thanh toán") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Huỷ") } },
    )
}

@Composable
private fun AddRecurringDialog(snap: LedgerSnapshot, onDismiss: () -> Unit, onSave: (RecurringItem) -> Unit) {
    var type by remember { mutableStateOf("expense") }
    var note by remember { mutableStateOf("Tiền nhà & internet") }
    var amtText by remember { mutableStateOf("") }
    var dayText by remember { mutableStateOf("5") }
    var walId by remember { mutableStateOf(snap.wallets.firstOrNull()?.id ?: "w2") }
    var catId by remember { mutableStateOf("nha") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Thêm lịch định kỳ hàng tháng") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = type == "expense", onClick = { type = "expense"; catId = "nha" }, label = { Text("Chi cố định") })
                    FilterChip(selected = type == "income", onClick = { type = "income"; catId = "luong" }, label = { Text("Thu cố định") })
                }
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Nội dung") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    value = amtText,
                    onValueChange = { amtText = it.filter { c -> c.isDigit() } },
                    label = { Text("Số tiền (VND)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = dayText,
                    onValueChange = { dayText = it.filter { c -> c.isDigit() } },
                    label = { Text("Ngày trong tháng (1..31)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amt = amtText.toLongOrNull() ?: 0L
                    val day = (dayText.toIntOrNull() ?: 1).coerceIn(1, 31)
                    if (amt > 0L && note.isNotBlank()) {
                        onSave(
                            RecurringItem(
                                id = IdGen.newId("rec"),
                                type = type,
                                amt = amt,
                                cat = catId,
                                wal = walId,
                                day = day.toLong(),
                                note = note.trim(),
                                next = DateUtils.nextDueDate(day),
                            )
                        )
                    }
                }
            ) { Text("Lưu lịch") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Huỷ") } },
    )
}
