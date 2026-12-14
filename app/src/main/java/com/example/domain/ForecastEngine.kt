package com.example.domain

import com.example.data.model.Category
import com.example.data.model.LedgerSnapshot
import com.example.data.model.TransactionItem
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class DayFlow(
    val date: String,
    val wd: Int,
    val phase: Int,
    val age: Int,
    val e: Double,
    val i: Double,
    val s: Double,
    val cats: Map<String, Double>,
    val baseE: Double = e,
)

data class CategoryForecastSlice(
    val id: String,
    val name: String,
    val color: String,
    val total: Double,
)

data class ModelWeightInfo(
    val name: String,
    val weight: Double,
    val err: Double,
)

data class ForecastModelBundle(
    val name: String,
    val q10: Double,
    val q90: Double,
    val biasRatio: Double,
    val fitPct: Int?,
    val weights: List<ModelWeightInfo>?,
    val note: String,
    val predict: (List<String>) -> List<Double>,
    val catBreakdown: (List<String>) -> List<CategoryForecastSlice>,
)

data class PeriodForecast(
    val elapsed: Int,
    val remain: Int,
    val inc: Double,
    val exp: Double,
    val rate: Double,
    val last14: Double,
    val projExp: Double,
    val remainInc: Double,
    val projBal: Double,
    val low: Double,
    val high: Double,
    val runOutDays: Double?,
    val probNeg: Double,
    val factor: Double,
    val payRem: Double,
    val recExp: Double,
    val recInc: Double,
    val otherTotal: Double,
    val catBreak: List<CategoryForecastSlice>,
    val model: String,
    val weights: List<ModelWeightInfo>?,
    val fitPct: Int?,
    val note: String,
)

data class MonthMlResult(
    val map: Map<String, Double>,
    val allDates: List<String>,
    val futureDates: List<String>,
    val pastDates: List<String>,
    val model: String,
    val note: String,
)

object ForecastEngine {
    private const val GAP_MAX = 14
    private const val AR_L = 7

    fun mean(values: List<Double>): Double =
        if (values.isEmpty()) 0.0 else values.sum() / values.size

    fun sd(values: List<Double>): Double {
        if (values.isEmpty()) return 0.0
        val m = mean(values)
        return sqrt(mean(values.map { (it - m) * (it - m) }))
    }

    fun quantile(values: List<Double>, q: Double): Double {
        if (values.isEmpty()) return 0.0
        val s = values.sorted()
        val pos = (s.size - 1) * q
        val lo = floor(pos).toInt()
        val hi = kotlin.math.ceil(pos).toInt()
        return if (lo == hi) s[lo] else s[lo] + (s[hi] - s[lo]) * (pos - lo)
    }

    private fun dot(a: DoubleArray, b: DoubleArray): Double {
        var s = 0.0
        for (i in a.indices) s += a[i] * b[i]
        return s
    }

    fun dayFlows(tx: List<TransactionItem>, days: Int): List<DayFlow> {
        val tStr = DateUtils.today()
        val start = DateUtils.addDays(tStr, -(days - 1))
        val expMap = mutableMapOf<String, Double>()
        val incMap = mutableMapOf<String, Double>()
        val salMap = mutableMapOf<String, Double>()
        val catMaps = mutableMapOf<String, MutableMap<String, Double>>()

        for (t in tx) {
            if (t.type == "transfer" || t.date < start || t.date > tStr) continue
            if (t.why.any { it == "định kỳ" || it == "lãi đáo hạn" || it == "đối soát" }) continue
            val amt = t.amount.toDouble()
            when {
                t.type == "expense" -> {
                    expMap[t.date] = (expMap[t.date] ?: 0.0) + amt
                    val cm = catMaps.getOrPut(t.date) { mutableMapOf() }
                    cm[t.cat] = (cm[t.cat] ?: 0.0) + amt
                }
                t.cat == "luong" -> salMap[t.date] = (salMap[t.date] ?: 0.0) + amt
                else -> incMap[t.date] = (incMap[t.date] ?: 0.0) + amt
            }
        }

        val out = ArrayList<DayFlow>(days)
        for (i in (days - 1) downTo 0) {
            val d = DateUtils.addDays(tStr, -i)
            out.add(
                DayFlow(
                    date = d,
                    wd = DateUtils.weekdayMon0(d),
                    phase = DateUtils.monthPhase(d),
                    age = i,
                    e = expMap[d] ?: 0.0,
                    i = incMap[d] ?: 0.0,
                    s = salMap[d] ?: 0.0,
                    cats = catMaps[d] ?: emptyMap(),
                )
            )
        }
        return out
    }

    fun activeFlows(flows: List<DayFlow>): List<DayFlow> {
        val out = mutableListOf<DayFlow>()
        val run = mutableListOf<DayFlow>()
        fun flushRun() {
            if (run.size <= GAP_MAX) out.addAll(run)
            run.clear()
        }
        for (f in flows) {
            if (f.e == 0.0 && f.i == 0.0 && f.s == 0.0) run.add(f)
            else {
                flushRun()
                out.add(f)
            }
        }
        flushRun()
        return out.mapIndexed { idx, f -> f.copy(age = out.size - 1 - idx) }
    }

    private data class SpikeResult(val clean: List<DayFlow>, val spikeDaily: Double)

    private fun separateSpikes(flows: List<DayFlow>): SpikeResult {
        val pos = flows.map { it.e }.filter { it > 0.0 }
        if (pos.size < 10) return SpikeResult(flows.map { it.copy(baseE = it.e) }, 0.0)
        val capVal = max(quantile(pos, 0.92), mean(pos) * 2.2)
        var spikeSum = 0.0
        var wSum = 0.0
        val clean = flows.map { f ->
            val w = 0.5.pow(f.age / 45.0)
            val excess = max(0.0, f.e - capVal)
            spikeSum += excess * w
            wSum += w
            f.copy(baseE = min(f.e, capVal))
        }
        return SpikeResult(clean, if (wSum > 0.0) spikeSum / wSum else 0.0)
    }

    fun buildPools(flows: List<DayFlow>): DoubleArray {
        val tot = DoubleArray(7)
        val sum = DoubleArray(7)
        var ws = 0.0
        var es = 0.0
        for (f in flows) {
            val w = 0.5.pow(f.age / 24.0)
            tot[f.wd] += w
            sum[f.wd] += f.baseE * w
            ws += w
            es += f.baseE * w
        }
        val overall = if (ws > 0.0) es / ws else 0.0
        return DoubleArray(7) { wd -> if (tot[wd] > 0.0) sum[wd] / tot[wd] else overall }
    }

    private fun gaussSolve(A: Array<DoubleArray>, b: DoubleArray): DoubleArray {
        val n = b.size
        val M = Array(n) { r -> DoubleArray(n + 1) { c -> if (c < n) A[r][c] else b[r] } }
        for (c in 0 until n) {
            var p = c
            for (r in (c + 1) until n) {
                if (abs(M[r][c]) > abs(M[p][c])) p = r
            }
            val tmp = M[c]; M[c] = M[p]; M[p] = tmp
            val pv = if (abs(M[c][c]) > 1e-12) M[c][c] else 1e-12
            for (r in (c + 1) until n) {
                val f = M[r][c] / pv
                if (f != 0.0) {
                    for (k in c..n) M[r][k] -= f * M[c][k]
                }
            }
        }
        val x = DoubleArray(n)
        for (i in (n - 1) downTo 0) {
            var s = M[i][n]
            for (k in (i + 1) until n) s -= M[i][k] * x[k]
            x[i] = s / (if (abs(M[i][i]) > 1e-12) M[i][i] else 1e-12)
        }
        return x
    }

    private fun ridge(X: List<DoubleArray>, Y: List<Double>, lam: Double): DoubleArray {
        val p = X[0].size
        val A = Array(p) { DoubleArray(p) }
        val b = DoubleArray(p)
        X.forEachIndexed { r, row ->
            for (i in 0 until p) {
                b[i] += row[i] * Y[r]
                for (j in 0 until p) A[i][j] += row[i] * row[j]
            }
        }
        for (i in 0 until p) A[i][i] += lam
        return gaussSolve(A, b)
    }

    private fun fitHurdle(flows: List<DayFlow>): (List<String>) -> List<Double> {
        val (clean, spikeDaily) = separateSpikes(flows)
        var wAll = 0.0; var pAll = 0.0; var amtAll = 0.0; var amtWAll = 0.0
        val wdW = DoubleArray(7); val wdPw = DoubleArray(7); val wdAw = DoubleArray(7); val wdAs = DoubleArray(7)
        val cW = DoubleArray(21); val cPw = DoubleArray(21); val cAw = DoubleArray(21); val cAs = DoubleArray(21)

        for (f in clean) {
            val v = f.baseE
            val w = 0.5.pow(f.age / 28.0)
            val hit = if (v > 0.0) 1.0 else 0.0
            val idx = f.wd * 3 + f.phase
            wAll += w; pAll += hit * w
            if (v > 0.0) { amtAll += v * w; amtWAll += w }
            wdW[f.wd] += w; wdPw[f.wd] += hit * w
            if (v > 0.0) { wdAw[f.wd] += w; wdAs[f.wd] += v * w }
            cW[idx] += w; cPw[idx] += hit * w
            if (v > 0.0) { cAw[idx] += w; cAs[idx] += v * w }
        }
        val baseP = if (wAll > 0.0) pAll / wAll else 0.5
        val baseAmt = if (amtWAll > 0.0) amtAll / amtWAll else 0.0

        return { ds ->
            ds.map { d ->
                val wd = DateUtils.weekdayMon0(d)
                val ph = DateUtils.monthPhase(d)
                val idx = wd * 3 + ph
                val pWd = if (wdW[wd] > 0) (wdPw[wd] + 2.0 * baseP) / (wdW[wd] + 2.0) else baseP
                val aWd = if (wdAw[wd] > 0) (wdAs[wd] + 1.5 * baseAmt) / (wdAw[wd] + 1.5) else baseAmt
                val pCell = if (cW[idx] > 0) (cPw[idx] + 2.5 * pWd) / (cW[idx] + 2.5) else pWd
                val aCell = if (cAw[idx] > 0) (cAs[idx] + 2.0 * aWd) / (cAw[idx] + 2.0) else aWd
                max(0.0, pCell * aCell + spikeDaily)
            }
        }
    }

    private fun fitAdaptiveHW(flows: List<DayFlow>): (List<String>) -> List<Double> {
        val (clean, spikeDaily) = separateSpikes(flows)
        val vals = clean.map { it.baseE }
        val overall = max(1.0, mean(vals))
        val wdMult = DoubleArray(7) { w ->
            val sub = clean.filter { it.wd == w }.map { it.baseE }
            if (sub.isNotEmpty()) min(2.4, max(0.25, (mean(sub) + 0.3 * overall) / (1.3 * overall))) else 1.0
        }
        val phMult = DoubleArray(3) { ph ->
            val sub = clean.filter { it.phase == ph }.map { it.baseE }
            if (sub.isNotEmpty()) min(1.6, max(0.55, (mean(sub) + 0.5 * overall) / (1.5 * overall))) else 1.0
        }
        var level = mean(vals.take(min(14, vals.size))).let { if (it > 0) it else overall }
        var trend = 0.0
        val alpha = 0.14; val beta = 0.03; val phi = 0.88
        for (f in clean) {
            val season = wdMult[f.wd] * phMult[f.phase]
            val des = f.baseE / max(0.2, season)
            val prev = level
            level = alpha * des + (1.0 - alpha) * (level + phi * trend)
            trend = beta * (level - prev) + (1.0 - beta) * phi * trend
        }
        return { ds ->
            ds.mapIndexed { h, d ->
                val damp = phi * (1.0 - phi.pow(h + 1)) / (1.0 - phi)
                val baseLevel = max(0.0, level + damp * trend)
                val season = wdMult[DateUtils.weekdayMon0(d)] * phMult[DateUtils.monthPhase(d)]
                max(0.0, baseLevel * season + spikeDaily)
            }
        }
    }

    private fun sqrtArFeat(hist: List<Double>, d: String): DoubleArray {
        val l = hist.size
        val x = DoubleArray(1 + AR_L + 2 + 7 + 2)
        var p = 0
        x[p++] = 1.0
        for (j in 1..AR_L) x[p++] = if (l - j >= 0) hist[l - j] else 0.0
        x[p++] = if (l > 0) mean(hist.takeLast(7)) else 0.0
        x[p++] = if (l > 0) mean(hist.takeLast(14)) else 0.0
        val wd = DateUtils.weekdayMon0(d)
        for (k in 0..6) x[p++] = if (k == wd) 1.0 else 0.0
        val ph = DateUtils.monthPhase(d)
        x[p++] = if (ph == 0) 1.0 else 0.0
        x[p] = if (ph == 2) 1.0 else 0.0
        return x
    }

    private fun fitSqrtAR(flows: List<DayFlow>): (List<String>) -> List<Double> {
        val (clean, spikeDaily) = separateSpikes(flows)
        val sq = clean.map { sqrt(it.baseE) }
        if (sq.size <= AR_L + 4) {
            val m = mean(clean.map { it.e })
            return { ds -> ds.map { m } }
        }
        val X = mutableListOf<DoubleArray>()
        val Y = mutableListOf<Double>()
        for (j in AR_L until sq.size) {
            X.add(sqrtArFeat(sq.subList(0, j), clean[j].date))
            Y.add(sq[j])
        }
        val beta = ridge(X, Y, 4.0)
        val resVar = mean(Y.mapIndexed { i, y -> val r = y - dot(X[i], beta); r * r })
        return { ds ->
            val hist = sq.toMutableList()
            ds.map { d ->
                val z = max(0.0, dot(sqrtArFeat(hist, d), beta))
                hist.add(z)
                max(0.0, z * z + resVar * 0.65 + spikeDaily)
            }
        }
    }

    private class CatModelEntry(
        val id: String,
        val name: String,
        val color: String,
        val fn: (List<String>) -> List<Double>,
    )

    private fun fitCategoryModels(flows: List<DayFlow>, categories: List<Category>): List<CatModelEntry> {
        return categories.filter { it.type == "expense" }.map { c ->
            val raw = flows.map { it.copy(e = it.cats[c.id] ?: 0.0) }
            val tot = raw.sumOf { it.e }
            if (tot <= 0.0) {
                CatModelEntry(c.id, c.name, c.color) { ds -> ds.map { 0.0 } }
            } else {
                val (clean, spikeDaily) = separateSpikes(raw)
                var wSum = 0.0; var eSum = 0.0
                val wdW = DoubleArray(7); val wdS = DoubleArray(7)
                for (f in clean) {
                    val w = 0.5.pow(f.age / 25.0)
                    wSum += w; eSum += f.baseE * w
                    wdW[f.wd] += w; wdS[f.wd] += f.baseE * w
                }
                val avg = if (wSum > 0) eSum / wSum else 0.0
                var ewma = avg
                for (f in clean.takeLast(21)) ewma = 0.12 * f.baseE + 0.88 * ewma
                val ratio = if (avg > 0) min(1.5, max(0.5, ewma / avg)) else 1.0
                CatModelEntry(c.id, c.name, c.color) { ds ->
                    ds.map { d ->
                        val wd = DateUtils.weekdayMon0(d)
                        val wdMean = if (wdW[wd] > 0) (wdS[wd] + 2.0 * avg) / (wdW[wd] + 2.0) else avg
                        max(0.0, wdMean * ratio + spikeDaily)
                    }
                }
            }
        }
    }

    fun buildModels(snap: LedgerSnapshot): ForecastModelBundle {
        val flows = activeFlows(dayFlows(snap.transactions, 180))
        if (flows.size < 14) {
            val pools = buildPools(flows)
            val (_, spikeDaily) = separateSpikes(flows)
            val predict: (List<String>) -> List<Double> = { ds -> ds.map { pools[DateUtils.weekdayMon0(it)] + spikeDaily } }
            val res = flows.map { it.e - (pools[it.wd] + spikeDaily) }
            val catModels = fitCategoryModels(flows, snap.categories)
            return ForecastModelBundle(
                name = "Trung bình trọng số theo thứ",
                q10 = quantile(res, 0.10),
                q90 = quantile(res, 0.90),
                biasRatio = 1.0,
                fitPct = null,
                weights = null,
                note = "Dữ liệu dưới 14 ngày, đang dùng trung bình trọng số theo thứ.",
                predict = predict,
                catBreakdown = { ds ->
                    catModels.map { cm -> CategoryForecastSlice(cm.id, cm.name, cm.color, cm.fn(ds).sum()) }
                        .filter { it.total > 0.0 }.sortedByDescending { it.total }
                },
            )
        }

        val h = min(30, max(7, flows.size / 3))
        val train = flows.dropLast(h)
        val test = flows.takeLast(h)
        val testDates = test.map { it.date }
        val actualSum = test.sumOf { it.e }

        val fitters: List<Pair<String, (List<DayFlow>) -> (List<String>) -> List<Double>>> = listOf(
            "Hurdle 2 phần" to ::fitHurdle,
            "Holt-Winters thích ứng" to ::fitAdaptiveHW,
            "Hồi quy Sqrt-AR(7)" to ::fitSqrtAR,
            "Tổng hợp theo danh mục" to { fl ->
                val cms = fitCategoryModels(fl, snap.categories)
                val fn: (List<String>) -> List<Double> = { ds ->
                    val per = cms.map { it.fn(ds) }
                    ds.indices.map { j -> per.sumOf { it[j] } }
                }
                fn
            },
        )

        val preds = fitters.map { it.second(train)(testDates) }
        val errs = fitters.mapIndexed { i, _ ->
            val p = preds[i]
            val dailyMae = mean(test.mapIndexed { j, f -> abs(p[j] - f.e) })
            val cumErr = abs(p.sum() - actualSum) / h
            0.55 * dailyMae + 0.45 * cumErr
        }

        val inv = errs.map { 1.0 / max(100.0, it).pow(2.0) }
        val wSum = inv.sum()
        val W = inv.map { it / wSum }
        val ensPred = testDates.indices.map { j -> fitters.indices.sumOf { i -> W[i] * preds[i][j] } }
        val ensDailyMae = mean(test.mapIndexed { j, f -> abs(ensPred[j] - f.e) })
        val ensErr = 0.55 * ensDailyMae + 0.45 * (abs(ensPred.sum() - actualSum) / h)

        val bestIdx = errs.indices.minByOrNull { errs[it] } ?: 0
        val useEns = ensErr <= errs[bestIdx] * 1.03
        val chosenName = if (useEns) "Tổ hợp v4 (Ensemble)" else fitters[bestIdx].first
        val chosenPred = if (useEns) ensPred else preds[bestIdx]
        val chosenSum = chosenPred.sum()

        var biasRatio = 1.0
        if (chosenSum > 0.0 && actualSum > 0.0) {
            val rawRatio = actualSum / chosenSum
            biasRatio = min(1.30, max(0.75, 0.65 * rawRatio + 0.35))
        }
        val calPred = chosenPred.map { it * biasRatio }
        val res = test.mapIndexed { j, f -> f.e - calPred[j] }
        val q10 = quantile(res, 0.10)
        val q90 = quantile(res, 0.90)
        val fitPct = if (actualSum > 0.0) {
            max(0, min(99, ((1.0 - abs(calPred.sum() - actualSum) / actualSum) * 100.0).roundToInt()))
        } else null

        val finals = fitters.map { it.second(flows) }
        val finalCatModels = fitCategoryModels(flows, snap.categories)

        return ForecastModelBundle(
            name = chosenName,
            q10 = q10,
            q90 = q90,
            biasRatio = biasRatio,
            fitPct = fitPct,
            weights = fitters.mapIndexed { i, f -> ModelWeightInfo(f.first, W[i], errs[i]) },
            note = "",
            predict = { ds ->
                val base = if (useEns) {
                    val per = finals.map { it(ds) }
                    ds.indices.map { j -> finals.indices.sumOf { i -> W[i] * per[i][j] } }
                } else finals[bestIdx](ds)
                base.map { max(0.0, it * biasRatio) }
            },
            catBreakdown = { ds ->
                finalCatModels.map { cm ->
                    CategoryForecastSlice(cm.id, cm.name, cm.color, cm.fn(ds).sum() * biasRatio)
                }.filter { it.total > 0.0 }.sortedByDescending { it.total }
            },
        )
    }

    fun payInfo(tx: List<TransactionItem>): Pair<Int, Long>? {
        val monthly = mutableMapOf<String, Pair<Int, Long>>()
        for (t in tx) {
            if (t.type != "income" || t.cat != "luong" || t.why.contains("định kỳ")) continue
            val ym = t.date.take(7)
            val prev = monthly[ym]
            if (prev == null || t.amount > prev.second) {
                monthly[ym] = (t.date.substring(8, 10).toIntOrNull() ?: 5) to t.amount
            }
        }
        val keys = monthly.keys.sorted().takeLast(4)
        if (keys.size < 2) return null
        val days = keys.map { monthly[it]!!.first }.sorted()
        val amts = keys.map { monthly[it]!!.second }.sorted()
        return days[days.size / 2] to amts[amts.size / 2]
    }

    private fun payRemaining(snap: LedgerSnapshot, r: PeriodRange): Double {
        val pi = payInfo(snap.transactions) ?: return 0.0
        val receivedMonths = snap.transactions
            .filter { it.type == "income" && it.cat == "luong" && !it.why.contains("định kỳ") }
            .map { it.date.take(7) }.toSet()
        val tStr = DateUtils.today()
        val tCal = DateUtils.parseDate(tStr)
        val endCal = DateUtils.parseDate(r.end)
        var y = tCal.get(java.util.Calendar.YEAR)
        var m = tCal.get(java.util.Calendar.MONTH)
        var sum = 0.0
        while (true) {
            val curMonthStart = DateUtils.monthDate(y, m, 1)
            if (curMonthStart > r.end) break
            val ym = curMonthStart.take(7)
            val payDate = DateUtils.monthDate(y, m, pi.first)
            if (payDate > tStr && payDate <= r.end && ym !in receivedMonths) sum += pi.second
            m++
            if (m >= 12) { m = 0; y++ }
            if (y > endCal.get(java.util.Calendar.YEAR) + 1) break
        }
        return sum
    }

    private fun recurFuture(snap: LedgerSnapshot, end: String): Pair<Double, Double> {
        val tStr = DateUtils.today()
        var exp = 0.0
        var inc = 0.0
        for (r in snap.recurring) {
            var d = r.next
            var g = 0
            while (d.isNotEmpty() && d <= end && g++ < 60) {
                if (d > tStr) {
                    if (r.type == "expense") exp += r.amt else inc += r.amt
                }
                val cal = DateUtils.parseDate(d)
                d = DateUtils.monthDate(cal.get(java.util.Calendar.YEAR), cal.get(java.util.Calendar.MONTH) + 1, r.day.toInt())
            }
        }
        return exp to inc
    }

    fun forecastPeriod(snap: LedgerSnapshot, type: PeriodType, anchor: String): PeriodForecast? {
        val r = DateUtils.periodRange(type, anchor)
        val tStr = DateUtils.today()
        if (tStr < r.start || tStr > r.end) return null

        val elapsed = DateUtils.daysBetween(r.start, tStr) + 1
        val remain = r.days - elapsed
        val inc = FinanceAnalytics.sumRange(snap.transactions, r, "income")
        val exp = FinanceAnalytics.sumRange(snap.transactions, r, "expense")

        val flows90 = dayFlows(snap.transactions, 90)
        val pools = buildPools(activeFlows(flows90))
        val elapsedDates = (0 until elapsed).map { DateUtils.addDays(r.start, it) }
        val remDates = (1..remain).map { DateUtils.addDays(tStr, it) }

        val actVar = snap.transactions.filter {
            it.type == "expense" && it.date >= r.start && it.date <= tStr &&
                !it.why.any { w -> w == "định kỳ" || w == "đối soát" }
        }.sumOf { it.amount.toDouble() }
        val exp0 = elapsedDates.sumOf { pools[DateUtils.weekdayMon0(it)] }
        val factor = if (elapsedDates.size < 3 || exp0 <= 0.0) 1.0 else {
            val s = min(0.65, elapsedDates.size / 18.0)
            min(1.45, max(0.65, 1.0 + s * (actVar / exp0 - 1.0)))
        }

        val models = buildModels(snap)
        val path = if (remDates.isNotEmpty()) models.predict(remDates).map { it * factor } else emptyList()
        val catBreak = if (remDates.isNotEmpty()) models.catBreakdown(remDates).map { it.copy(total = it.total * factor) } else emptyList()
        val baseVar = path.sum()
        val (recExp, recInc) = recurFuture(snap, r.end)
        val payRem = payRemaining(snap, r)
        val otherTotal = mean(flows90.map { it.i }) * remain
        val remainInc = payRem + recInc + otherTotal
        val remainExp = baseVar + recExp

        val spreadLow = abs(models.q10) * sqrt(max(1, remain).toDouble())
        val spreadHigh = abs(models.q90) * sqrt(max(1, remain).toDouble())
        val expLow = max(0.0, baseVar - spreadLow) + recExp
        val expHigh = baseVar + spreadHigh + recExp

        val balAvail = FinanceAnalytics.balAt(snap, tStr) - FinanceAnalytics.lockedDeposit(snap)
        val projBal = balAvail + remainInc - remainExp
        val low = balAvail + remainInc - expHigh
        val high = balAvail + remainInc - expLow
        val sdTot = max(1.0, (expHigh - expLow) / 2.56)
        val zNeg = -projBal / sdTot
        val probNeg = if (remain == 0) (if (balAvail < 0) 1.0 else 0.0)
        else min(0.99, max(0.01, 1.0 / (1.0 + exp(-1.7 * zNeg))))

        val burn = if (remain > 0) (remainExp - remainInc) / remain else 0.0
        val runOutDays = if (burn > 0) (if (balAvail <= 0) 0.0 else balAvail / burn) else null
        val last14 = mean(flows90.takeLast(14).map { it.e })

        return PeriodForecast(
            elapsed = elapsed,
            remain = remain,
            inc = inc,
            exp = exp,
            rate = if (remain > 0) baseVar / remain else 0.0,
            last14 = last14,
            projExp = exp + remainExp,
            remainInc = remainInc,
            projBal = projBal,
            low = low,
            high = high,
            runOutDays = runOutDays,
            probNeg = probNeg,
            factor = factor,
            payRem = payRem,
            recExp = recExp,
            recInc = recInc,
            otherTotal = otherTotal,
            catBreak = catBreak,
            model = models.name,
            weights = models.weights,
            fitPct = models.fitPct,
            note = models.note,
        )
    }

    fun mlNext30(snap: LedgerSnapshot): Triple<Double, List<CategoryForecastSlice>, Pair<String, Int?>> {
        val tStr = DateUtils.today()
        val ds = (1..30).map { DateUtils.addDays(tStr, it) }
        val m = buildModels(snap)
        return Triple(m.predict(ds).sum(), m.catBreakdown(ds), m.name to m.fitPct)
    }

    fun monthML(snap: LedgerSnapshot, ym: String): MonthMlResult {
        val parts = ym.split("-")
        val y = parts[0].toInt()
        val m = parts[1].toInt()
        val start = DateUtils.monthDate(y, m - 1, 1)
        val cal = DateUtils.parseDate(start)
        val dim = cal.getActualMaximum(java.util.Calendar.DAY_OF_MONTH)
        val tStr = DateUtils.today()
        val all = (1..dim).map { DateUtils.monthDate(y, m - 1, it) }
        val future = all.filter { it > tStr }
        val past = all.filter { it <= tStr }
        val models = buildModels(snap)
        val map = mutableMapOf<String, Double>()
        if (future.isNotEmpty()) {
            val p = models.predict(future)
            future.forEachIndexed { idx, d -> map[d] = p[idx] }
        }
        if (past.isNotEmpty()) {
            val flows = activeFlows(dayFlows(snap.transactions, 180))
            val before = flows.filter { it.date < start }
            val p = if (before.size >= 14) {
                fitHurdle(before.mapIndexed { idx, f -> f.copy(age = before.size - 1 - idx) })(past)
            } else {
                val pools = buildPools(flows.filter { it.date >= start })
                past.map { pools[DateUtils.weekdayMon0(it)] }
            }
            past.forEachIndexed { idx, d -> map[d] = p[idx] * models.biasRatio }
        }
        return MonthMlResult(map, all, future, past, models.name, models.note)
    }
}
