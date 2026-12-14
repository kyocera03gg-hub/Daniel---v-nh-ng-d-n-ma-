package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Laptop
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiFind
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.SyncInterchangeManager
import com.example.data.SyncPrefs
import com.example.data.WebCompanionBuilder
import com.example.data.model.Category
import com.example.data.model.IdGen
import com.example.data.model.LedgerSettings
import com.example.data.model.LedgerSnapshot
import com.example.ui.LedgerUiControls
import com.example.ui.components.FintechCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.BgObsidian
import com.example.ui.theme.EmeraldUp
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.PanelInput
import com.example.ui.theme.SkyAccent
import com.example.ui.theme.TextMuted
import com.example.ui.theme.VioletAccent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SyncAndSettingsScreen(
    snap: LedgerSnapshot,
    controls: LedgerUiControls,
    syncPrefs: SyncPrefs,
    onToggleLanServer: (Boolean) -> Unit,
    onRefreshLanUrls: () -> Unit,
    onSaveLanConfig: (String, String, Boolean) -> Unit,
    onRunLanSync: (String, String, String) -> Unit,
    onScanLan: () -> Unit,
    onImportRaw: (String) -> Unit,
    onUpdateSettings: (LedgerSettings) -> Unit,
    onSaveCategory: (Category, Boolean) -> Unit,
    onGenerateSample: () -> Unit,
    onSetDarkTheme: (Boolean) -> Unit,
    onShowToast: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var lanUrl by remember(syncPrefs.lanUrl) { mutableStateOf(syncPrefs.lanUrl) }
    var lanPin by remember(syncPrefs.lanPin) { mutableStateOf(syncPrefs.lanPin) }
    var lanAuto by remember(syncPrefs.lanAuto) { mutableStateOf(syncPrefs.lanAuto) }
    var pasteCode by remember { mutableStateOf("") }

    var limitText by remember(snap.settings.limit) { mutableStateOf(snap.settings.limit.toString()) }
    var goalText by remember(snap.settings.goal) { mutableStateOf(snap.settings.goal.toString()) }
    var salaryText by remember(snap.settings.salary) { mutableStateOf(snap.settings.salary.toString()) }
    var dayLimitText by remember(snap.settings.dayLimit) { mutableStateOf(snap.settings.dayLimit.toString()) }
    var showAddCat by remember { mutableStateOf(false) }

    val primaryPhoneLanUrl = controls.lanServerUrls.firstOrNull().orEmpty()

    val exportWebHtmlLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/html")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val html = withContext(Dispatchers.IO) {
                        WebCompanionBuilder.buildStandaloneHtml(context, primaryPhoneLanUrl)
                    }
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { it.write(html.toByteArray(Charsets.UTF_8)) }
                    }
                }.onSuccess {
                    onShowToast(
                        if (primaryPhoneLanUrl.isNotBlank()) {
                            "Đã xuất SoThuChi-Web.html (đã gắn sẵn địa chỉ $primaryPhoneLanUrl)"
                        } else {
                            "Đã xuất SoThuChi-Web.html — mở trực tiếp trên PC"
                        }
                    )
                }.onFailure { onShowToast("Lỗi xuất Web: ${it.message}") }
            }
        }
    }

    val exportPyLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/x-python")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val py = WebCompanionBuilder.buildLanServerScript()
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { it.write(py.toByteArray(Charsets.UTF_8)) }
                    }
                }.onSuccess { onShowToast("Đã lưu lan-sync-server.py") }
                    .onFailure { onShowToast("Lỗi lưu file: ${it.message}") }
            }
        }
    }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val json = SyncInterchangeManager.snapshotToWebJson(snap).toString(2)
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                    }
                }.onSuccess { onShowToast("Đã sao lưu JSON (${snap.transactions.size} GD)") }
                    .onFailure { onShowToast("Lỗi xuất JSON: ${it.message}") }
            }
        }
    }

    val importJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val raw = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                }
                if (!raw.isNullOrBlank()) onImportRaw(raw)
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            FintechCard(borderColor = if (controls.lanServerRunning) EmeraldUp.copy(alpha = 0.45f) else SkyAccent.copy(alpha = 0.35f)) {
                SectionHeader(
                    title = "1. Máy chủ đồng bộ trên điện thoại ↔ Web PC",
                    trailing = {
                        StatusPill(
                            text = if (controls.lanServerRunning) "Đang chạy" else "Đã tắt",
                            color = if (controls.lanServerRunning) EmeraldUp else TextMuted,
                        )
                    },
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(
                            Icons.Rounded.Wifi,
                            contentDescription = null,
                            tint = if (controls.lanServerRunning) EmeraldUp else TextMuted,
                        )
                        Text(
                            if (controls.lanServerRunning) "Phát đồng bộ cổng ${controls.lanServerPort}" else "Bật để Web PC kết nối trực tiếp",
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    Switch(
                        checked = controls.lanServerRunning,
                        onCheckedChange = onToggleLanServer,
                        modifier = Modifier.testTag("lan_server_switch"),
                    )
                }

                if (controls.lanServerRunning) {
                    Spacer(Modifier.height(6.dp))
                    if (controls.lanServerUrls.isEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(PanelInput).padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                "Chưa thấy IP Wi-Fi. Hãy kết nối cùng Wi-Fi với máy tính.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextMuted,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(onClick = onRefreshLanUrls) {
                                Icon(Icons.Rounded.Refresh, contentDescription = "Làm mới IP")
                            }
                        }
                    } else {
                        controls.lanServerUrls.forEach { url ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 3.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(PanelInput)
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    url,
                                    fontFamily = JetBrainsMono,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = EmeraldUp,
                                    modifier = Modifier.weight(1f),
                                )
                                IconButton(
                                    onClick = {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cm.setPrimaryClip(ClipData.newPlainText("LAN URL", url))
                                        onShowToast("Đã chép $url")
                                    }
                                ) {
                                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Chép địa chỉ LAN")
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(6.dp))
                Text(
                    "Không cần tài khoản Google. Xuất tệp Web PC mở trực tiếp trên máy tính cùng Wi-Fi, nhập địa chỉ ở trên vào mục LAN Sync của Web để đồng bộ 2 chiều.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextMuted,
                )
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = { exportWebHtmlLauncher.launch("SoThuChi-Web.html") },
                    colors = ButtonDefaults.buttonColors(containerColor = SkyAccent, contentColor = BgObsidian),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("export_web_companion_button"),
                ) {
                    Icon(Icons.Rounded.Laptop, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Xuất Web PC (SoThuChi-Web.html)", fontWeight = FontWeight.Bold)
                }
            }
        }

        item {
            FintechCard {
                SectionHeader("2. Kết nối từ điện thoại tới Web/PC LAN")
                OutlinedTextField(
                    value = lanUrl,
                    onValueChange = { lanUrl = it },
                    label = { Text("Địa chỉ LAN Server (vd: http://192.168.1.10:8765/sync)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("lan_url_input"),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = lanPin,
                    onValueChange = { lanPin = it },
                    label = { Text("Mã PIN bảo vệ (dùng chung Server & Client)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Ghi nhớ cấu hình LAN", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = lanAuto, onCheckedChange = { lanAuto = it })
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            onSaveLanConfig(lanUrl, lanPin, lanAuto)
                            onRunLanSync(lanUrl, lanPin, "merge")
                        },
                        enabled = !controls.lanBusy && lanUrl.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldUp, contentColor = BgObsidian),
                        modifier = Modifier.weight(1f).testTag("lan_sync_now_button"),
                    ) {
                        Icon(Icons.Rounded.Sync, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text(if (controls.lanBusy) "Đang..." else "Gộp 2 chiều")
                    }
                    OutlinedButton(
                        onClick = onScanLan,
                        enabled = !controls.lanScanning,
                        modifier = Modifier.weight(1f).testTag("lan_scan_button"),
                    ) {
                        Icon(Icons.Rounded.WifiFind, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text(if (controls.lanScanning) "Đang quét..." else "Quét Wi-Fi")
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { exportPyLauncher.launch("lan-sync-server.py") },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Tải script lan-sync-server.py chạy trên máy tính")
                }
                if (controls.lanLogs.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Column(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(PanelInput).padding(8.dp),
                    ) {
                        controls.lanLogs.take(4).forEach { log ->
                            Text("• $log", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                        }
                    }
                }
            }
        }

        item {
            FintechCard {
                SectionHeader("3. Tệp JSON & Mã nén nhanh STC4Z")
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { exportJsonLauncher.launch("so-thu-chi-backup.json") },
                        modifier = Modifier.weight(1f).testTag("export_json_button"),
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("Xuất JSON")
                    }
                    OutlinedButton(
                        onClick = { importJsonLauncher.launch(arrayOf("application/json", "*/*")) },
                        modifier = Modifier.weight(1f).testTag("import_json_button"),
                    ) {
                        Icon(Icons.Rounded.UploadFile, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("Nhập JSON")
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        val code = SyncInterchangeManager.packSyncCode(snap, daysLimit = null)
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("STC4Z", code))
                        onShowToast("Đã chép mã đồng bộ STC4Z (${snap.transactions.size} GD)")
                    },
                    modifier = Modifier.fillMaxWidth().testTag("copy_stc4z_button"),
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Chép mã STC4Z gửi sang Web / máy khác")
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = pasteCode,
                    onValueChange = { pasteCode = it },
                    label = { Text("Dán mã STC4Z: / STC4R: hoặc JSON từ Web") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(6.dp))
                Button(
                    onClick = {
                        onImportRaw(pasteCode)
                        pasteCode = ""
                    },
                    enabled = pasteCode.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = VioletAccent, contentColor = BgObsidian),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.QrCode2, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Gộp dữ liệu từ mã đã dán", fontWeight = FontWeight.Bold)
                }
            }
        }

        item {
            FintechCard {
                SectionHeader("4. Cài đặt tài chính & Giao diện")
                OutlinedTextField(
                    value = limitText,
                    onValueChange = { limitText = it.filter { c -> c.isDigit() } },
                    label = { Text("Hạn mức chi tháng (VND)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = goalText,
                    onValueChange = { goalText = it.filter { c -> c.isDigit() } },
                    label = { Text("Mục tiêu tiết kiệm (VND)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = salaryText,
                    onValueChange = { salaryText = it.filter { c -> c.isDigit() } },
                    label = { Text("Thu nhập hàng tháng (0 = tự học từ lịch sử)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = dayLimitText,
                    onValueChange = { dayLimitText = it.filter { c -> c.isDigit() } },
                    label = { Text("Cảnh báo chi trong ngày (VND)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = {
                        onUpdateSettings(
                            snap.settings.copy(
                                limit = limitText.toLongOrNull() ?: 0L,
                                goal = goalText.toLongOrNull() ?: 0L,
                                salary = salaryText.toLongOrNull() ?: 0L,
                                dayLimit = dayLimitText.toLongOrNull() ?: 0L,
                            )
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SkyAccent, contentColor = BgObsidian),
                    modifier = Modifier.fillMaxWidth().testTag("save_settings_button"),
                ) { Text("Lưu hạn mức & mục tiêu", fontWeight = FontWeight.Bold) }

                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Giao diện tối Obsidian", style = MaterialTheme.typography.bodyLarge)
                    Switch(checked = syncPrefs.darkTheme, onCheckedChange = onSetDarkTheme)
                }

                Spacer(Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { showAddCat = true }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.Add, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("Thêm danh mục")
                    }
                    OutlinedButton(onClick = onGenerateSample, modifier = Modifier.weight(1f).testTag("sample_data_button")) {
                        Icon(Icons.Rounded.Science, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("Mẫu 180 ngày")
                    }
                }
            }
        }
    }

    if (showAddCat) {
        var name by remember { mutableStateOf("") }
        var kwText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddCat = false },
            title = { Text("Thêm danh mục chi tiêu") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Tên danh mục") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = kwText, onValueChange = { kwText = it }, label = { Text("Từ khoá gợi ý (cách nhau dấu phẩy)") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (name.isNotBlank()) {
                            onSaveCategory(
                                Category(
                                    id = IdGen.newId("cat"),
                                    name = name.trim(),
                                    type = "expense",
                                    color = "#38bdf8",
                                    kw = kwText.split(",").map { it.trim() }.filter { it.isNotEmpty() },
                                ),
                                true,
                            )
                            showAddCat = false
                        }
                    }
                ) { Text("Thêm") }
            },
            dismissButton = { TextButton(onClick = { showAddCat = false }) { Text("Huỷ") } },
        )
    }
}
