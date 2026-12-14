package com.example.domain

import com.example.data.model.Campaign
import com.example.data.model.Category
import com.example.data.model.DefaultSeeds
import com.example.data.model.LedgerSnapshot
import com.example.data.model.SavingsGoal
import com.example.data.model.TransactionItem
import com.example.data.model.Wallet
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.roundToLong

enum class AlertLevel { BAD, WARN, GOOD, INFO }

data class AppAlert(
    val level: AlertLevel,
    val title: String,
    val message: String,
    val dismissKey: String? = null,
    val actionLabel: String? = null,
    val actionId: String? = null,
)

data class CandleBar(
    val label: String,
    val open: Double,
    val close: Double,
    val high: Double,
    val low: Double,
)

data class SpendDailyInfo(
    val available: Double,
    val daysLeft: Int,
    val perDay: Double,
)

data class SmartLimitRow(
    val category: Category,
    val avg5M: Double,
    val sd5M: Double,
    val suggested: Long,
    val avg60d: Double,
)

data class SavingPlanOption(
    val name: String,
    val cutPercent: Double,
    val spendMonthly: Double,
    val saveMonthly: Double,
    val monthsToGoal: Int?,
    val budgets: Map<String, Long>,
)

data class CampaignStep(
    val index: Int,
    val date: String,
    val amount: Long,
)

data class RecurringPattern(
    val note: String,
    val monthsCount: Int,
    val avgAmount: Double,
)

data class AnomalyItem(
    val tx: TransactionItem,
    val zScore: Double,
    val meanCat: Double,
)

object FinanceAnalytics {
    fun walletBalance(snap: LedgerSnapshot, walletId: String): Long {
        val w = snap.wallets.firstOrNull { it.id == walletId }
        var b = w?.open ?: 0L
        for (t in snap.transactions) {
            when {
                t.type == "transfer" -> {
                    if (t.wallet == walletId) b -= t.amount
                    if (t.toWallet == walletId) b += t.amount
                }
                t.wallet == walletId -> b += if (t.type == "income") t.amount else -t.amount
            }
        }
        return b
    }

    fun walletBalanceAt(snap: LedgerSnapshot, walletId: String, date: String): Long {
        val w = snap.wallets.firstOrNull { it.id == walletId }
        var b = w?.open ?: 0L
        for (t in snap.transactions) {
            if (t.date > date) continue
            when {
                t.type == "transfer" -> {
                    if (t.wallet == walletId) b -= t.amount
                    if (t.toWallet == walletId) b += t.amount
                }
                t.wallet == walletId -> b += if (t.type == "income") t.amount else -t.amount
            }
        }
        return b
    }

    fun openingTotal(snap: LedgerSnapshot): Long = snap.wallets.sumOf { it.open }

    fun totalBalance(snap: LedgerSnapshot): Long = snap.wallets.sumOf { walletBalance(snap, it.id) }

    fun lockedDeposit(snap: LedgerSnapshot): Double =
        snap.wallets.filter { it.kind == "deposit" && it.matured != true }
            .sumOf { max(0L, walletBalance(snap, it.id)).toDouble() }

    fun balAt(snap: LedgerSnapshot, date: String): Double {
        var b = openingTotal(snap).toDouble()
        for (t in snap.transactions) {
            if (t.date <= date && t.type != "transfer") {
                b += if (t.type == "income") t.amount else -t.amount
            }
        }
        return b
    }

    fun sumRange(tx: List<TransactionItem>, r: PeriodRange, type: String, catId: String? = null): Double {
        var s = 0.0
        for (t in tx) {
            if (t.type != type || t.date < r.start || t.date > r.end) continue
            if (catId != null && t.cat != catId) continue
            s += t.amount.toDouble()
        }
        return s
    }

    fun dayExpenses(tx: List<TransactionItem>, r: PeriodRange): Map<String, Double> {
        val m = mutableMapOf<String, Double>()
        for (t in tx) {
            if (t.type == "expense" && t.date >= r.start && t.date <= r.end) {
                m[t.date] = (m[t.date] ?: 0.0) + t.amount.toDouble()
            }
        }
        return m
    }

    fun cumulativeSpending(tx: List<TransactionItem>, r: PeriodRange, len: Int): List<Double?> {
        val map = dayExpenses(tx, r)
        val tStr = DateUtils.today()
        var c = 0.0
        return (0 until len).map { i ->
            if (i >= r.days) null
            else {
                val d = DateUtils.addDays(r.start, i)
                c += map[d] ?: 0.0
                if (d <= tStr) c else null
            }
        }
    }

    fun candles12Weeks(snap: LedgerSnapshot): List<CandleBar> {
        if (snap.transactions.isEmpty()) return emptyList()
        val end = DateUtils.today()
        val start = DateUtils.addDays(end, -83)
        var base = openingTotal(snap).toDouble()
        val net = mutableMapOf<String, Double>()
        for (t in snap.transactions) {
            if (t.type == "transfer") continue
            val v = if (t.type == "income") t.amount.toDouble() else -t.amount.toDouble()
            if (t.date < start) base += v
            else if (t.date <= end) net[t.date] = (net[t.date] ?: 0.0) + v
        }
        val order = mutableListOf<String>()
        val openMap = mutableMapOf<String, Double>()
        val valsMap = mutableMapOf<String, MutableList<Double>>()
        var b = base
        for (i in 0..83) {
            val d = DateUtils.addDays(start, i)
            val prev = b
            b += net[d] ?: 0.0
            val wk = DateUtils.periodRange(PeriodType.WEEK, d).start
            if (wk !in openMap) {
                openMap[wk] = prev
                valsMap[wk] = mutableListOf()
                order.add(wk)
            }
            valsMap[wk]!!.add(b)
        }
        return order.map { k ->
            val o = openMap[k]!!
            val vals = valsMap[k]!!
            val c = vals.last()
            CandleBar(
                label = DateUtils.dmy(k).take(5),
                open = o,
                close = c,
                high = max(o, vals.max()),
                low = min(o, vals.min()),
            )
        }
    }

    fun depositInterest(w: Wallet): Long {
        val start = w.start ?: w.mature ?: return 0L
        val mature = w.mature ?: return 0L
        val days = max(0, DateUtils.daysBetween(start, mature))
        return ((w.open.toDouble() * (w.rate ?: 0.0) / 100.0 * days) / 365.0).roundToLong()
    }

    fun spendInfo(snap: LedgerSnapshot): SpendDailyInfo {
        val tStr = DateUtils.today()
        val cal = DateUtils.parseDate(tStr)
        val dim = cal.getActualMaximum(java.util.Calendar.DAY_OF_MONTH)
        val left = (dim - cal.get(java.util.Calendar.DAY_OF_MONTH) + 1).coerceAtLeast(1)
        val owe = snap.debts.filter { it.dir == "borrow" && !it.paid }.sumOf { it.amt.toDouble() }
        val avail = totalBalance(snap) - lockedDeposit(snap) - snap.settings.goal - owe
        return SpendDailyInfo(avail, left, avail / left)
    }

    fun todaySpent(snap: LedgerSnapshot): Double {
        val tStr = DateUtils.today()
        return snap.transactions.filter {
            it.type == "expense" && it.date == tStr && !it.why.any { w -> w == "định kỳ" || w == "đối soát" }
        }.sumOf { it.amount.toDouble() }
    }

    fun categoryMonthly60(snap: LedgerSnapshot, catId: String): Double {
        val tStr = DateUtils.today()
        val from = DateUtils.addDays(tStr, -59)
        val sum = snap.transactions.filter {
            it.type == "expense" && it.cat == catId && it.date >= from && it.date <= tStr &&
                !it.why.any { w -> w == "định kỳ" || w == "đối soát" }
        }.sumOf { it.amount.toDouble() }
        return sum / 60.0 * 30.0
    }

    fun fixedMonthly(snap: LedgerSnapshot): Double =
        snap.recurring.filter { it.type == "expense" }.sumOf { it.amt.toDouble() }

    fun baseIncome(snap: LedgerSnapshot): Double {
        val s = snap.settings.salary.toDouble()
        if (s > 0.0) return s
        return ForecastEngine.payInfo(snap.transactions)?.second?.toDouble() ?: 0.0
    }

    fun anomalies(snap: LedgerSnapshot, r: PeriodRange): List<AnomalyItem> {
        val from = DateUtils.addDays(r.start, -180)
        val out = mutableListOf<AnomalyItem>()
        for (t in snap.transactions) {
            if (t.type != "expense" || t.date < r.start || t.date > r.end) continue
            val hist = snap.transactions.filter {
                it.type == "expense" && it.cat == t.cat && it.date >= from && it.date < r.start
            }.map { it.amount.toDouble() }
            if (hist.size < 5) continue
            val mu = ForecastEngine.mean(hist)
            val s = max(1.0, ForecastEngine.sd(hist))
            val z = (t.amount - mu) / s
            if (z >= 2.0 && t.amount >= 1.5 * mu) out.add(AnomalyItem(t, z, mu))
        }
        return out.sortedByDescending { it.zScore }
    }

    fun recurringPatterns(snap: LedgerSnapshot): List<RecurringPattern> {
        val grouped = snap.transactions.filter { it.type == "expense" && it.note.isNotBlank() }
            .groupBy { DateUtils.normalizeVi(it.note).trim() }
        return grouped.values.mapNotNull { list ->
            val months = list.map { it.date.take(7) }.toSet().size
            val mn = list.minOf { it.amount }
            val mx = list.maxOf { it.amount }
            if (months >= 3 && mx <= mn * 1.15) {
                RecurringPattern(list.first().note, months, ForecastEngine.mean(list.map { it.amount.toDouble() }))
            } else null
        }.sortedByDescending { it.monthsCount }.take(6)
    }

    fun buildAlerts(snap: LedgerSnapshot, type: PeriodType, anchor: String): List<AppAlert> {
        val out = mutableListOf<AppAlert>()
        val r = DateUtils.periodRange(type, anchor)
        val tStr = DateUtils.today()
        val cur = tStr in r.start..r.end
        val inc = sumRange(snap.transactions, r, "income")
        val exp = sumRange(snap.transactions, r, "expense")
        val fc = if (cur) ForecastEngine.forecastPeriod(snap, type, anchor) else null
        val elapsed = fc?.elapsed ?: r.days

        if (inc == 0.0 && exp == 0.0) {
            out.add(AppAlert(AlertLevel.INFO, "Chưa có giao dịch trong kỳ", "Ghi nhanh thu chi ở tab Nhập nhanh để bắt đầu theo dõi."))
        }
        snap.wallets.filter { it.kind != "credit" && walletBalance(snap, it.id) < 0 }.forEach { w ->
            out.add(AppAlert(AlertLevel.BAD, "${w.name} đang âm", "Số dư hiện tại ${DateUtils.fmtVnd(walletBalance(snap, w.id))}."))
        }
        if (exp > inc && exp > 0) {
            out.add(AppAlert(AlertLevel.BAD, "Chi đang vượt thu", "Chi ${DateUtils.fmtVnd(exp)}, thu ${DateUtils.fmtVnd(inc)}."))
        }
        if (inc > 0) {
            val sr = (inc - exp) / inc
            if (sr < 0.1) out.add(AppAlert(AlertLevel.WARN, "Tiết kiệm mới ${ (sr * 100).roundToInt() }% thu nhập", "Nên giữ tỷ lệ tiết kiệm trên 20% để có đệm dự phòng."))
            else if (sr >= 0.2) out.add(AppAlert(AlertLevel.GOOD, "Tiết kiệm tốt (${ (sr * 100).roundToInt() }% thu nhập)", "Khoản dư đang đều đặn, phù hợp cho mục tiêu dài hạn."))
        }
        if (fc != null) {
            if (type == PeriodType.MONTH && snap.settings.limit > 0) {
                if (fc.projExp > snap.settings.limit) {
                    out.add(AppAlert(AlertLevel.BAD, "Dự báo vượt hạn mức ${DateUtils.fmtVnd(fc.projExp - snap.settings.limit)}", "Chi dự kiến ~${DateUtils.fmtVnd(fc.projExp)}, hạn mức ${DateUtils.fmtVnd(snap.settings.limit)}."))
                } else {
                    out.add(AppAlert(AlertLevel.GOOD, "Dự báo nằm trong hạn mức", "Chi dự kiến ~${DateUtils.fmtVnd(fc.projExp)} / ${DateUtils.fmtVnd(snap.settings.limit)}."))
                }
            }
            if (fc.probNeg >= 0.2) {
                out.add(AppAlert(AlertLevel.WARN, "${(fc.probNeg * 100).roundToInt()}% khả năng số dư âm cuối kỳ", "Theo mô hình v4 (đã tính chi cố định & lương dự kiến)."))
            }
            if (fc.projBal < 0) {
                out.add(AppAlert(AlertLevel.BAD, "Dự báo số dư cuối kỳ âm", "Ước tính ${DateUtils.fmtVnd(fc.projBal)} (${DateUtils.fmtCompact(fc.low)} đến ${DateUtils.fmtCompact(fc.high)})."))
            }
        }
        snap.categories.filter { it.type == "expense" && it.budget > 0 }.forEach { c ->
            val b = itBudgetScaled(c.budget, type)
            val x = sumRange(snap.transactions, r, "expense", c.id)
            if (x >= b) out.add(AppAlert(AlertLevel.BAD, "${c.name} đã vượt ngân sách", "Đã chi ${DateUtils.fmtVnd(x)} / ${DateUtils.fmtVnd(b)}."))
            else if (cur && x / max(1, elapsed) * r.days > b) {
                out.add(AppAlert(AlertLevel.WARN, "${c.name} có nguy cơ vượt ngân sách", "Nhịp hiện tại dự kiến đạt ${DateUtils.fmtVnd(x / max(1, elapsed) * r.days)}."))
            }
        }
        val an = anomalies(snap, r)
        an.firstOrNull()?.let {
            out.add(AppAlert(AlertLevel.WARN, "Khoản chi bất thường: ${it.tx.note}", "${DateUtils.fmtVnd(it.tx.amount)}, gấp ${(it.tx.amount / it.meanCat).let { r -> String.format("%.1f", r) }}x mức thường."))
        }
        if (out.isEmpty()) out.add(AppAlert(AlertLevel.GOOD, "Mọi thứ đang ổn", "Không có cảnh báo bất thường trong kỳ này."))
        return out.sortedBy { it.level.ordinal }.take(8)
    }

    private fun itBudgetScaled(monthly: Long, type: PeriodType): Double = monthly * type.monthFactor

    fun buildAdvice(snap: LedgerSnapshot): List<AppAlert> {
        val out = mutableListOf<AppAlert>()
        val base = baseIncome(snap)
        val exp = snap.categories.filter { it.type == "expense" }.map { it to categoryMonthly60(snap, it.id) }.filter { it.second > 0 }
        val varM = exp.sumOf { it.second }
        val fixM = fixedMonthly(snap)
        val totM = varM + fixM

        if (base > 0) {
            val rate = (base - totM) / base
            when {
                rate < 0 -> out.add(AppAlert(AlertLevel.BAD, "Chi ước tính đang vượt thu nhập", "Chi ~${DateUtils.fmtVnd(totM)}/tháng so với thu ~${DateUtils.fmtVnd(base)}."))
                rate < 0.1 -> out.add(AppAlert(AlertLevel.WARN, "Tỷ lệ tiết kiệm còn mỏng (${(rate * 100).roundToInt()}%)", "Khuyến nghị giữ mức ≥ 20% thu nhập."))
                rate >= 0.2 -> out.add(AppAlert(AlertLevel.GOOD, "Tỷ lệ tiết kiệm tốt (${(rate * 100).roundToInt()}%)", "Phù hợp để đẩy mạnh các mục tiêu tích lũy."))
            }
            if (fixM / base > 0.6) {
                out.add(AppAlert(AlertLevel.WARN, "Chi cố định chiếm >60% thu nhập", "Hiện chiếm ${(fixM / base * 100).roundToInt()}%, nên rà soát lại các khoản cố định."))
            }
        }
        val (mlTotal, mlCats, modelMeta) = ForecastEngine.mlNext30(snap)
        if (mlTotal > 0) {
            val mlMonth = mlTotal + fixM
            val fitStr = modelMeta.second?.let { " · khớp ~$it%" } ?: ""
            out.add(AppAlert(AlertLevel.INFO, "Dự báo v4: chi biến đổi 30 ngày tới ~${DateUtils.fmtVnd(mlTotal)}", "${modelMeta.first}$fitStr · tổng gồm cố định ~${DateUtils.fmtVnd(mlMonth)}."))
            if (snap.settings.limit > 0 && mlMonth > snap.settings.limit) {
                out.add(AppAlert(AlertLevel.BAD, "Tháng tới có nguy cơ vượt hạn mức tổng", "Dự báo ~${DateUtils.fmtVnd(mlMonth)} / ${DateUtils.fmtVnd(snap.settings.limit)}.", actionLabel = "Áp dụng hạn mức thông minh", actionId = "smart_apply"))
            }
            mlCats.firstOrNull()?.let { top ->
                out.add(AppAlert(AlertLevel.INFO, "${top.name} dự kiến ~${DateUtils.fmtVnd(top.total)} trong 30 ngày tới", "Ước tính riêng theo chu kỳ thứ & tuần của danh mục."))
            }
        }
        if (varM > 0) {
            val top = exp.maxByOrNull { it.second }
            if (top != null && top.second / varM > 0.3) {
                val capVal = ((top.second * 0.9 / 1000.0).roundToLong()) * 1000L
                out.add(AppAlert(AlertLevel.WARN, "${top.first.name} chiếm ${(top.second / varM * 100).roundToInt()}% chi biến đổi", "Trung bình ~${DateUtils.fmtVnd(top.second)}/tháng. Gợi ý đặt hạn mức ${DateUtils.fmtVnd(capVal)}.", actionLabel = "Đặt hạn mức", actionId = "bud:${top.first.id}:$capVal"))
            }
        }
        if (snap.goals.none { it.goalType == "emergency" && it.target > 0 } && totM > 0) {
            out.add(AppAlert(AlertLevel.INFO, "Chưa có quỹ dự phòng", "Nên tạo quỹ dự phòng tương đương 3 tháng chi (~${DateUtils.fmtVnd(totM * 3)})."))
        }
        if (out.isEmpty()) out.add(AppAlert(AlertLevel.GOOD, "Tài chính ổn định", "Tiếp tục ghi chép đều đặn để thuật toán v4 dự báo chính xác hơn."))
        return out.sortedBy { it.level.ordinal }.take(10)
    }

    fun buildReminders(snap: LedgerSnapshot): List<AppAlert> {
        val tStr = DateUtils.today()
        val dismissed = snap.settings.dismissedKeys.toSet()
        val out = mutableListOf<AppAlert>()

        if (snap.settings.dayLimit > 0) {
            val sp = todaySpent(snap)
            if (sp > snap.settings.dayLimit) {
                out.add(AppAlert(AlertLevel.BAD, "Đã vượt hạn mức chi hôm nay", "Đã chi ${DateUtils.fmtVnd(sp)} / ${DateUtils.fmtVnd(snap.settings.dayLimit)}.", dismissKey = "dl|$tStr"))
            }
        }
        snap.wallets.filter { it.kind == "credit" }.forEach { w ->
            val owe = max(0L, -walletBalance(snap, w.id))
            val due = (w.due ?: 0L).toInt()
            if (owe > 0 && due in 1..31) {
                val nd = DateUtils.nextDueDate(due)
                val diff = DateUtils.daysBetween(tStr, nd)
                if (diff <= 7) {
                    out.add(AppAlert(AlertLevel.WARN, "${w.name} đến hạn ${if (diff == 0) "hôm nay" else DateUtils.dmy(nd)}", "Dư nợ hiện tại ${DateUtils.fmtVnd(owe)}.", dismissKey = "cc|${w.id}|$nd"))
                }
            }
        }
        snap.recurring.forEach { r ->
            if (r.next.isNotEmpty()) {
                val diff = DateUtils.daysBetween(tStr, r.next)
                if (diff in 0..3) {
                    val whenTxt = if (diff == 0) "hôm nay" else "sau $diff ngày (${DateUtils.dmy(r.next)})"
                    out.add(AppAlert(if (r.type == "expense") AlertLevel.WARN else AlertLevel.GOOD, "${r.note} $whenTxt", "${DateUtils.fmtVnd(r.amt)} · ${snap.wallets.firstOrNull { it.id == r.wal }?.name ?: ""}", dismissKey = "rc|${r.id}|${r.next}"))
                }
            }
        }
        snap.debts.filter { !it.paid && !it.due.isNullOrBlank() }.forEach { d ->
            val dueStr = d.due!!
            val diff = DateUtils.daysBetween(tStr, dueStr)
            if (diff <= 3) {
                val title = if (d.dir == "lend") "Hẹn thu nợ ${d.name}: ${DateUtils.fmtVnd(d.amt)}" else "Hẹn trả nợ ${d.name}: ${DateUtils.fmtVnd(d.amt)}"
                val sub = if (diff < 0) "Quá hạn ${-diff} ngày" else if (diff == 0) "Hẹn hôm nay" else "Còn $diff ngày (${DateUtils.dmy(dueStr)})"
                out.add(AppAlert(if (d.dir == "lend") AlertLevel.INFO else AlertLevel.BAD, title, sub, dismissKey = "db|${d.id}|$dueStr"))
            }
        }
        return out.filter { it.dismissKey == null || it.dismissKey !in dismissed }
    }

    fun smartLimits(snap: LedgerSnapshot): Pair<List<SmartLimitRow>, Boolean> {
        val tStr = DateUtils.today()
        val base = baseIncome(snap)
        val fixM = fixedMonthly(snap)
        val months = (5 downTo 1).map { DateUtils.periodRange(PeriodType.MONTH, DateUtils.shiftPeriod(PeriodType.MONTH, tStr, -it)) }
        val mlCats = ForecastEngine.mlNext30(snap).second.associateBy { it.id }

        val rawRows = snap.categories.filter { it.type == "expense" && it.id in DefaultSeeds.flexCatIds }.mapNotNull { c ->
            val vals = months.map { sumRange(snap.transactions, it, "expense", c.id) }
            val seen = vals.count { it > 0.0 }
            if (seen < 2) return@mapNotNull null
            val weights = vals.indices.map { 0.75.pow(vals.size - 1 - it) }
            val wSum = weights.sum().coerceAtLeast(1.0)
            val mu = vals.indices.sumOf { vals[it] * weights[it] } / wSum
            val sd = kotlin.math.sqrt(vals.indices.sumOf { weights[it] * (vals[it] - mu).pow(2) } / wSum)
            val cur60 = categoryMonthly60(snap, c.id)
            var sugg = ((mu + 0.5 * sd) / 10_000.0).roundToLong() * 10_000L
            val mlVal = mlCats[c.id]?.total ?: cur60
            if (mlVal > 0) sugg = ((0.45 * sugg + 0.55 * mlVal) / 10_000.0).roundToLong() * 10_000L
            if (sugg <= 0L) null else SmartLimitRow(c, mu, sd, sugg, cur60)
        }
        val tot = rawRows.sumOf { it.suggested.toDouble() }
        val room = if (base > 0) base - fixM - base * 0.2 else null
        val scale = if (room != null && room > 0 && tot > room) room / tot else 1.0
        val finalRows = rawRows.map { r ->
            r.copy(suggested = max(10_000L, ((r.suggested * scale) / 10_000.0).roundToLong() * 10_000L))
        }
        return finalRows to (scale < 1.0)
    }

    fun savingPlans(snap: LedgerSnapshot): List<SavingPlanOption> {
        val base = baseIncome(snap)
        val fixM = fixedMonthly(snap)
        val cats = snap.categories.filter { it.type == "expense" }.map { it to categoryMonthly60(snap, it.id) }
        val defs = listOf("Giữ nguyên" to 0.0, "Cân bằng (-10%)" to 0.10, "Tiết kiệm mạnh (-25%)" to 0.25)
        return defs.map { (name, cut) ->
            val varM = cats.sumOf { (c, m) -> m * if (c.id in DefaultSeeds.flexCatIds) (1.0 - cut) else 1.0 }
            val spendM = varM + fixM
            val save = base - spendM
            val months = if (snap.settings.goal > 0 && save > 0) ceil(snap.settings.goal / save).toInt() else null
            val buds = mutableMapOf<String, Long>()
            cats.forEach { (c, m) ->
                if (c.id in DefaultSeeds.flexCatIds && m > 0) {
                    buds[c.id] = ((m * (1.0 - cut)) / 1000.0).roundToLong() * 1000L
                }
            }
            SavingPlanOption(name, cut, spendM, save, months, buds)
        }
    }

    fun goalSavedTotal(g: SavingsGoal): Long {
        val contribSum = g.contrib.sumOf { (it["amt"] as? Number)?.toLong() ?: 0L }
        return g.saved + contribSum
    }

    fun campaignSteps(c: Campaign): List<CampaignStep> {
        val out = mutableListOf<CampaignStep>()
        if (c.campType == "ladder") {
            for (i in 0 until c.days.toInt()) {
                out.add(CampaignStep(i, DateUtils.addDays(c.start, 7 * i), c.unit * (i + 1)))
            }
        } else {
            val n = max(1, c.days.toInt())
            var acc = 0L
            for (i in 0 until n) {
                val amt = if (i == n - 1) c.target - acc else floor(c.target.toDouble() / n).toLong()
                acc += amt
                out.add(CampaignStep(i, DateUtils.addDays(c.start, i), amt))
            }
        }
        return out
    }
}
