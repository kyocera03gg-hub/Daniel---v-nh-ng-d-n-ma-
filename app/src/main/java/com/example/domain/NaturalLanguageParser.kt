package com.example.domain

import com.example.data.model.Category
import com.example.data.model.TransactionItem
import com.example.data.model.Wallet
import java.util.Calendar
import java.util.Locale
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.roundToLong

data class DraftTransaction(
    val id: String = java.util.UUID.randomUUID().toString(),
    val type: String,
    val amount: Long,
    val date: String,
    val wallet: String,
    val cat: String,
    val note: String,
    val conf: Double,
    val flags: List<String>,
    val why: List<String>,
    val selected: Boolean = true,
    val edited: Boolean = false,
) {
    val needsCheck: Boolean
        get() = flags.isNotEmpty() || conf < 0.7 || amount <= 0L || !DateUtils.isDate(date)
}

data class ParseErrorItem(
    val line: Int,
    val text: String,
    val error: String,
)

data class BulkParseResult(
    val rows: List<DraftTransaction>,
    val errors: List<ParseErrorItem>,
)

object NaturalLanguageParser {
    private val NOISE = setOf(
        "vao", "bang", "luc", "thi", "la", "cho", "mot", "tu", "va", "cua", "tai", "voi", "ngay", "het"
    )
    private val AMT_REGEX = Regex("""(\d{1,3}(?:[.,]\d{3})+|\d+(?:[.,]\d+)?)\s?(d|vnd|dong|k|nghin|ngan|tr|trieu)?(?![a-z0-9])""")
    private val SEP_REGEX = Regex("""^\d{1,3}([.,]\d{3})+$""")
    private val INT_REGEX = Regex("""^\d+$""")

    private class MutableParseState(var orig: String) {
        var norm: String = DateUtils.normalizeVi(orig)
        fun blank(start: Int, length: Int) {
            val spaces = " ".repeat(length)
            orig = orig.substring(0, start) + spaces + orig.substring(start + length)
            norm = norm.substring(0, start) + spaces + norm.substring(start + length)
        }
        fun take(regex: Regex): MatchResult? {
            val m = regex.find(norm) ?: return null
            blank(m.range.first, m.value.length)
            return m
        }
    }

    private fun tokens(s: String): List<String> = s.split(Regex("""[^a-z0-9]+""")).filter { it.isNotEmpty() }

    private fun hasSeq(arr: List<String>, seq: List<String>): Boolean {
        if (seq.isEmpty() || seq.size > arr.size) return false
        for (i in 0..arr.size - seq.size) {
            var ok = true
            for (j in seq.indices) {
                if (arr[i + j] != seq[j]) { ok = false; break }
            }
            if (ok) return true
        }
        return false
    }

    data class CategoryScore(val catId: String, val best: Double, val conf: Double, val why: List<String>)

    fun scoreCategory(type: String, text: String, categories: List<Category>): CategoryScore {
        val normText = DateUtils.normalizeVi(text)
        val toks = tokens(normText)
        var bestCat: Category? = null
        var top = 0.0
        var total = 0.0
        var bestHits = emptyList<String>()

        for (c in categories) {
            if (c.type != type) continue
            var s = 0.0
            val hits = mutableListOf<String>()
            for (kw in c.kw) {
                val kt = kw.trim().split(Regex("""\s+""")).filter { it.isNotEmpty() }
                if (hasSeq(toks, kt)) {
                    s += when {
                        kt.size > 1 -> 1.0 + 0.5 * (kt.size - 1)
                        kw.length <= 2 -> 0.5
                        kw.length == 3 -> 0.8
                        else -> 1.0
                    }
                    hits.add(kw)
                }
            }
            total += s
            if (s > top) {
                top = s
                bestCat = c
                bestHits = hits
            }
        }
        if (bestCat == null || top <= 0.0) {
            return CategoryScore(if (type == "income") "thukhac" else "khac", 0.0, 0.25, emptyList())
        }
        val share = top / maxOf(total, top)
        var conf = min(0.95, 0.35 + 0.6 * share)
        if (top < 1.0) conf = min(conf, 0.6)
        return CategoryScore(bestCat.id, top, (conf * 100).roundToInt() / 100.0, bestHits.take(3))
    }

    private fun mkDate(y: Int, m: Int, d: Int): String? {
        val candidate = String.format(Locale.US, "%04d-%02d-%02d", y, m, d)
        return if (DateUtils.isDate(candidate)) candidate else null
    }

    private data class DateExtraction(val date: String?, val raw: String, val bad: Boolean = false, val fix: String? = null)

    private fun extractDate(st: MutableParseState): DateExtraction? {
        val todayStr = DateUtils.today()
        val now = DateUtils.parseDate(todayStr)
        st.take(Regex("""\bhom kia\b"""))?.let { return DateExtraction(DateUtils.addDays(todayStr, -2), "hôm kia") }
        st.take(Regex("""\bhom qua\b"""))?.let { return DateExtraction(DateUtils.addDays(todayStr, -1), "hôm qua") }
        st.take(Regex("""\bhom nay\b"""))?.let { return DateExtraction(todayStr, "hôm nay") }
        st.take(Regex("""\b(\d{4})-(\d{1,2})-(\d{1,2})\b"""))?.let { m ->
            val d = mkDate(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt())
            return if (d != null) DateExtraction(d, m.value) else DateExtraction(null, m.value, bad = true)
        }
        st.take(Regex("""\b(\d{1,2})[/.\-](\d{1,2})[/.\-](\d{4}|\d{2})\b"""))?.let { m ->
            var y = m.groupValues[3].toInt()
            if (y < 100) y += 2000
            val cy = now.get(Calendar.YEAR)
            val mo = m.groupValues[2].toInt()
            val da = m.groupValues[1].toInt()
            if (y < 2000 || y > cy + 1) {
                val d = mkDate(cy, mo, da)
                return if (d != null) DateExtraction(d, m.value, fix = "năm $y đã đổi thành $cy")
                else DateExtraction(null, m.value, bad = true)
            }
            val d = mkDate(y, mo, da)
            return if (d != null) DateExtraction(d, m.value) else DateExtraction(null, m.value, bad = true)
        }
        st.take(Regex("""\b(\d{1,2})[/\-](\d{1,2})\b"""))?.let { m ->
            val d = mkDate(now.get(Calendar.YEAR), m.groupValues[2].toInt(), m.groupValues[1].toInt())
            return if (d != null) DateExtraction(d, m.value) else DateExtraction(null, m.value, bad = true)
        }
        st.take(Regex("""\bngay (\d{1,2})\b"""))?.let { m ->
            val d = mkDate(now.get(Calendar.YEAR), now.get(Calendar.MONTH) + 1, m.groupValues[1].toInt())
            return if (d != null) DateExtraction(d, m.value) else DateExtraction(null, m.value, bad = true)
        }
        st.take(Regex("""\b(\d{1,2}) ngay truoc\b"""))?.let { m ->
            return DateExtraction(DateUtils.addDays(todayStr, -m.groupValues[1].toInt()), m.value)
        }
        st.take(Regex("""\bthu ([2-7])\b"""))?.let { m ->
            val targetDow = m.groupValues[1].toInt() - 1 // 1..6 -> Mon..Sat
            val curDow = (now.get(Calendar.DAY_OF_WEEK) - 1) // 0=Sun,1=Mon..6=Sat
            val back = (curDow - targetDow + 7) % 7
            return DateExtraction(DateUtils.addDays(todayStr, -back), "thứ ${m.groupValues[1]}")
        }
        st.take(Regex("""\bchu nhat\b|\bcn\b"""))?.let {
            val curDow = now.get(Calendar.DAY_OF_WEEK) - 1
            return DateExtraction(DateUtils.addDays(todayStr, -curDow), "chủ nhật")
        }
        return null
    }

    private data class AmtCand(val start: Int, val len: Int, val value: Long, val unit: String, val sep: Boolean)

    private fun amtVal(num: String, unit: String, sep: Boolean): Long {
        var v = if (sep) num.replace(".", "").replace(",", "").toDoubleOrNull() ?: 0.0
        else num.replace(",", ".").toDoubleOrNull() ?: 0.0
        if (!v.isFinite()) return 0L
        if (unit == "tr" || unit == "trieu") v *= 1_000_000.0
        else if (unit == "k" || unit == "nghin" || unit == "ngan") v *= 1_000.0
        return v.roundToLong()
    }

    private fun amtCands(normText: String): List<AmtCand> = AMT_REGEX.findAll(normText).mapNotNull { m ->
        val num = m.groupValues[1]
        val unit = m.groupValues[2]
        val sep = SEP_REGEX.matches(num)
        if (unit.isEmpty() && !sep && !(INT_REGEX.matches(num) && (num.toLongOrNull() ?: 0L) >= 1000L)) {
            return@mapNotNull null
        }
        AmtCand(m.range.first, m.value.length, amtVal(num, unit, sep), unit, sep)
    }.toList()

    private data class AmountExtraction(val value: Long, val guess: Boolean, val many: Boolean, val hasUnitOrSep: Boolean)

    private fun takeAmount(st: MutableParseState): AmountExtraction? {
        val cands = amtCands(st.norm)
        if (cands.isEmpty()) {
            val m = Regex("""\b(\d{2,3})\b""").find(st.norm) ?: return null
            st.blank(m.range.first, m.value.length)
            return AmountExtraction(m.groupValues[1].toLong() * 1000L, guess = true, many = false, hasUnitOrSep = false)
        }
        val pref = cands.filter { it.unit.isNotEmpty() || it.sep }
        val pool = pref.ifEmpty { cands }
        val best = pool.maxBy { it.value }
        st.blank(best.start, best.len)
        return AmountExtraction(best.value, guess = false, many = pool.size > 1, hasUnitOrSep = best.unit.isNotEmpty() || best.sep)
    }

    private fun hasAmt(p: String): Boolean {
        val st = MutableParseState(p)
        extractDate(st)
        return amtCands(st.norm).isNotEmpty()
    }

    private fun groupPieces(parts: List<String>): List<String>? {
        val out = mutableListOf<String>()
        val carry = mutableListOf<String>()
        for (p in parts) {
            if (hasAmt(p)) {
                out.add((carry + p).joinToString(" "))
                carry.clear()
            } else {
                carry.add(p)
            }
        }
        if (carry.isNotEmpty()) {
            if (out.isNotEmpty()) out[out.lastIndex] = "${out.last()} ${carry.joinToString(" ")}"
            else return null
        }
        return out
    }

    private data class SegmentResult(
        val error: String? = null,
        val explicitDate: Boolean = false,
        val row: DraftTransaction? = null,
    )

    private fun parseSegment(
        raw: String,
        lastDate: String?,
        wallets: List<Wallet>,
        categories: List<Category>,
    ): SegmentResult {
        val st = MutableParseState(raw.replace(Regex("""\s+"""), " ").trim())
        val flags = mutableListOf<String>()
        val why = mutableListOf<String>()
        var date: String? = null
        var explicitDate = false

        val dt = extractDate(st)
        if (dt != null) {
            if (dt.bad) flags.add("ngày không hợp lệ (${dt.raw})")
            else {
                date = dt.date
                explicitDate = true
                why.add("ngày: ${dt.raw}")
                dt.fix?.let { flags.add("$it, hãy kiểm tra") }
            }
        }

        val am = takeAmount(st) ?: return SegmentResult(error = "không thấy số tiền")
        if (am.many) flags.add("nhiều số tiền, đã lấy số lớn nhất")
        if (am.guess) flags.add("không ghi đơn vị, đã hiểu là nghìn")
        if (am.value <= 0L) flags.add("số tiền bằng 0")

        var walletId: String? = null
        for (w in wallets) {
            val wn = DateUtils.normalizeVi(w.name).trim()
            if (wn.length > 1 && st.take(Regex("""\b${Regex.escape(wn)}\b""")) != null) {
                walletId = w.id
                why.add("ví: ${w.name}")
                break
            }
        }
        if (walletId == null) {
            if (st.take(Regex("""\b(ck|chuyen khoan|ngan hang|bank|atm|vcb|tcb|mb|mbbank|bidv|acb|vpbank|techcombank|momo|zalopay)\b""")) != null) {
                walletId = wallets.firstOrNull { it.kind == "bank" }?.id
                why.add("ví: chuyển khoản")
            } else if (st.take(Regex("""\b(tien mat|cash)\b""")) != null) {
                walletId = wallets.firstOrNull { it.kind == "cash" }?.id
                why.add("ví: tiền mặt")
            } else if (st.take(Regex("""\b(the|credit)\b""")) != null) {
                walletId = wallets.firstOrNull { it.kind == "credit" }?.id
                why.add("ví: thẻ tín dụng")
            }
        }
        val finalWallet = walletId ?: wallets.firstOrNull()?.id ?: "w1"

        var explicitType: String? = null
        if (st.take(Regex("""\bchi\b""")) != null) explicitType = "expense"
        else if (st.take(Regex("""\bthu\b""")) != null) explicitType = "income"
        if (Regex("""^\s*\+""").containsMatchIn(st.orig) ||
            Regex("""\+\s?\d[\d.,]*\s?(k|tr|trieu|nghin|ngan)\b""", RegexOption.IGNORE_CASE).containsMatchIn(st.orig)
        ) {
            explicitType = "income"
        }

        var note = st.orig.replace(Regex("""[+|;]"""), " ")
            .split(Regex("""\s+"""))
            .filter { w ->
                val cleaned = DateUtils.normalizeVi(w).replace(Regex("""[^a-z0-9]"""), "")
                w.isNotEmpty() && cleaned !in NOISE
            }
            .joinToString(" ")
        note = note.replace(Regex("""^\d+\s+(ly|coc|cai|phan|hop|chai|goi|dia|to|vien|suat)\b\s*""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""^[\-:.,]+|[\-:.,]+$"""), "")
            .trim()

        val expScore = scoreCategory("expense", note, categories)
        val incScore = scoreCategory("income", note, categories)
        val finalType = explicitType ?: if (incScore.best > expScore.best && incScore.best > 0.0) "income" else "expense"
        val resScore = if (finalType == "income") incScore else expScore
        if (resScore.best <= 0.0) flags.add("chưa đoán được danh mục")
        if (resScore.why.isNotEmpty()) why.add("danh mục: ${resScore.why.joinToString(", ")}")

        val catName = categories.firstOrNull { it.id == resScore.catId }?.name ?: "Khác"
        val finalNote = (note.ifEmpty { catName }).replaceFirstChar {
            if (it.isLowerCase()) it.titlecase(Locale("vi", "VN")) else it.toString()
        }

        val finalDate = when {
            date != null -> date
            lastDate != null -> { why.add("ngày như dòng trên"); lastDate }
            else -> { why.add("thiếu ngày, tạm dùng hôm nay"); DateUtils.today() }
        }

        val amtConf = if (am.guess) 0.55 else if (am.hasUnitOrSep) 0.95 else 0.90
        val conf = (((amtConf + resScore.conf) / 2.0) * 100.0).roundToInt() / 100.0
        return SegmentResult(
            explicitDate = explicitDate,
            row = DraftTransaction(
                type = finalType,
                amount = am.value,
                date = finalDate,
                wallet = finalWallet,
                cat = resScore.catId,
                note = finalNote,
                conf = conf,
                flags = flags,
                why = why,
                selected = true,
            ),
        )
    }

    fun parseBulk(
        text: String,
        wallets: List<Wallet>,
        categories: List<Category>,
        existingTx: List<TransactionItem>,
    ): BulkParseResult {
        val rows = mutableListOf<DraftTransaction>()
        val errs = mutableListOf<ParseErrorItem>()
        var lastDate: String? = null

        text.split(Regex("""\r?\n""")).forEachIndexed { idx, raw ->
            val line = raw.trim()
            if (line.isEmpty()) return@forEachIndexed
            val probe = MutableParseState(line)
            val dd = extractDate(probe)
            if (dd != null && !dd.bad && !Regex("""[a-z0-9]""").containsMatchIn(probe.norm)) {
                lastDate = dd.date
                return@forEachIndexed
            }
            if (!Regex("""\d""").containsMatchIn(line)) {
                if (Regex("""^(stt|ngay|so tien|danh muc|ghi chu|noi dung|thu/chi|vi|date|amount)\b""").containsMatchIn(DateUtils.normalizeVi(line))) {
                    return@forEachIndexed
                }
                errs.add(ParseErrorItem(idx + 1, line, "không thấy số tiền"))
                return@forEachIndexed
            }
            var pieces = listOf(line)
            val parts = line.split(Regex(""";|,(?!\d)""")).map { it.trim() }.filter { it.isNotEmpty() }
            if (parts.size > 1) {
                groupPieces(parts)?.let { pieces = it }
            }
            for (p in pieces) {
                val res = parseSegment(p, lastDate, wallets, categories)
                if (res.error != null || res.row == null) {
                    errs.add(ParseErrorItem(idx + 1, p, res.error ?: "lỗi phân tích"))
                } else {
                    if (res.explicitDate) lastDate = res.row.date
                    rows.add(res.row)
                }
            }
        }

        val finalRows = rows.map { r ->
            val isDup = existingTx.any { it.date == r.date && it.type == r.type && it.amount == r.amount }
            if (isDup) r.copy(flags = r.flags + "có thể đã ghi trước đó", selected = false) else r
        }
        return BulkParseResult(finalRows, errs)
    }
}
