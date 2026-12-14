package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.LedgerRepository
import com.example.data.SyncPrefs
import com.example.data.SyncPrefsRepository
import com.example.data.local.LedgerDatabase
import com.example.data.model.LedgerSnapshot
import com.example.data.model.UiState
import com.example.domain.DateUtils
import com.example.domain.FinanceAnalytics
import com.example.ui.LedgerViewModel
import com.example.ui.components.StatusPill
import com.example.ui.screens.AssistantGoalsScreen
import com.example.ui.screens.BudgetAnalysisScreen
import com.example.ui.screens.CalendarMlScreen
import com.example.ui.screens.DebtsScreen
import com.example.ui.screens.HubMoreScreen
import com.example.ui.screens.HubSubRoute
import com.example.ui.screens.OverviewScreen
import com.example.ui.screens.QuickChatScreen
import com.example.ui.screens.SyncAndSettingsScreen
import com.example.ui.screens.TransactionsScreen
import com.example.ui.screens.WalletsAndFixedScreen
import com.example.ui.theme.BgObsidian
import com.example.ui.theme.CoralDown
import com.example.ui.theme.EmeraldUp
import com.example.ui.theme.SkyAccent
import com.example.ui.theme.SoThuChiTheme
import com.example.ui.theme.TextMuted

enum class MainTab(val label: String, val icon: ImageVector, val tag: String) {
    OVERVIEW("Tổng quan", Icons.Rounded.Dashboard, "nav_overview"),
    QUICK("Nhập nhanh", Icons.Rounded.Bolt, "nav_quick"),
    TRANSACTIONS("Giao dịch", Icons.AutoMirrored.Rounded.ReceiptLong, "nav_transactions"),
    WALLETS("Ví & Thẻ", Icons.Rounded.AccountBalanceWallet, "nav_wallets"),
    MORE("Thêm", Icons.Rounded.Apps, "nav_more"),
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val context = LocalContext.current
            val prefsRepo = remember { SyncPrefsRepository(context.applicationContext) }
            val prefs by prefsRepo.prefsFlow.collectAsStateWithLifecycle(initialValue = SyncPrefs())

            SoThuChiTheme(darkTheme = prefs.darkTheme) {
                SoThuChiApp(prefsRepo = prefsRepo)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SoThuChiApp(prefsRepo: SyncPrefsRepository) {
    val context = LocalContext.current
    val db = remember(context) { LedgerDatabase.getInstance(context.applicationContext) }
    val repo = remember(db) { LedgerRepository(db.ledgerDao()) }
    val vm: LedgerViewModel = viewModel(
        factory = viewModelFactory {
            initializer { LedgerViewModel(repo, prefsRepo) }
        },
    )

    val ledgerUiState by vm.ledgerState.collectAsStateWithLifecycle()
    val controls by vm.controls.collectAsStateWithLifecycle()
    val syncPrefs by vm.syncPrefs.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var activeTab by remember { mutableStateOf(MainTab.OVERVIEW) }
    var activeSubRoute by remember { mutableStateOf<HubSubRoute?>(null) }

    BackHandler(enabled = activeSubRoute != null) {
        activeSubRoute = null
    }

    LaunchedEffect(controls.toastMessage) {
        controls.toastMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            vm.consumeToast()
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        titleContentColor = MaterialTheme.colorScheme.onSurface,
                    ),
                    navigationIcon = {
                        if (activeSubRoute != null) {
                            IconButton(
                                onClick = { activeSubRoute = null },
                                modifier = Modifier.testTag("subroute_back_button"),
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Quay lại")
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .padding(start = 12.dp)
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Brush.linearGradient(listOf(EmeraldUp, SkyAccent))),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("₫", color = BgObsidian, fontWeight = FontWeight.ExtraBold)
                            }
                        }
                    },
                    title = {
                        Column {
                            Text(
                                text = activeSubRoute?.title ?: "Sổ Thu Chi · Pro v4",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = controls.lanServerUrls.firstOrNull()
                                    ?: if (controls.lanServerRunning) "Máy chủ LAN cổng ${controls.lanServerPort}" else "Lưu cục bộ trên máy",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted,
                            )
                        }
                    },
                    actions = {
                        StatusPill(
                            text = if (controls.lanServerRunning) "LAN" else "Cục bộ",
                            color = if (controls.lanServerRunning) EmeraldUp else TextMuted,
                        )
                        IconButton(
                            onClick = {
                                activeTab = MainTab.MORE
                                activeSubRoute = HubSubRoute.SYNC_SETTINGS
                            },
                            modifier = Modifier.testTag("topbar_sync_button"),
                        ) {
                            Icon(
                                imageVector = if (controls.lanBusy) Icons.Rounded.Sync else Icons.Rounded.Wifi,
                                contentDescription = "Đồng bộ Web & LAN",
                                tint = SkyAccent,
                            )
                        }
                    },
                )
            },
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        MainTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    activeTab = tab
                                    activeSubRoute = null
                                },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label, maxLines = 1) },
                                modifier = Modifier.testTag(tab.tag),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                if (useNavRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight(),
                    ) {
                        Spacer(Modifier.height(8.dp))
                        MainTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    activeTab = tab
                                    activeSubRoute = null
                                },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag(tab.tag),
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    when (val state = ledgerUiState) {
                        UiState.Loading -> {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    CircularProgressIndicator(color = EmeraldUp)
                                    Spacer(Modifier.height(10.dp))
                                    Text("Đang khởi tạo sổ thu chi...", color = TextMuted)
                                }
                            }
                        }
                        is UiState.Error -> {
                            Box(modifier = Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
                                Text("Lỗi dữ liệu: ${state.message}", color = CoralDown)
                            }
                        }
                        is UiState.Success -> {
                            val snap: LedgerSnapshot = state.data
                            if (activeTab == MainTab.MORE && activeSubRoute != null) {
                                when (activeSubRoute!!) {
                                    HubSubRoute.CALENDAR_ML -> CalendarMlScreen(
                                        snap = snap,
                                        controls = controls,
                                        onSetMonth = vm::setCalendarMonth,
                                        onTogglePred = vm::setCalendarShowPred,
                                    )
                                    HubSubRoute.ASSISTANT_GOALS -> AssistantGoalsScreen(
                                        snap = snap,
                                        onDismissReminder = vm::dismissReminder,
                                        onApplySavingPlan = { budgets -> vm.applySmartBudgets(budgets) },
                                        onSaveGoal = vm::saveGoal,
                                        onContributeGoal = vm::contributeToGoal,
                                        onDeleteGoal = vm::deleteGoal,
                                        onSaveCampaign = vm::saveCampaign,
                                        onToggleCampaignStep = vm::toggleCampaignStep,
                                        onDeleteCampaign = vm::deleteCampaign,
                                    )
                                    HubSubRoute.BUDGET_ANALYSIS -> BudgetAnalysisScreen(
                                        snap = snap,
                                        onApplySmartLimits = vm::applySmartBudgets,
                                        onUpdateCategoryBudget = { cid, amt ->
                                            snap.categories.firstOrNull { it.id == cid }?.let { c ->
                                                vm.saveCategory(c.copy(budget = amt), false)
                                            }
                                        },
                                    )
                                    HubSubRoute.DEBTS -> DebtsScreen(
                                        snap = snap,
                                        onSaveDebt = vm::saveDebt,
                                        onDeleteDebt = vm::deleteDebt,
                                    )
                                    HubSubRoute.SYNC_SETTINGS -> SyncAndSettingsScreen(
                                        snap = snap,
                                        controls = controls,
                                        syncPrefs = syncPrefs,
                                        onToggleLanServer = vm::toggleLanServer,
                                        onRefreshLanUrls = vm::refreshLanServerUrls,
                                        onSaveLanConfig = vm::saveLanConfig,
                                        onRunLanSync = vm::runLanSync,
                                        onScanLan = { vm.scanLanServer(context) },
                                        onImportRaw = vm::importJsonOrCode,
                                        onUpdateSettings = vm::updateSettings,
                                        onSaveCategory = vm::saveCategory,
                                        onGenerateSample = vm::generate180DaySample,
                                        onSetDarkTheme = vm::setDarkTheme,
                                        onShowToast = vm::showToast,
                                    )
                                }
                            } else {
                                when (activeTab) {
                                    MainTab.OVERVIEW -> OverviewScreen(
                                        snap = snap,
                                        controls = controls,
                                        onSetPeriod = vm::setPeriodType,
                                        onShiftPeriod = vm::shiftAnchor,
                                        onJumpToday = { vm.setAnchorDate(DateUtils.today()) },
                                        onApplyAdviceAction = { actionId ->
                                            when {
                                                actionId == "smart_apply" -> {
                                                    val (rows, _) = FinanceAnalytics.smartLimits(snap)
                                                    val map = rows.associate { it.category.id to it.suggested }
                                                    val lim = rows.sumOf { it.suggested } + FinanceAnalytics.fixedMonthly(snap).toLong()
                                                    vm.applySmartBudgets(map, lim)
                                                }
                                                actionId.startsWith("bud:") -> {
                                                    val parts = actionId.split(":")
                                                    val cid = parts.getOrNull(1)
                                                    val amt = parts.getOrNull(2)?.toLongOrNull() ?: 0L
                                                    if (cid != null && amt > 0L) {
                                                        snap.categories.firstOrNull { it.id == cid }?.let { c ->
                                                            vm.saveCategory(c.copy(budget = amt), false)
                                                        }
                                                    }
                                                }
                                            }
                                        },
                                        onOpenQuickAdd = { activeTab = MainTab.QUICK },
                                        onOpenAllTransactions = { activeTab = MainTab.TRANSACTIONS },
                                    )
                                    MainTab.QUICK -> QuickChatScreen(
                                        snap = snap,
                                        controls = controls,
                                        onSubmitChat = vm::submitQuickChat,
                                        onUndoLast = vm::undoLastRecorded,
                                        onUpdateDraft = vm::updateDraft,
                                        onRemoveDraft = vm::removeDraft,
                                        onClearDrafts = vm::clearDrafts,
                                        onCommitDrafts = vm::commitSelectedDrafts,
                                    )
                                    MainTab.TRANSACTIONS -> TransactionsScreen(
                                        snap = snap,
                                        controls = controls,
                                        onSetFilter = vm::setTxFilter,
                                        onAddTransaction = vm::addTransaction,
                                        onAddSplitBill = vm::addSplitBill,
                                        onUpdateTransaction = vm::updateTransaction,
                                        onDeleteTransactions = vm::deleteTransactions,
                                    )
                                    MainTab.WALLETS -> WalletsAndFixedScreen(
                                        snap = snap,
                                        onSaveWallet = vm::saveWallet,
                                        onDeleteWallet = vm::deleteWallet,
                                        onReconcileWallet = vm::reconcileWallet,
                                        onPayCreditCard = vm::addTransaction,
                                        onSaveRecurring = vm::saveRecurring,
                                        onDeleteRecurring = vm::deleteRecurring,
                                    )
                                    MainTab.MORE -> HubMoreScreen(
                                        snap = snap,
                                        onOpenSubRoute = { activeSubRoute = it },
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
