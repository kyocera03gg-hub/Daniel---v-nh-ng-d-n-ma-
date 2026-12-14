package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.IdGen
import com.example.data.model.LedgerSnapshot
import com.example.data.model.TransactionItem
import com.example.domain.DateUtils
import com.example.ui.LedgerUiControls
import com.example.ui.components.FintechCard
import com.example.ui.theme.BgObsidian
import com.example.ui.theme.CoralDown
import com.example.ui.theme.EmeraldUp
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LineBorder
import com.example.ui.theme.PanelInput
import com.example.ui.theme.SkyAccent
import com.example.ui.theme.TextMuted
import com.example.ui.theme.VioletAccent

@Composable
fun TransactionsScreen(
    snap: LedgerSnapshot,
    controls: LedgerUiControls,
    onSetFilter: (String, Boolean) -> Unit,
    onAddTransaction: (TransactionItem) -> Unit,
    onAddSplitBill: (TransactionItem, List<Pair<String, Long>>) -> Unit,
    onUpdateTransaction: (TransactionItem) -> Unit,
    onDeleteTransactions: (List<String>) -> Unit,
) {
    var search by remember { mutableStateOf("") }
    var typeFilter by remember { mutableStateOf("all") }
    var selectedIds by remember { mutableStateOf(setOf<String>()) }
    var editingTx by remember { mutableStateOf<TransactionItem?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var showSplitDialog by remember { mutableStateOf(false) }

    val filtered = remember(snap.transactions, controls.txMonth, controls.txAllMonths, search, typeFilter) {
        val normSearch = DateUtils.normalizeVi(search.trim())
        snap.transactions.filter { t ->
            val monthOk = controls.txAllMonths || t.date.startsWith(controls.txMonth)
            val typeOk = typeFilter == "all" || t.type == typeFilter
            val searchOk = normSearch.isEmpty() ||
                DateUtils.normalizeVi(t.note).contains(normSearch) ||
                DateUtils.normalizeVi(t.cat).contains(normSearch)
            monthOk && typeOk && searchOk
        }
    }
    val incSum = remember(filtered) { filtered.filter { it.type == "income" }.sumOf { it.amount } }
    val expSum = remember(filtered) { filtered.filter { it.type == "expense" }.sumOf { it.amount } }
    val catMap = remember(snap.categories) { snap.categories.associateBy { it.id } }
    val walMap = remember(snap.wallets) { snap.wallets.associateBy { it.id } }

    Column(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { showAddDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldUp, contentColor = BgObsidian),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("add_tx_button"),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Thêm giao dịch", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = { showSplitDialog = true },
                        modifier = Modifier.height(48.dp).testTag("split_bill_button"),
                    ) {
                        Icon(Icons.Rounded.Groups, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Chia bill")
                    }
                }
            }

            item {
                FintechCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    val prev = DateUtils.shiftPeriod(com.example.domain.PeriodType.MONTH, "${controls.txMonth}-01", -1).take(7)
                                    onSetFilter(prev, false)
                                },
                                enabled = !controls.txAllMonths,
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Tháng trước")
                            }
                            Text(
                                text = if (controls.txAllMonths) "Tất cả các tháng" else "Tháng ${controls.txMonth}",
                                style = MaterialTheme.typography.titleMedium,
                            )
                            IconButton(
                                onClick = {
                                    val next = DateUtils.shiftPeriod(com.example.domain.PeriodType.MONTH, "${controls.txMonth}-01", 1).take(7)
                                    onSetFilter(next, false)
                                },
                                enabled = !controls.txAllMonths,
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Tháng sau")
                            }
                        }
                        FilterChip(
                            selected = controls.txAllMonths,
                            onClick = { onSetFilter(controls.txMonth, !controls.txAllMonths) },
                            label = { Text("Tất cả") },
                        )
                    }

                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        label = { Text("Tìm ghi chú hoặc danh mục...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp).testTag("tx_search_input"),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf("all" to "Tất cả", "expense" to "Chi", "income" to "Thu", "transfer" to "Chuyển ví").forEach { (k, label) ->
                            FilterChip(selected = typeFilter == k, onClick = { typeFilter = k }, label = { Text(label) })
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${filtered.size} giao dịch", style = MaterialTheme.typography.labelMedium, color = TextMuted)
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("+${DateUtils.fmtCompact(incSum.toDouble())}", fontFamily = JetBrainsMono, color = EmeraldUp, fontWeight = FontWeight.Bold)
                            Text("−${DateUtils.fmtCompact(expSum.toDouble())}", fontFamily = JetBrainsMono, color = CoralDown, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            if (selectedIds.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(CoralDown.copy(alpha = 0.14f))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Đã chọn ${selectedIds.size} giao dịch", style = MaterialTheme.typography.bodyMedium)
                        Row {
                            TextButton(onClick = { selectedIds = emptySet() }) { Text("Bỏ chọn") }
                            TextButton(
                                onClick = {
                                    onDeleteTransactions(selectedIds.toList())
                                    selectedIds = emptySet()
                                }
                            ) {
                                Text("Xoá đã chọn", color = CoralDown, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            if (filtered.isEmpty()) {
                item {
                    FintechCard {
                        Text("Không có giao dịch nào khớp bộ lọc.", color = TextMuted)
                    }
                }
            } else {
                items(filtered, key = { it.id }) { tx ->
                    val cat = catMap[tx.cat]
                    val col = when (tx.type) {
                        "income" -> EmeraldUp
                        "transfer" -> VioletAccent
                        else -> CoralDown
                    }
                    val sign = when (tx.type) {
                        "income" -> "+"
                        "transfer" -> "⇄ "
                        else -> "−"
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surface)
                            .border(1.dp, LineBorder, RoundedCornerShape(14.dp))
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = tx.id in selectedIds,
                            onCheckedChange = { checked ->
                                selectedIds = if (checked) selectedIds + tx.id else selectedIds - tx.id
                            },
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(tx.note.ifBlank { cat?.name ?: "Giao dịch" }, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Box(
                                    modifier = Modifier.size(8.dp).clip(RoundedCornerShape(3.dp))
                                        .background(Color(DateUtils.parseHexColor(cat?.color ?: "#64748b")))
                                )
                                val walTxt = if (tx.type == "transfer") {
                                    "${walMap[tx.wallet]?.name ?: tx.wallet} → ${walMap[tx.toWallet]?.name ?: (tx.toWallet ?: "")}"
                                } else {
                                    walMap[tx.wallet]?.name ?: tx.wallet
                                }
                                Text("${DateUtils.dmy(tx.date)} · ${cat?.name ?: tx.cat} · $walTxt", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                            }
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("$sign${DateUtils.fmtVnd(tx.amount)}", fontFamily = JetBrainsMono, color = col, fontWeight = FontWeight.Bold)
                            Row {
                                IconButton(onClick = { editingTx = tx }) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "Sửa giao dịch", tint = SkyAccent, modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { onDeleteTransactions(listOf(tx.id)) }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Xoá giao dịch", tint = CoralDown, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog || editingTx != null) {
        TransactionEditorDialog(
            initial = editingTx,
            snap = snap,
            onDismiss = { showAddDialog = false; editingTx = null },
            onSave = { tx ->
                if (editingTx == null) onAddTransaction(tx) else onUpdateTransaction(tx)
                showAddDialog = false
                editingTx = null
            },
        )
    }

    if (showSplitDialog) {
        SplitBillDialog(
            snap = snap,
            onDismiss = { showSplitDialog = false },
            onConfirm = { tx, debtors ->
                onAddSplitBill(tx, debtors)
                showSplitDialog = false
            },
        )
    }
}

@Composable
private fun TransactionEditorDialog(
    initial: TransactionItem?,
    snap: LedgerSnapshot,
    onDismiss: () -> Unit,
    onSave: (TransactionItem) -> Unit,
) {
    var type by remember { mutableStateOf(initial?.type ?: "expense") }
    var amtText by remember { mutableStateOf(initial?.amount?.toString() ?: "") }
    var date by remember { mutableStateOf(initial?.date ?: DateUtils.today()) }
    var walletId by remember { mutableStateOf(initial?.wallet ?: snap.wallets.firstOrNull()?.id ?: "w1") }
    var toWalletId by remember { mutableStateOf(initial?.toWallet ?: snap.wallets.lastOrNull()?.id ?: "w2") }
    var catId by remember { mutableStateOf(initial?.cat ?: "an") }
    var note by remember { mutableStateOf(initial?.note ?: "") }
    var catExpanded by remember { mutableStateOf(false) }
    var walExpanded by remember { mutableStateOf(false) }
    var toWalExpanded by remember { mutableStateOf(false) }

    val cats = snap.categories.filter { it.type == if (type == "income") "income" else "expense" }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Ghi giao dịch mới" else "Sửa giao dịch") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("expense" to "Chi", "income" to "Thu", "transfer" to "Chuyển ví").forEach { (k, label) ->
                        FilterChip(
                            selected = type == k,
                            onClick = {
                                type = k
                                catId = if (k == "income") "luong" else if (k == "transfer") "khac" else "an"
                            },
                            label = { Text(label) },
                        )
                    }
                }
                OutlinedTextField(
                    value = amtText,
                    onValueChange = { amtText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Số tiền (VND)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = date,
                    onValueChange = { date = it },
                    label = { Text("Ngày (YYYY-MM-DD)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Ghi chú") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Box {
                    OutlinedButton(onClick = { walExpanded = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("Từ ví: ${snap.wallets.firstOrNull { it.id == walletId }?.name ?: walletId}")
                    }
                    DropdownMenu(expanded = walExpanded, onDismissRequest = { walExpanded = false }) {
                        snap.wallets.forEach { w ->
                            DropdownMenuItem(text = { Text(w.name) }, onClick = { walletId = w.id; walExpanded = false })
                        }
                    }
                }
                if (type == "transfer") {
                    Box {
                        OutlinedButton(onClick = { toWalExpanded = true }, modifier = Modifier.fillMaxWidth()) {
                            Text("Đến ví: ${snap.wallets.firstOrNull { it.id == toWalletId }?.name ?: toWalletId}")
                        }
                        DropdownMenu(expanded = toWalExpanded, onDismissRequest = { toWalExpanded = false }) {
                            snap.wallets.forEach { w ->
                                DropdownMenuItem(text = { Text(w.name) }, onClick = { toWalletId = w.id; toWalExpanded = false })
                            }
                        }
                    }
                } else {
                    Box {
                        OutlinedButton(onClick = { catExpanded = true }, modifier = Modifier.fillMaxWidth()) {
                            Text("Danh mục: ${cats.firstOrNull { it.id == catId }?.name ?: catId}")
                        }
                        DropdownMenu(expanded = catExpanded, onDismissRequest = { catExpanded = false }) {
                            cats.forEach { c ->
                                DropdownMenuItem(text = { Text(c.name) }, onClick = { catId = c.id; catExpanded = false })
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amt = amtText.toLongOrNull() ?: 0L
                    if (amt > 0L && DateUtils.isDate(date)) {
                        onSave(
                            TransactionItem(
                                id = initial?.id ?: IdGen.newId("tx"),
                                userId = initial?.userId ?: "",
                                type = type,
                                amount = amt,
                                date = date,
                                wallet = walletId,
                                toWallet = if (type == "transfer") toWalletId else null,
                                cat = if (type == "transfer") "khac" else catId,
                                note = note.ifBlank { if (type == "transfer") "Chuyển ví" else "Giao dịch" },
                                conf = 1.0,
                                why = listOf("nhập tay"),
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
private fun SplitBillDialog(
    snap: LedgerSnapshot,
    onDismiss: () -> Unit,
    onConfirm: (TransactionItem, List<Pair<String, Long>>) -> Unit,
) {
    var totalAmtText by remember { mutableStateOf("") }
    var peopleCountText by remember { mutableStateOf("2") }
    var namesText by remember { mutableStateOf("Minh") }
    var note by remember { mutableStateOf("Ăn chung nhóm") }
    var walletId by remember { mutableStateOf(snap.wallets.firstOrNull()?.id ?: "w1") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Chia tiền nhóm → Tự tạo Sổ nợ") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = totalAmtText,
                    onValueChange = { totalAmtText = it.filter { c -> c.isDigit() } },
                    label = { Text("Tổng hóa đơn bạn trả (VND)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = peopleCountText,
                    onValueChange = { peopleCountText = it.filter { c -> c.isDigit() } },
                    label = { Text("Tổng số người chia (gồm bạn)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = namesText,
                    onValueChange = { namesText = it },
                    label = { Text("Tên bạn bè nợ bạn (cách nhau dấu phẩy)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Nội dung") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val total = totalAmtText.toLongOrNull() ?: 0L
                    val people = (peopleCountText.toIntOrNull() ?: 2).coerceAtLeast(2)
                    val names = namesText.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                    if (total > 0L && names.isNotEmpty()) {
                        val share = total / people
                        val tx = TransactionItem(
                            id = IdGen.newId("tx"),
                            type = "expense",
                            amount = total,
                            date = DateUtils.today(),
                            wallet = walletId,
                            cat = "an",
                            note = "$note (chia $people người)",
                            conf = 1.0,
                            why = listOf("chia nhóm"),
                        )
                        onConfirm(tx, names.map { it to share })
                    }
                }
            ) { Text("Ghi & Tạo nợ") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Huỷ") } },
    )
}
