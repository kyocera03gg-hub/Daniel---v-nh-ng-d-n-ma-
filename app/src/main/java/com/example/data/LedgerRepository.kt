package com.example.data

import com.example.data.local.CampaignEntity
import com.example.data.local.CategoryEntity
import com.example.data.local.DebtEntity
import com.example.data.local.LedgerDao
import com.example.data.local.LedgerSettingsEntity
import com.example.data.local.RecurringEntity
import com.example.data.local.SavingsGoalEntity
import com.example.data.local.TransactionEntity
import com.example.data.local.WalletEntity
import com.example.data.model.Campaign
import com.example.data.model.Category
import com.example.data.model.DebtItem
import com.example.data.model.DefaultSeeds
import com.example.data.model.IdGen
import com.example.data.model.LedgerSettings
import com.example.data.model.LedgerSnapshot
import com.example.data.model.RecurringItem
import com.example.data.model.SavingsGoal
import com.example.data.model.TransactionItem
import com.example.data.model.Wallet
import com.example.domain.DateUtils
import com.example.domain.FinanceAnalytics
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlin.random.Random

class LedgerRepository(private val dao: LedgerDao) {

    fun observeLedger(): Flow<LedgerSnapshot> {
        val q1 = combine(
            dao.observeSettings(),
            dao.observeWallets(),
            dao.observeCategories(),
            dao.observeTransactions(),
        ) { s, w, c, t ->
            Quad1(
                settings = s?.toDomain() ?: LedgerSettings(),
                wallets = w.map { it.toDomain() },
                categories = c.map { it.toDomain() },
                transactions = t.map { it.toDomain() },
            )
        }
        val q2 = combine(
            dao.observeDebts(),
            dao.observeRecurring(),
            dao.observeGoals(),
            dao.observeCampaigns(),
        ) { d, r, g, cp ->
            Quad2(
                debts = d.map { it.toDomain() },
                recurring = r.map { it.toDomain() },
                goals = g.map { it.toDomain() },
                campaigns = cp.map { it.toDomain() },
            )
        }
        return combine(q1, q2) { a, b ->
            LedgerSnapshot(
                settings = a.settings,
                wallets = a.wallets,
                categories = a.categories,
                transactions = a.transactions,
                debts = b.debts,
                recurring = b.recurring,
                goals = b.goals,
                campaigns = b.campaigns,
            )
        }
    }

    suspend fun getCurrentSnapshot(): LedgerSnapshot = observeLedger().first()

    private data class Quad1(
        val settings: LedgerSettings,
        val wallets: List<Wallet>,
        val categories: List<Category>,
        val transactions: List<TransactionItem>,
    )

    private data class Quad2(
        val debts: List<DebtItem>,
        val recurring: List<RecurringItem>,
        val goals: List<SavingsGoal>,
        val campaigns: List<Campaign>,
    )

    suspend fun ensureSeeded() {
        if (dao.getSettingsOnce() == null) {
            dao.upsertSettings(LedgerSettingsEntity.fromDomain(LedgerSettings()))
        }
        if (dao.walletCount() == 0) {
            dao.upsertWallets(DefaultSeeds.defaultWallets.map { WalletEntity.fromDomain(it) })
        }
        if (dao.categoryCount() == 0) {
            dao.upsertCategories(DefaultSeeds.defaultCategories.map { CategoryEntity.fromDomain(it) })
        }
    }

    suspend fun processDueAutomation(snap: LedgerSnapshot) {
        val today = DateUtils.today()
        val newTxs = mutableListOf<TransactionEntity>()
        val updatedRecs = mutableListOf<RecurringEntity>()
        val updatedWallets = mutableListOf<WalletEntity>()

        for (r in snap.recurring) {
            var next = r.next
            var guard = 0
            var changed = false
            while (next.isNotEmpty() && next <= today && guard++ < 6) {
                val txId = IdGen.sanitizeId("rec_${r.id}_$next")
                val tx = TransactionItem(
                    id = txId,
                    type = r.type,
                    amount = r.amt,
                    date = next,
                    wallet = r.wal.ifBlank { snap.wallets.firstOrNull()?.id ?: "w1" },
                    cat = r.cat,
                    note = "${r.note} (định kỳ)",
                    conf = 1.0,
                    why = listOf("định kỳ"),
                )
                newTxs.add(TransactionEntity.fromDomain(tx))
                val cal = DateUtils.parseDate(next)
                next = DateUtils.monthDate(cal.get(java.util.Calendar.YEAR), cal.get(java.util.Calendar.MONTH) + 1, r.day.toInt())
                changed = true
            }
            if (changed) {
                updatedRecs.add(RecurringEntity.fromDomain(r.copy(next = next)))
            }
        }

        for (w in snap.wallets) {
            if (w.kind == "deposit" && w.matured != true && !w.mature.isNullOrBlank() && w.mature <= today) {
                val interest = FinanceAnalytics.depositInterest(w)
                if (interest > 0L) {
                    val txId = IdGen.sanitizeId("dep_${w.id}_${w.mature}")
                    newTxs.add(
                        TransactionEntity.fromDomain(
                            TransactionItem(
                                id = txId,
                                type = "income",
                                amount = interest,
                                date = w.mature,
                                wallet = w.id,
                                cat = "thukhac",
                                note = "Lãi đáo hạn ${w.name}",
                                conf = 1.0,
                                why = listOf("lãi đáo hạn"),
                            )
                        )
                    )
                }
                updatedWallets.add(WalletEntity.fromDomain(w.copy(matured = true)))
            }
        }

        if (newTxs.isNotEmpty()) dao.upsertTransactions(newTxs)
        if (updatedRecs.isNotEmpty()) dao.upsertRecurring(updatedRecs)
        if (updatedWallets.isNotEmpty()) dao.upsertWallets(updatedWallets)
    }

    suspend fun addTransaction(tx: TransactionItem): Result<String> = runCatching {
        val id = IdGen.sanitizeId(tx.id.ifBlank { IdGen.newId("tx") })
        dao.upsertTransactions(listOf(TransactionEntity.fromDomain(tx.copy(id = id))))
        id
    }

    suspend fun addTransactionsBatch(items: List<TransactionItem>): Result<List<String>> = runCatching {
        if (items.isEmpty()) return@runCatching emptyList()
        val withIds = items.map { t ->
            val id = IdGen.sanitizeId(t.id.ifBlank { IdGen.newId("tx") })
            t.copy(id = id)
        }
        dao.upsertTransactions(withIds.map { TransactionEntity.fromDomain(it) })
        withIds.map { it.id }
    }

    suspend fun updateTransaction(tx: TransactionItem): Result<Unit> = runCatching {
        dao.upsertTransactions(listOf(TransactionEntity.fromDomain(tx)))
    }

    suspend fun deleteTransactions(ids: List<String>): Result<Unit> = runCatching {
        if (ids.isNotEmpty()) {
            ids.chunked(400).forEach { chunk -> dao.deleteTransactionsByIds(chunk) }
        }
    }

    suspend fun saveWallet(w: Wallet): Result<Unit> = runCatching {
        val id = IdGen.sanitizeId(w.id.ifBlank { IdGen.newId("w") })
        dao.upsertWallets(listOf(WalletEntity.fromDomain(w.copy(id = id))))
    }

    suspend fun deleteWallet(walletId: String): Result<Unit> = runCatching {
        dao.deleteWalletById(walletId)
    }

    suspend fun saveCategory(c: Category): Result<Unit> = runCatching {
        val id = IdGen.sanitizeId(c.id.ifBlank { IdGen.newId("cat") })
        dao.upsertCategories(listOf(CategoryEntity.fromDomain(c.copy(id = id))))
    }

    suspend fun updateCategoryBudgets(categories: List<Category>, budgets: Map<String, Long>): Result<Unit> = runCatching {
        val updated = categories.filter { it.id in budgets }.map { cat ->
            CategoryEntity.fromDomain(cat.copy(budget = (budgets[cat.id] ?: 0L).coerceAtLeast(0L)))
        }
        if (updated.isNotEmpty()) dao.upsertCategories(updated)
    }

    suspend fun deleteCategory(catId: String): Result<Unit> = runCatching {
        dao.deleteCategoryById(catId)
    }

    suspend fun updateSettings(s: LedgerSettings): Result<Unit> = runCatching {
        dao.upsertSettings(LedgerSettingsEntity.fromDomain(s))
    }

    suspend fun saveDebt(d: DebtItem): Result<Unit> = runCatching {
        val id = IdGen.sanitizeId(d.id.ifBlank { IdGen.newId("debt") })
        dao.upsertDebts(listOf(DebtEntity.fromDomain(d.copy(id = id))))
    }

    suspend fun deleteDebt(debtId: String): Result<Unit> = runCatching {
        dao.deleteDebtById(debtId)
    }

    suspend fun saveRecurring(r: RecurringItem): Result<Unit> = runCatching {
        val id = IdGen.sanitizeId(r.id.ifBlank { IdGen.newId("rec") })
        dao.upsertRecurring(listOf(RecurringEntity.fromDomain(r.copy(id = id))))
    }

    suspend fun deleteRecurring(recId: String): Result<Unit> = runCatching {
        dao.deleteRecurringById(recId)
    }

    suspend fun saveGoal(g: SavingsGoal): Result<Unit> = runCatching {
        val id = IdGen.sanitizeId(g.id.ifBlank { IdGen.newId("goal") })
        dao.upsertGoals(listOf(SavingsGoalEntity.fromDomain(g.copy(id = id))))
    }

    suspend fun deleteGoal(goalId: String): Result<Unit> = runCatching {
        dao.deleteGoalById(goalId)
    }

    suspend fun saveCampaign(c: Campaign): Result<Unit> = runCatching {
        val id = IdGen.sanitizeId(c.id.ifBlank { IdGen.newId("camp") })
        dao.upsertCampaigns(listOf(CampaignEntity.fromDomain(c.copy(id = id))))
    }

    suspend fun deleteCampaign(campId: String): Result<Unit> = runCatching {
        dao.deleteCampaignById(campId)
    }

    suspend fun importMergedSnapshot(current: LedgerSnapshot, incoming: LedgerSnapshot): Result<Int> = runCatching {
        val curW = current.wallets.associateBy { it.id }
        val curC = current.categories.associateBy { it.id }
        val curT = current.transactions.associateBy { it.id }
        val curD = current.debts.associateBy { it.id }
        val curR = current.recurring.associateBy { it.id }
        val curG = current.goals.associateBy { it.id }
        val curCp = current.campaigns.associateBy { it.id }

        val mergedSettings = current.settings.copy(
            limit = if (incoming.settings.limit > 0) incoming.settings.limit else current.settings.limit,
            goal = if (incoming.settings.goal > 0) incoming.settings.goal else current.settings.goal,
            salary = if (incoming.settings.salary > 0) incoming.settings.salary else current.settings.salary,
            dayLimit = if (incoming.settings.dayLimit > 0) incoming.settings.dayLimit else current.settings.dayLimit,
            dismissedKeys = (current.settings.dismissedKeys + incoming.settings.dismissedKeys).distinct().take(500),
        )
        dao.upsertSettings(LedgerSettingsEntity.fromDomain(mergedSettings))

        val newWallets = incoming.wallets.mapNotNull { w ->
            val id = IdGen.sanitizeId(w.id)
            if (id !in curW) WalletEntity.fromDomain(w.copy(id = id)) else null
        }
        if (newWallets.isNotEmpty()) dao.upsertWallets(newWallets)

        val newCats = incoming.categories.mapNotNull { c ->
            val id = IdGen.sanitizeId(c.id)
            when {
                id !in curC -> CategoryEntity.fromDomain(c.copy(id = id))
                c.budget > 0L && curC[id]?.budget == 0L -> CategoryEntity.fromDomain(curC[id]!!.copy(budget = c.budget))
                else -> null
            }
        }
        if (newCats.isNotEmpty()) dao.upsertCategories(newCats)

        val newTx = incoming.transactions.mapNotNull { t ->
            val id = IdGen.sanitizeId(t.id)
            if (id !in curT) TransactionEntity.fromDomain(t.copy(id = id)) else null
        }
        if (newTx.isNotEmpty()) dao.upsertTransactions(newTx)

        val newDebts = incoming.debts.mapNotNull { d ->
            val id = IdGen.sanitizeId(d.id)
            if (id !in curD) DebtEntity.fromDomain(d.copy(id = id)) else null
        }
        if (newDebts.isNotEmpty()) dao.upsertDebts(newDebts)

        val newRec = incoming.recurring.mapNotNull { r ->
            val id = IdGen.sanitizeId(r.id)
            if (id !in curR) RecurringEntity.fromDomain(r.copy(id = id)) else null
        }
        if (newRec.isNotEmpty()) dao.upsertRecurring(newRec)

        val newGoals = incoming.goals.mapNotNull { g ->
            val id = IdGen.sanitizeId(g.id)
            if (id !in curG) SavingsGoalEntity.fromDomain(g.copy(id = id)) else null
        }
        if (newGoals.isNotEmpty()) dao.upsertGoals(newGoals)

        val newCamps = incoming.campaigns.mapNotNull { cp ->
            val id = IdGen.sanitizeId(cp.id)
            if (id !in curCp) CampaignEntity.fromDomain(cp.copy(id = id)) else null
        }
        if (newCamps.isNotEmpty()) dao.upsertCampaigns(newCamps)

        newTx.size
    }

    suspend fun generate180DaySample(current: LedgerSnapshot): Result<Int> = runCatching {
        val today = DateUtils.today()
        val notes = listOf(
            "an" to listOf("Cơm trưa văn phòng" to 48_000L, "Cà phê sáng" to 35_000L, "Phở bò" to 55_000L, "Trà sữa" to 42_000L),
            "dilai" to listOf("Grab đi làm" to 45_000L, "Đổ xăng xe" to 70_000L, "Gửi xe tháng" to 120_000L),
            "muasam" to listOf("Siêu thị WinMart" to 185_000L, "Mua đồ gia dụng Shopee" to 240_000L),
            "giaitri" to listOf("Vé xem phim CGV" to 130_000L, "Đi ăn cuối tuần" to 260_000L),
        )
        val wallets = current.wallets.map { it.id }.ifEmpty { listOf("w1", "w2") }
        val rng = Random(System.currentTimeMillis())
        val items = mutableListOf<TransactionItem>()
        for (age in 179 downTo 0) {
            val d = DateUtils.addDays(today, -age)
            val dom = d.substring(8, 10).toIntOrNull() ?: 15
            if (dom == 5) {
                items.add(
                    TransactionItem(
                        id = IdGen.newId("smp"),
                        type = "income",
                        amount = 18_500_000L,
                        date = d,
                        wallet = wallets.last(),
                        cat = "luong",
                        note = "Lương tháng",
                        conf = 0.98,
                        why = listOf("dữ liệu mẫu"),
                    )
                )
            }
            if (dom == 10) {
                items.add(
                    TransactionItem(
                        id = IdGen.newId("smp"),
                        type = "expense",
                        amount = 4_200_000L,
                        date = d,
                        wallet = wallets.last(),
                        cat = "nha",
                        note = "Tiền thuê nhà & điện nước",
                        conf = 0.98,
                        why = listOf("dữ liệu mẫu"),
                    )
                )
            }
            val count = if (rng.nextDouble() < 0.85) rng.nextInt(1, 3) else 0
            repeat(count) {
                val (cat, list) = notes[rng.nextInt(notes.size)]
                val (label, baseAmt) = list[rng.nextInt(list.size)]
                val jitter = (baseAmt * (0.85 + rng.nextDouble() * 0.35)).toLong()
                items.add(
                    TransactionItem(
                        id = IdGen.newId("smp"),
                        type = "expense",
                        amount = (jitter / 1000L) * 1000L,
                        date = d,
                        wallet = wallets[rng.nextInt(wallets.size)],
                        cat = cat,
                        note = label,
                        conf = 0.92,
                        why = listOf("dữ liệu mẫu"),
                    )
                )
            }
        }
        addTransactionsBatch(items).getOrThrow()
        items.size
    }
}
