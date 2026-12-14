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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.LedgerSnapshot
import com.example.domain.DateUtils
import com.example.domain.DraftTransaction
import com.example.ui.LedgerUiControls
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

@Composable
fun QuickChatScreen(
    snap: LedgerSnapshot,
    controls: LedgerUiControls,
    onSubmitChat: (String) -> Unit,
    onUndoLast: () -> Unit,
    onUpdateDraft: (DraftTransaction) -> Unit,
    onRemoveDraft: (String) -> Unit,
    onClearDrafts: () -> Unit,
    onCommitDrafts: () -> Unit,
) {
    var inputText by remember { mutableStateOf("") }
    val quickSamples = listOf(
        "ăn phở 45k",
        "cà phê 35k ck",
        "đổ xăng 70k hôm qua",
        "lương 15tr ck",
        "Số dư",
        "Tổng kết",
        "So sánh",
    )

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        if (controls.lastUndoTxIds.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(SkyAccent.copy(alpha = 0.12f))
                    .border(1.dp, SkyAccent.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("Đã ghi ${controls.lastUndoTxIds.size} giao dịch vừa rồi", style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = onUndoLast, modifier = Modifier.testTag("undo_last_tx_button")) {
                    Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Hoàn tác")
                }
            }
            Spacer(Modifier.height(10.dp))
        }

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(controls.chatMessages, key = { it.id }) { msg ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (msg.isUser) Arrangement.End else Arrangement.Start,
                ) {
                    Box(
                        modifier = Modifier
                            .widthIn(max = 340.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (msg.isUser) SkyAccent.copy(alpha = 0.22f) else PanelElevated)
                            .border(1.dp, if (msg.isUser) SkyAccent.copy(alpha = 0.5f) else LineBorder, RoundedCornerShape(16.dp))
                            .padding(12.dp),
                    ) {
                        Column {
                            Text(msg.text, style = MaterialTheme.typography.bodyLarge)
                            msg.recorded.forEach { t ->
                                Spacer(Modifier.height(6.dp))
                                val col = if (t.type == "income") EmeraldUp else CoralDown
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(PanelInput)
                                        .padding(8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text("${DateUtils.dmy(t.date)} · ${t.note}", style = MaterialTheme.typography.bodyMedium)
                                    Text(DateUtils.fmtVnd(t.amount), fontFamily = JetBrainsMono, color = col, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            if (controls.drafts.isNotEmpty() || controls.parseErrors.isNotEmpty()) {
                item {
                    FintechCard(borderColor = AmberGold.copy(alpha = 0.45f)) {
                        SectionHeader(
                            title = "Bảng nháp trước khi ghi (${controls.drafts.size})",
                            trailing = {
                                TextButton(onClick = onClearDrafts) { Text("Xoá nháp", color = CoralDown) }
                            },
                        )
                        controls.parseErrors.forEach { err ->
                            Text(err, color = CoralDown, style = MaterialTheme.typography.bodyMedium)
                        }
                        Spacer(Modifier.height(6.dp))
                        controls.drafts.forEach { d ->
                            DraftItemEditor(
                                draft = d,
                                snap = snap,
                                onUpdate = onUpdateDraft,
                                onDelete = { onRemoveDraft(d.id) },
                            )
                            Spacer(Modifier.height(8.dp))
                        }
                        Button(
                            onClick = onCommitDrafts,
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldUp, contentColor = BgObsidian),
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("commit_drafts_button"),
                        ) {
                            Icon(Icons.Rounded.Check, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Ghi ${controls.drafts.count { it.selected }} dòng đã chọn vào sổ", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            quickSamples.forEach { sample ->
                AssistChip(
                    onClick = {
                        if (sample in setOf("Số dư", "Tổng kết", "So sánh")) onSubmitChat(sample)
                        else inputText = sample
                    },
                    label = { Text(sample) },
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                label = { Text("Nhắn giao dịch hoặc dán danh sách Excel...") },
                maxLines = 4,
                modifier = Modifier.weight(1f).testTag("quick_chat_input"),
            )
            Button(
                onClick = {
                    val msg = inputText
                    inputText = ""
                    onSubmitChat(msg)
                },
                colors = ButtonDefaults.buttonColors(containerColor = SkyAccent, contentColor = BgObsidian),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.height(54.dp).testTag("quick_chat_send"),
            ) {
                Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Gửi giao dịch")
            }
        }
    }
}

@Composable
private fun DraftItemEditor(
    draft: DraftTransaction,
    snap: LedgerSnapshot,
    onUpdate: (DraftTransaction) -> Unit,
    onDelete: () -> Unit,
) {
    var catMenu by remember { mutableStateOf(false) }
    var walMenu by remember { mutableStateOf(false) }
    var amtText by remember(draft.id, draft.amount) { mutableStateOf(draft.amount.toString()) }
    val cats = snap.categories.filter { it.type == draft.type }
    val catName = snap.categories.firstOrNull { it.id == draft.cat }?.name ?: draft.cat
    val walName = snap.wallets.firstOrNull { it.id == draft.wallet }?.name ?: draft.wallet

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(PanelInput)
            .border(1.dp, if (draft.needsCheck) AmberGold.copy(alpha = 0.5f) else LineBorder, RoundedCornerShape(12.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(
                checked = draft.selected,
                onCheckedChange = { onUpdate(draft.copy(selected = it)) },
            )
            Text(DateUtils.dmy(draft.date), style = MaterialTheme.typography.labelMedium, color = TextMuted)
            Spacer(Modifier.weight(1f))
            StatusPill(
                text = if (draft.type == "income") "Thu" else "Chi",
                color = if (draft.type == "income") EmeraldUp else CoralDown,
            )
            IconButton(onClick = onDelete) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Xoá dòng nháp", tint = CoralDown)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = draft.note,
                onValueChange = { onUpdate(draft.copy(note = it)) },
                label = { Text("Ghi chú") },
                singleLine = true,
                modifier = Modifier.weight(1.2f),
            )
            OutlinedTextField(
                value = amtText,
                onValueChange = {
                    amtText = it.filter { ch -> ch.isDigit() }
                    amtText.toLongOrNull()?.let { v -> onUpdate(draft.copy(amount = v)) }
                },
                label = { Text("Số tiền") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box {
                OutlinedButton(onClick = { catMenu = true }) { Text("Mục: $catName") }
                DropdownMenu(expanded = catMenu, onDismissRequest = { catMenu = false }) {
                    cats.forEach { c ->
                        DropdownMenuItem(
                            text = { Text(c.name) },
                            onClick = { onUpdate(draft.copy(cat = c.id)); catMenu = false },
                        )
                    }
                }
            }
            Box {
                OutlinedButton(onClick = { walMenu = true }) { Text("Ví: $walName") }
                DropdownMenu(expanded = walMenu, onDismissRequest = { walMenu = false }) {
                    snap.wallets.forEach { w ->
                        DropdownMenuItem(
                            text = { Text(w.name) },
                            onClick = { onUpdate(draft.copy(wallet = w.id)); walMenu = false },
                        )
                    }
                }
            }
        }
        if (draft.flags.isNotEmpty()) {
            Text("Lưu ý: ${draft.flags.joinToString(", ")}", style = MaterialTheme.typography.labelSmall, color = AmberGold)
        }
    }
}
