package com.example.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.LanHttpServer
import com.example.data.LedgerRepository
import com.example.data.SyncInterchangeManager
import com.example.data.SyncPrefs
import com.example.data.SyncPrefsRepository
import com.example.data.model.Campaign
import com.example.data.model.Category
import com.example.data.model.DebtItem
import com.example.data.model.IdGen
import com.example.data.model.LedgerSettings
import com.example.data.model.LedgerSnapshot
import com.example.data.model.RecurringItem
import com.example.data.model.SavingsGoal
import com.example.data.model.TransactionItem
import com.example.data.model.UiState
import com.example.data.model.Wallet
import com.example.domain.BulkParseResult
import com.example.domain.DateUtils
import com.example.domain.DraftTransaction
import com.example.domain.FinanceAnalytics
import com.example.domain.NaturalLanguageParser
import com.example.domain.PeriodType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject

data class ChatBubble(
    val id: String = IdGen.newId("msg"),
    val isUser: Boolean,
    val text: String,
    val recorded: List<TransactionItem> = emptyList(),
)

data class LedgerUiControls(
    val periodType: PeriodType = PeriodType.MONTH,
    val anchorDate: String = DateUtils.today(),
    val calendarMonth: String = DateUtils.today().take(7),
    val calendarShowPred: Boolean = true,
    val txMonth: String = DateUtils.today().take(7),
    val txAllMonths: Boolean = false,
    val drafts: List<DraftTransaction> = emptyList(),
    val parseErrors: List<String> = emptyList(),
    val lastUndoTxIds: List<String> = emptyList(),
    val chatMessages: List<ChatBubble> = listOf(
        ChatBubble(
            isUser = false,
            text = "Xin chào! Nhắn tự nhiên như \"ăn phở 45k hôm qua\", \"lương 15tr ck\", hoặc dán nhiều dòng từ Excel. Hỏi \"Số dư\", \"Tổng kết\", \"So sánh\" để tra cứu nhanh.",
        )
    ),
    val lanBusy: Boolean = false,
    val lanScanning: Boolean = false,
    val lanServerRunning: Boolean = false,
    val lanServerPort: Int = 8765,
    val lanServerUrls: List<String> = emptyList(),
    val lanLogs: List<String> = emptyList(),
    val toastMessage: String? = null,
)

class LedgerViewModel(
    private val repo: LedgerRepository,
    private val prefsRepo: SyncPrefsRepository,
) : ViewModel() {

    private val _controls = MutableStateFlow(LedgerUiControls())
    val controls: StateFlow<LedgerUiControls> = _controls.asStateFlow()

    val syncPrefs: StateFlow<SyncPrefs> = prefsRepo.prefsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SyncPrefs())

    private val lanServer = LanHttpServer(repo, viewModelScope) { activityMsg ->
        _controls.update { st ->
            st.copy(
                lanLogs = listOf(activityMsg) + st.lanLogs.take(25),
                toastMessage = activityMsg,
            )
        }
    }

    private var seededOnce = false
    private var autoProcessedToday: String? = null

    init {
        viewModelScope.launch {
            val prefs = prefsRepo.prefsFlow.first()
            startLanServerInternal(prefs.lanPin)
        }
    }

    val ledgerState: StateFlow<UiState<LedgerSnapshot>> = repo.observeLedger()
        .onEach { snap ->
            if (!seededOnce) {
                seededOnce = true
                viewModelScope.launch { repo.ensureSeeded() }
            }
            val today = DateUtils.today()
            if (autoProcessedToday != today && (snap.recurring.isNotEmpty() || snap.wallets.any { it.kind == "deposit" })) {
                autoProcessedToday = today
                viewModelScope.launch { repo.processDueAutomation(snap) }
            }
        }
        .map<LedgerSnapshot, UiState<LedgerSnapshot>> { UiState.Success(it) }
        .catch { e -> emit(UiState.Error(e.message ?: "Lỗi đọc dữ liệu cục bộ")) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState.Loading)

    private fun currentSnap(): LedgerSnapshot? = (ledgerState.value as? UiState.Success)?.data

    private fun startLanServerInternal(pin: String) {
        val res = lanServer.start(pin = pin)
        res.onSuccess { port ->
            val urls = lanServer.getLocalUrls()
            _controls.update {
                it.copy(
                    lanServerRunning = true,
                    lanServerPort = port,
                    lanServerUrls = urls,
                )
            }
        }.onFailure { err ->
            _controls.update {
                it.copy(
                    lanServerRunning = false,
                    lanServerUrls = emptyList(),
                    lanLogs = listOf("Không mở được LAN Server: ${err.message}") + it.lanLogs.take(25),
                )
            }
        }
    }

    fun toggleLanServer(enabled: Boolean) {
        if (enabled) {
            startLanServerInternal(syncPrefs.value.lanPin)
            if (lanServer.isRunning) {
                showToast("Đã bật máy chủ đồng bộ Wi-Fi trên cổng ${lanServer.boundPort}")
            }
        } else {
            lanServer.stop()
            _controls.update { it.copy(lanServerRunning = false, lanServerUrls = emptyList()) }
            showToast("Đã tắt máy chủ đồng bộ Wi-Fi")
        }
    }

    fun refreshLanServerUrls() {
        _controls.update {
            it.copy(
                lanServerRunning = lanServer.isRunning,
                lanServerPort = if (lanServer.boundPort > 0) lanServer.boundPort else 8765,
                lanServerUrls = if (lanServer.isRunning) lanServer.getLocalUrls() else emptyList(),
            )
        }
    }

    override fun onCleared() {
        lanServer.stop()
        super.onCleared()
    }

    fun consumeToast() = _controls.update { it.copy(toastMessage = null) }
    fun showToast(msg: String) = _controls.update { it.copy(toastMessage = msg) }

    fun setPeriodType(p: PeriodType) = _controls.update { it.copy(periodType = p) }
    fun setAnchorDate(d: String) = _controls.update { it.copy(anchorDate = d) }
    fun shiftAnchor(delta: Int) = _controls.update { st ->
        st.copy(anchorDate = DateUtils.shiftPeriod(st.periodType, st.anchorDate, delta))
    }

    fun setCalendarMonth(ym: String) = _controls.update { it.copy(calendarMonth = ym) }
    fun setCalendarShowPred(show: Boolean) = _controls.update { it.copy(calendarShowPred = show) }
    fun setTxFilter(month: String, allMonths: Boolean) = _controls.update { it.copy(txMonth = month, txAllMonths = allMonths) }

    fun submitQuickChat(rawInput: String) {
        val snap = currentSnap() ?: return
        val input = rawInput.trim()
        if (input.isEmpty()) return
        val userBubble = ChatBubble(isUser = true, text = input)
        val norm = DateUtils.normalizeVi(input).trim()

        if (norm in setOf("so du", "vi", "tong quan", "tai khoan")) {
            val total = FinanceAnalytics.totalBalance(snap)
            val lines = snap.wallets.joinToString("\n") { w ->
                "• ${w.name}: ${DateUtils.fmtVnd(FinanceAnalytics.walletBalance(snap, w.id))}"
            }
            appendChat(userBubble, ChatBubble(isUser = false, text = "Tổng số dư: ${DateUtils.fmtVnd(total)}\n$lines"))
            return
        }
        if (norm in setOf("tong ket", "hom nay", "tuan nay", "thang nay")) {
            val p = when (norm) {
                "tuan nay" -> PeriodType.WEEK
                "hom nay" -> PeriodType.WEEK
                else -> PeriodType.MONTH
            }
            val r = DateUtils.periodRange(p, DateUtils.today())
            val inc = FinanceAnalytics.sumRange(snap.transactions, r, "income")
            val exp = FinanceAnalytics.sumRange(snap.transactions, r, "expense")
            appendChat(
                userBubble,
                ChatBubble(
                    isUser = false,
                    text = "${r.label}: Thu ${DateUtils.fmtVnd(inc)} · Chi ${DateUtils.fmtVnd(exp)} · Ròng ${DateUtils.fmtVnd(inc - exp)}",
                )
            )
            return
        }
        if (norm in setOf("so sanh", "thang truoc")) {
            val today = DateUtils.today()
            val curR = DateUtils.periodRange(PeriodType.MONTH, today)
            val prevR = DateUtils.periodRange(PeriodType.MONTH, DateUtils.shiftPeriod(PeriodType.MONTH, today, -1))
            val curE = FinanceAnalytics.sumRange(snap.transactions, curR, "expense")
            val prevE = FinanceAnalytics.sumRange(snap.transactions, prevR, "expense")
            appendChat(
                userBubble,
                ChatBubble(
                    isUser = false,
                    text = "Chi ${curR.label}: ${DateUtils.fmtVnd(curE)} vs ${prevR.label}: ${DateUtils.fmtVnd(prevE)}",
                )
            )
            return
        }

        val parsed: BulkParseResult = NaturalLanguageParser.parseBulk(input, snap.wallets, snap.categories, snap.transactions)
        val lines = input.split(Regex("\\r?\\n")).filter { it.isNotBlank() }
        if (lines.size > 1 || parsed.rows.size > 1 || parsed.rows.any { it.needsCheck }) {
            _controls.update {
                it.copy(
                    drafts = it.drafts + parsed.rows,
                    parseErrors = parsed.errors.map { e -> "Dòng ${e.line}: ${e.text} (${e.error})" },
                    chatMessages = it.chatMessages + userBubble + ChatBubble(
                        isUser = false,
                        text = "Đã phân tích ${parsed.rows.size} dòng nháp (${parsed.errors.size} dòng lỗi). Kiểm tra ở bảng Nháp bên dưới rồi bấm Ghi vào sổ.",
                    )
                )
            }
        } else if (parsed.rows.size == 1) {
            val d = parsed.rows.first()
            val tx = TransactionItem(
                id = IdGen.newId("tx"),
                type = d.type,
                amount = d.amount,
                date = d.date,
                wallet = d.wallet,
                cat = d.cat,
                note = d.note,
                conf = d.conf,
                why = d.why,
            )
            viewModelScope.launch {
                repo.addTransaction(tx).onSuccess { id ->
                    val saved = tx.copy(id = id)
                    val catName = snap.categories.firstOrNull { it.id == saved.cat }?.name ?: saved.cat
                    _controls.update {
                        it.copy(
                            lastUndoTxIds = listOf(id),
                            chatMessages = it.chatMessages + userBubble + ChatBubble(
                                isUser = false,
                                text = "Đã ghi: ${saved.note} · ${DateUtils.fmtVnd(saved.amount)} ($catName)",
                                recorded = listOf(saved),
                            )
                        )
                    }
                }.onFailure { err -> showToast("Lỗi ghi giao dịch: ${err.message}") }
            }
        } else {
            appendChat(
                userBubble,
                ChatBubble(isUser = false, text = "Chưa hiểu số tiền. Thử ví dụ: \"ăn trưa 45k\" hoặc \"lương 15tr ck\".")
            )
        }
    }

    private fun appendChat(userBubble: ChatBubble, botBubble: ChatBubble) {
        _controls.update { it.copy(chatMessages = it.chatMessages + userBubble + botBubble) }
    }

    fun updateDraft(updated: DraftTransaction) {
        _controls.update { st ->
            st.copy(drafts = st.drafts.map { if (it.id == updated.id) updated.copy(edited = true) else it })
        }
    }

    fun removeDraft(draftId: String) {
        _controls.update { st -> st.copy(drafts = st.drafts.filterNot { it.id == draftId }) }
    }

    fun clearDrafts() = _controls.update { it.copy(drafts = emptyList(), parseErrors = emptyList()) }

    fun commitSelectedDrafts() {
        val selected = _controls.value.drafts.filter { it.selected && it.amount > 0L && DateUtils.isDate(it.date) }
        if (selected.isEmpty()) return
        val items = selected.map { d ->
            TransactionItem(
                id = IdGen.newId("tx"),
                type = d.type,
                amount = d.amount,
                date = d.date,
                wallet = d.wallet,
                cat = d.cat,
                note = d.note,
                conf = d.conf,
                why = d.why,
            )
        }
        viewModelScope.launch {
            repo.addTransactionsBatch(items).onSuccess { ids ->
                _controls.update { st ->
                    val selIds = selected.map { it.id }.toSet()
                    st.copy(
                        drafts = st.drafts.filterNot { it.id in selIds },
                        lastUndoTxIds = ids,
                        toastMessage = "Đã ghi ${ids.size} giao dịch vào sổ",
                    )
                }
            }.onFailure { err -> showToast("Lỗi lưu hàng loạt: ${err.message}") }
        }
    }

    fun undoLastRecorded() {
        val ids = _controls.value.lastUndoTxIds
        if (ids.isEmpty()) return
        viewModelScope.launch {
            repo.deleteTransactions(ids).onSuccess {
                _controls.update { it.copy(lastUndoTxIds = emptyList(), toastMessage = "Đã hoàn tác ${ids.size} giao dịch") }
            }
        }
    }

    fun addTransaction(tx: TransactionItem) = viewModelScope.launch {
        repo.addTransaction(tx)
            .onSuccess { showToast("Đã lưu giao dịch") }
            .onFailure { showToast("Lỗi: ${it.message}") }
    }

    fun addSplitBill(tx: TransactionItem, debtors: List<Pair<String, Long>>) = viewModelScope.launch {
        repo.addTransaction(tx).onSuccess {
            debtors.filter { it.second > 0L && it.first.isNotBlank() }.forEach { (person, amt) ->
                repo.saveDebt(
                    DebtItem(
                        id = IdGen.newId("debt"),
                        dir = "lend",
                        name = person.trim(),
                        amt = amt,
                        note = "Chia bill: ${tx.note}",
                        paid = false,
                    )
                )
            }
            showToast("Đã ghi chi tiêu & tạo ${debtors.size} khoản cần thu")
        }
    }

    fun updateTransaction(tx: TransactionItem) = viewModelScope.launch {
        repo.updateTransaction(tx)
            .onSuccess { showToast("Đã cập nhật giao dịch") }
            .onFailure { showToast("Lỗi: ${it.message}") }
    }

    fun deleteTransactions(ids: List<String>) = viewModelScope.launch {
        repo.deleteTransactions(ids)
            .onSuccess { showToast("Đã xoá ${ids.size} giao dịch") }
            .onFailure { showToast("Lỗi: ${it.message}") }
    }

    fun saveWallet(w: Wallet, isNew: Boolean) = viewModelScope.launch {
        repo.saveWallet(w)
            .onSuccess { showToast(if (isNew) "Đã thêm ví ${w.name}" else "Đã cập nhật ${w.name}") }
            .onFailure { showToast("Lỗi: ${it.message}") }
    }

    fun reconcileWallet(walletId: String, actualBalance: Long) = viewModelScope.launch {
        val snap = currentSnap() ?: return@launch
        val cur = FinanceAnalytics.walletBalance(snap, walletId)
        val diff = actualBalance - cur
        if (diff != 0L) {
            val tx = TransactionItem(
                id = IdGen.newId("rec"),
                type = if (diff > 0) "income" else "expense",
                amount = kotlin.math.abs(diff),
                date = DateUtils.today(),
                wallet = walletId,
                cat = if (diff > 0) "thukhac" else "khac",
                note = "Đối soát số dư",
                conf = 1.0,
                why = listOf("đối soát"),
            )
            repo.addTransaction(tx)
        }
        snap.wallets.firstOrNull { it.id == walletId }?.let { w ->
            repo.saveWallet(w.copy(lastRecon = DateUtils.today()))
        }
        showToast("Đã đối soát số dư ví")
    }

    fun deleteWallet(walletId: String) = viewModelScope.launch {
        repo.deleteWallet(walletId)
            .onSuccess { showToast("Đã xoá ví") }
            .onFailure { showToast("Lỗi: ${it.message}") }
    }

    fun saveCategory(c: Category, isNew: Boolean) = viewModelScope.launch {
        repo.saveCategory(c)
            .onSuccess { showToast(if (isNew) "Đã thêm danh mục" else "Đã lưu danh mục") }
            .onFailure { showToast("Lỗi: ${it.message}") }
    }

    fun deleteCategory(catId: String) = viewModelScope.launch {
        repo.deleteCategory(catId)
            .onSuccess { showToast("Đã xoá danh mục") }
            .onFailure { showToast("Lỗi: ${it.message}") }
    }

    fun applySmartBudgets(budgets: Map<String, Long>, newLimit: Long? = null) = viewModelScope.launch {
        val snap = currentSnap() ?: return@launch
        repo.updateCategoryBudgets(snap.categories, budgets)
        if (newLimit != null && newLimit > 0) {
            repo.updateSettings(snap.settings.copy(limit = newLimit))
        }
        showToast("Đã áp dụng ngân sách thông minh")
    }

    fun updateSettings(s: LedgerSettings) = viewModelScope.launch {
        repo.updateSettings(s)
            .onSuccess { showToast("Đã lưu cài đặt") }
            .onFailure { showToast("Lỗi: ${it.message}") }
    }

    fun dismissReminder(key: String) = viewModelScope.launch {
        val snap = currentSnap() ?: return@launch
        val nextKeys = (snap.settings.dismissedKeys + key).distinct().take(500)
        repo.updateSettings(snap.settings.copy(dismissedKeys = nextKeys))
    }

    fun saveDebt(d: DebtItem, isNew: Boolean) = viewModelScope.launch {
        repo.saveDebt(d)
            .onSuccess { showToast(if (isNew) "Đã thêm sổ nợ" else "Đã lưu sổ nợ") }
            .onFailure { showToast("Lỗi: ${it.message}") }
    }

    fun deleteDebt(id: String) = viewModelScope.launch { repo.deleteDebt(id) }

    fun saveRecurring(r: RecurringItem, isNew: Boolean) = viewModelScope.launch {
        repo.saveRecurring(r)
            .onSuccess { showToast(if (isNew) "Đã thêm lịch định kỳ" else "Đã lưu lịch định kỳ") }
            .onFailure { showToast("Lỗi: ${it.message}") }
    }

    fun deleteRecurring(id: String) = viewModelScope.launch { repo.deleteRecurring(id) }

    fun saveGoal(g: SavingsGoal, isNew: Boolean) = viewModelScope.launch {
        repo.saveGoal(g)
            .onSuccess { showToast(if (isNew) "Đã thêm mục tiêu" else "Đã lưu mục tiêu") }
            .onFailure { showToast("Lỗi: ${it.message}") }
    }

    fun contributeToGoal(goal: SavingsGoal, amt: Long, note: String) = viewModelScope.launch {
        if (amt <= 0L) return@launch
        val nextContrib = goal.contrib + mapOf("date" to DateUtils.today(), "amt" to amt, "note" to note)
        repo.saveGoal(goal.copy(contrib = nextContrib))
            .onSuccess { showToast("Đã góp ${DateUtils.fmtVnd(amt)} vào ${goal.name}") }
    }

    fun deleteGoal(id: String) = viewModelScope.launch { repo.deleteGoal(id) }

    fun saveCampaign(c: Campaign, isNew: Boolean) = viewModelScope.launch {
        repo.saveCampaign(c)
            .onSuccess { showToast(if (isNew) "Đã thêm chiến dịch" else "Đã lưu chiến dịch") }
            .onFailure { showToast("Lỗi: ${it.message}") }
    }

    fun toggleCampaignStep(c: Campaign, index: Int) = viewModelScope.launch {
        val key = index.toString()
        val nextDone = c.done.toMutableMap()
        if (key in nextDone) nextDone.remove(key) else nextDone[key] = DateUtils.today()
        repo.saveCampaign(c.copy(done = nextDone))
    }

    fun deleteCampaign(id: String) = viewModelScope.launch { repo.deleteCampaign(id) }

    fun generate180DaySample() = viewModelScope.launch {
        val snap = currentSnap() ?: return@launch
        repo.generate180DaySample(snap)
            .onSuccess { n -> showToast("Đã tạo $n giao dịch mẫu 180 ngày") }
            .onFailure { showToast("Lỗi: ${it.message}") }
    }

    fun setDarkTheme(dark: Boolean) = viewModelScope.launch { prefsRepo.setDarkTheme(dark) }

    fun saveLanConfig(url: String, pin: String, auto: Boolean) = viewModelScope.launch {
        prefsRepo.saveLanConfig(url, pin, auto)
        lanServer.updatePin(pin)
        showToast("Đã lưu cấu hình LAN")
    }

    fun runLanSync(url: String, pin: String, mode: String = "merge") = viewModelScope.launch {
        val snap = currentSnap() ?: return@launch
        _controls.update { it.copy(lanBusy = true) }
        val res = SyncInterchangeManager.syncWithLanServer(url, pin, snap, "local", mode)
        res.onSuccess { out ->
            if (mode != "push" && !out.remoteWasEmpty) {
                repo.importMergedSnapshot(snap, out.mergedRemote)
            }
            val msg = when {
                mode == "push" -> "Đã đẩy lên LAN (${snap.transactions.size} GD)"
                out.remoteWasEmpty -> "LAN trống -> đã khởi tạo ${snap.transactions.size} GD"
                else -> "Đồng bộ LAN 2 chiều xong (${out.mergedRemote.transactions.size} GD từ PC)"
            }
            prefsRepo.updateLastSync(msg)
            _controls.update { it.copy(lanBusy = false, lanLogs = listOf(msg) + it.lanLogs.take(25), toastMessage = msg) }
        }.onFailure { err ->
            val msg = "Lỗi LAN: ${err.message}"
            _controls.update { it.copy(lanBusy = false, lanLogs = listOf(msg) + it.lanLogs.take(25), toastMessage = msg) }
        }
    }

    fun scanLanServer(context: Context) = viewModelScope.launch {
        _controls.update { it.copy(lanScanning = true) }
        val found = SyncInterchangeManager.scanLanServer(context)
        _controls.update { it.copy(lanScanning = false) }
        if (found != null) {
            prefsRepo.saveLanConfig(found, syncPrefs.value.lanPin, syncPrefs.value.lanAuto)
            _controls.update { it.copy(lanLogs = listOf("Tìm thấy LAN: $found") + it.lanLogs, toastMessage = "Tìm thấy LAN Server: $found") }
        } else {
            showToast("Không tìm thấy LAN Server cổng 8765 trong Wi-Fi")
        }
    }

    fun importJsonOrCode(raw: String) = viewModelScope.launch {
        val snap = currentSnap() ?: return@launch
        runCatching {
            val trimmed = raw.trim()
            val remote = if (trimmed.startsWith("STC4Z:") || trimmed.startsWith("STC4R:")) {
                SyncInterchangeManager.unpackSyncCode(trimmed, "local")
            } else {
                SyncInterchangeManager.webJsonToSnapshot(JSONObject(trimmed), "local")
            }
            repo.importMergedSnapshot(snap, remote).getOrThrow()
        }.onSuccess { added ->
            showToast("Đã đồng bộ thêm $added giao dịch")
        }.onFailure { err ->
            showToast("Dữ liệu đồng bộ không hợp lệ: ${err.message}")
        }
    }
}
