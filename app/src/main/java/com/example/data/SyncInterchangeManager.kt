package com.example.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.util.Base64
import com.example.data.model.Campaign
import com.example.data.model.Category
import com.example.data.model.DebtItem
import com.example.data.model.IdGen
import com.example.data.model.LedgerSettings
import com.example.data.model.LedgerSnapshot
import com.example.data.model.RecurringItem
import com.example.data.model.SavingsGoal
import com.example.data.model.TransactionItem
import com.example.data.model.Wallet
import com.example.domain.DateUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.Inet4Address
import java.util.concurrent.TimeUnit
import java.util.zip.Deflater
import java.util.zip.Inflater

data class LanSyncOutcome(
    val mergedRemote: LedgerSnapshot,
    val remoteWasEmpty: Boolean,
    val pushedAfterMerge: Boolean,
)

object SyncInterchangeManager {
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .writeTimeout(8, TimeUnit.SECONDS)
        .build()

    private val probeClient = OkHttpClient.Builder()
        .connectTimeout(450, TimeUnit.MILLISECONDS)
        .readTimeout(600, TimeUnit.MILLISECONDS)
        .build()

    fun snapshotToWebJson(snap: LedgerSnapshot, daysLimit: Int? = null): JSONObject {
        val fromDate = daysLimit?.let { DateUtils.addDays(DateUtils.today(), -(it - 1)) }
        val budgets = JSONObject()
        snap.categories.forEach { c ->
            if (c.budget > 0L) budgets.put(c.id, c.budget)
        }
        val dismissed = JSONObject()
        snap.settings.dismissedKeys.forEach { k -> dismissed.put(k, System.currentTimeMillis()) }

        val walletsArr = JSONArray()
        snap.wallets.forEach { w ->
            walletsArr.put(
                JSONObject().apply {
                    put("id", w.id)
                    put("name", w.name)
                    put("kind", w.kind)
                    put("open", w.open)
                    w.bank?.let { put("bank", it) }
                    w.tail?.let { put("tail", it) }
                    w.limit?.let { put("limit", it) }
                    w.stmt?.let { put("stmt", it) }
                    w.due?.let { put("due", it) }
                    w.rate?.let { put("rate", it) }
                    w.start?.let { put("start", it) }
                    w.mature?.let { put("mature", it) }
                    w.matured?.let { put("matured", it) }
                    w.lastRecon?.let { put("lastRecon", it) }
                    put("updatedAt", w.updatedAtMillis)
                }
            )
        }

        val catsArr = JSONArray()
        snap.categories.forEach { c ->
            catsArr.put(
                JSONObject().apply {
                    put("id", c.id)
                    put("name", c.name)
                    put("type", c.type)
                    put("color", c.color)
                    put("kw", JSONArray(c.kw))
                    put("updatedAt", c.updatedAtMillis)
                }
            )
        }

        val txArr = JSONArray()
        snap.transactions
            .filter { fromDate == null || it.date >= fromDate }
            .forEach { t ->
                txArr.put(
                    JSONObject().apply {
                        put("id", t.id)
                        put("type", t.type)
                        put("amount", t.amount)
                        put("date", t.date)
                        put("wallet", t.wallet)
                        if (!t.toWallet.isNullOrBlank()) put("toWallet", t.toWallet)
                        put("cat", t.cat)
                        put("note", t.note)
                        if (!t.event.isNullOrBlank()) put("event", t.event)
                        put("conf", t.conf)
                        put("why", JSONArray(t.why))
                        put("ts", t.updatedAtMillis)
                    }
                )
            }

        val debtsArr = JSONArray()
        snap.debts.forEach { d ->
            debtsArr.put(
                JSONObject().apply {
                    put("id", d.id)
                    put("dir", d.dir)
                    put("name", d.name)
                    put("amt", d.amt)
                    if (!d.due.isNullOrBlank()) put("due", d.due)
                    if (!d.note.isNullOrBlank()) put("note", d.note)
                    put("paid", d.paid)
                    put("updatedAt", d.updatedAtMillis)
                }
            )
        }

        val recArr = JSONArray()
        snap.recurring.forEach { r ->
            recArr.put(
                JSONObject().apply {
                    put("id", r.id)
                    put("type", r.type)
                    put("amt", r.amt)
                    put("cat", r.cat)
                    put("wal", r.wal)
                    put("day", r.day)
                    put("note", r.note)
                    put("next", r.next)
                    put("updatedAt", r.updatedAtMillis)
                }
            )
        }

        val goalsArr = JSONArray()
        snap.goals.forEach { g ->
            val contribArr = JSONArray()
            g.contrib.forEach { entry ->
                contribArr.put(
                    JSONObject().apply {
                        put("date", entry["date"]?.toString() ?: "")
                        put("amt", (entry["amt"] as? Number)?.toLong() ?: 0L)
                        put("note", entry["note"]?.toString() ?: "")
                    }
                )
            }
            goalsArr.put(
                JSONObject().apply {
                    put("id", g.id)
                    put("name", g.name)
                    put("type", g.goalType)
                    put("target", g.target)
                    put("saved", g.saved)
                    if (!g.date.isNullOrBlank()) put("date", g.date)
                    put("prio", g.prio)
                    if (!g.note.isNullOrBlank()) put("note", g.note)
                    put("contrib", contribArr)
                    put("updatedAt", g.updatedAtMillis)
                }
            )
        }

        val campArr = JSONArray()
        snap.campaigns.forEach { c ->
            campArr.put(
                JSONObject().apply {
                    put("id", c.id)
                    put("name", c.name)
                    put("type", c.campType)
                    put("target", c.target)
                    put("unit", c.unit)
                    put("days", c.days)
                    put("start", c.start)
                    put("done", JSONObject(c.done))
                    put("updatedAt", c.updatedAtMillis)
                }
            )
        }

        return JSONObject().apply {
            put("v", 4)
            put("wallets", walletsArr)
            put("cats", catsArr)
            put("tx", txArr)
            put("debts", debtsArr)
            put("recurring", recArr)
            put("goals", goalsArr)
            put("campaigns", campArr)
            put("budgets", budgets)
            put("dismissed", dismissed)
            put("limit", snap.settings.limit)
            put("goal", snap.settings.goal)
            put("salary", snap.settings.salary)
            put("dayLimit", snap.settings.dayLimit)
            put("deletedTx", JSONObject())
            put("deletedMeta", JSONObject())
            put("updatedAt", System.currentTimeMillis())
        }
    }

    fun webJsonToSnapshot(rootObj: JSONObject, uid: String = "local"): LedgerSnapshot {
        val state = if (rootObj.has("state") && rootObj.optJSONObject("state") != null) {
            rootObj.getJSONObject("state")
        } else {
            rootObj
        }
        val budgetsObj = state.optJSONObject("budgets") ?: JSONObject()
        val dismissedObj = state.optJSONObject("dismissed") ?: JSONObject()
        val dismissedKeys = mutableListOf<String>()
        dismissedObj.keys().forEach { k -> dismissedKeys.add(k) }

        val settings = LedgerSettings(
            userId = uid,
            limit = state.optLong("limit", 0L).coerceAtLeast(0L),
            goal = state.optLong("goal", 0L).coerceAtLeast(0L),
            salary = state.optLong("salary", 0L).coerceAtLeast(0L),
            dayLimit = state.optLong("dayLimit", 0L).coerceAtLeast(0L),
            dismissedKeys = dismissedKeys.take(500),
        )

        val wallets = mutableListOf<Wallet>()
        val wArr = state.optJSONArray("wallets") ?: JSONArray()
        for (i in 0 until wArr.length()) {
            val o = wArr.optJSONObject(i) ?: continue
            wallets.add(
                Wallet(
                    id = IdGen.sanitizeId(o.optString("id")),
                    userId = uid,
                    name = o.optString("name", "Ví"),
                    kind = o.optString("kind", "cash"),
                    open = o.optLong("open", 0L),
                    bank = o.optString("bank").takeIf { it.isNotEmpty() },
                    tail = o.optString("tail").takeIf { it.isNotEmpty() },
                    limit = if (o.has("limit")) o.optLong("limit", 0L) else null,
                    stmt = if (o.has("stmt")) o.optLong("stmt", 0L) else null,
                    due = if (o.has("due")) o.optLong("due", 0L) else null,
                    rate = if (o.has("rate")) o.optDouble("rate", 0.0) else null,
                    start = o.optString("start").takeIf { it.isNotEmpty() },
                    mature = o.optString("mature").takeIf { it.isNotEmpty() },
                    matured = if (o.has("matured")) o.optBoolean("matured", false) else null,
                    lastRecon = o.optString("lastRecon").takeIf { it.isNotEmpty() },
                )
            )
        }

        val categories = mutableListOf<Category>()
        val cArr = state.optJSONArray("cats") ?: JSONArray()
        for (i in 0 until cArr.length()) {
            val o = cArr.optJSONObject(i) ?: continue
            val cid = IdGen.sanitizeId(o.optString("id"))
            val kwArr = o.optJSONArray("kw") ?: JSONArray()
            val kw = (0 until kwArr.length()).mapNotNull { idx -> kwArr.optString(idx).takeIf { it.isNotBlank() } }
            categories.add(
                Category(
                    id = cid,
                    userId = uid,
                    name = o.optString("name", "Danh mục"),
                    type = o.optString("type", "expense"),
                    color = o.optString("color", "#64748b"),
                    kw = kw,
                    budget = budgetsObj.optLong(cid, 0L).coerceAtLeast(0L),
                )
            )
        }

        val transactions = mutableListOf<TransactionItem>()
        val tArr = state.optJSONArray("tx") ?: JSONArray()
        for (i in 0 until tArr.length()) {
            val o = tArr.optJSONObject(i) ?: continue
            val amt = o.optLong("amount", 0L)
            val date = o.optString("date", "")
            val type = o.optString("type", "")
            if (amt <= 0L || !DateUtils.isDate(date) || type !in setOf("expense", "income", "transfer")) continue
            val whyArr = o.optJSONArray("why") ?: JSONArray()
            val why = (0 until whyArr.length()).mapNotNull { idx -> whyArr.optString(idx).takeIf { it.isNotBlank() } }
            transactions.add(
                TransactionItem(
                    id = IdGen.sanitizeId(o.optString("id")),
                    userId = uid,
                    type = type,
                    amount = amt,
                    date = date,
                    wallet = IdGen.sanitizeId(o.optString("wallet", "w1")),
                    toWallet = o.optString("toWallet").takeIf { it.isNotBlank() }?.let { IdGen.sanitizeId(it) },
                    cat = o.optString("cat", "khac"),
                    note = o.optString("note", ""),
                    event = o.optString("event").takeIf { it.isNotBlank() },
                    conf = o.optDouble("conf", 1.0).coerceIn(0.0, 1.0),
                    why = why,
                )
            )
        }

        val debts = mutableListOf<DebtItem>()
        val dArr = state.optJSONArray("debts") ?: JSONArray()
        for (i in 0 until dArr.length()) {
            val o = dArr.optJSONObject(i) ?: continue
            val amt = o.optLong("amt", 0L)
            if (amt <= 0L) continue
            debts.add(
                DebtItem(
                    id = IdGen.sanitizeId(o.optString("id")),
                    userId = uid,
                    dir = o.optString("dir", "lend"),
                    name = o.optString("name", "Khoản nợ"),
                    amt = amt,
                    due = o.optString("due").takeIf { it.isNotBlank() },
                    note = o.optString("note").takeIf { it.isNotBlank() },
                    paid = o.optBoolean("paid", false),
                )
            )
        }

        val recurring = mutableListOf<RecurringItem>()
        val rArr = state.optJSONArray("recurring") ?: JSONArray()
        for (i in 0 until rArr.length()) {
            val o = rArr.optJSONObject(i) ?: continue
            val amt = o.optLong("amt", 0L)
            if (amt <= 0L) continue
            recurring.add(
                RecurringItem(
                    id = IdGen.sanitizeId(o.optString("id")),
                    userId = uid,
                    type = o.optString("type", "expense"),
                    amt = amt,
                    cat = o.optString("cat", "nha"),
                    wal = IdGen.sanitizeId(o.optString("wal", "w2")),
                    day = o.optLong("day", 1L).coerceIn(1L, 31L),
                    note = o.optString("note", "Định kỳ"),
                    next = o.optString("next", DateUtils.today()),
                )
            )
        }

        val goals = mutableListOf<SavingsGoal>()
        val gArr = state.optJSONArray("goals") ?: JSONArray()
        for (i in 0 until gArr.length()) {
            val o = gArr.optJSONObject(i) ?: continue
            val target = o.optLong("target", 0L)
            if (target <= 0L) continue
            val cList = mutableListOf<Map<String, Any>>()
            val cg = o.optJSONArray("contrib") ?: JSONArray()
            for (j in 0 until cg.length()) {
                val co = cg.optJSONObject(j) ?: continue
                cList.add(
                    mapOf(
                        "date" to co.optString("date", DateUtils.today()),
                        "amt" to co.optLong("amt", 0L),
                        "note" to co.optString("note", ""),
                    )
                )
            }
            goals.add(
                SavingsGoal(
                    id = IdGen.sanitizeId(o.optString("id")),
                    userId = uid,
                    name = o.optString("name", "Mục tiêu"),
                    goalType = o.optString("type", o.optString("goalType", "other")),
                    target = target,
                    saved = o.optLong("saved", 0L).coerceAtLeast(0L),
                    date = o.optString("date").takeIf { it.isNotBlank() },
                    prio = o.optLong("prio", 2L).coerceIn(1L, 3L),
                    note = o.optString("note").takeIf { it.isNotBlank() },
                    contrib = cList,
                )
            )
        }

        val campaigns = mutableListOf<Campaign>()
        val cpArr = state.optJSONArray("campaigns") ?: JSONArray()
        for (i in 0 until cpArr.length()) {
            val o = cpArr.optJSONObject(i) ?: continue
            val doneObj = o.optJSONObject("done") ?: JSONObject()
            val doneMap = mutableMapOf<String, String>()
            doneObj.keys().forEach { k -> doneMap[k] = doneObj.optString(k, DateUtils.today()) }
            campaigns.add(
                Campaign(
                    id = IdGen.sanitizeId(o.optString("id")),
                    userId = uid,
                    name = o.optString("name", "Chiến dịch"),
                    campType = o.optString("type", o.optString("campType", "goal")),
                    target = o.optLong("target", 0L).coerceAtLeast(0L),
                    unit = o.optLong("unit", 0L).coerceAtLeast(0L),
                    days = o.optLong("days", 30L).coerceIn(1L, 3660L),
                    start = o.optString("start", DateUtils.today()),
                    done = doneMap,
                )
            )
        }

        return LedgerSnapshot(
            settings = settings,
            wallets = wallets,
            categories = categories,
            transactions = transactions,
            debts = debts,
            recurring = recurring,
            goals = goals,
            campaigns = campaigns,
        )
    }

    fun packSyncCode(snap: LedgerSnapshot, daysLimit: Int? = 30): String {
        val raw = snapshotToWebJson(snap, daysLimit).toString().toByteArray(Charsets.UTF_8)
        val deflater = Deflater(Deflater.DEFAULT_COMPRESSION, true)
        deflater.setInput(raw)
        deflater.finish()
        val bos = ByteArrayOutputStream(raw.size)
        val buf = ByteArray(4096)
        while (!deflater.finished()) {
            val count = deflater.deflate(buf)
            bos.write(buf, 0, count)
        }
        deflater.end()
        val b64 = Base64.encodeToString(bos.toByteArray(), Base64.NO_WRAP)
        return "STC4Z:$b64"
    }

    fun unpackSyncCode(rawInput: String, uid: String): LedgerSnapshot {
        val trimmed = rawInput.trim()
        val jsonStr = when {
            trimmed.startsWith("STC4Z:") -> {
                val compressed = Base64.decode(trimmed.removePrefix("STC4Z:").trim(), Base64.DEFAULT)
                val inflater = Inflater(true)
                inflater.setInput(compressed)
                val bos = ByteArrayOutputStream()
                val buf = ByteArray(4096)
                while (!inflater.finished()) {
                    val count = inflater.inflate(buf)
                    if (count == 0 && inflater.needsInput()) break
                    bos.write(buf, 0, count)
                }
                inflater.end()
                String(bos.toByteArray(), Charsets.UTF_8)
            }
            trimmed.startsWith("STC4R:") -> {
                val bytes = Base64.decode(trimmed.removePrefix("STC4R:").trim(), Base64.DEFAULT)
                String(bytes, Charsets.UTF_8)
            }
            else -> trimmed
        }
        return webJsonToSnapshot(JSONObject(jsonStr), uid)
    }

    suspend fun syncWithLanServer(
        url: String,
        pin: String,
        local: LedgerSnapshot,
        uid: String,
        mode: String = "merge",
    ): Result<LanSyncOutcome> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanUrl = url.trim()
            require(cleanUrl.startsWith("http://") || cleanUrl.startsWith("https://")) {
                "Địa chỉ LAN phải bắt đầu bằng http:// hoặc https://"
            }
            val jsonMedia = "application/json; charset=utf-8".toMediaType()
            val localPayload = JSONObject().apply {
                put("device", "Android-STC")
                put("state", snapshotToWebJson(local))
            }.toString()

            if (mode == "push") {
                val reqBuilder = Request.Builder().url(cleanUrl).post(localPayload.toRequestBody(jsonMedia))
                if (pin.isNotBlank()) reqBuilder.header("X-Sync-Pin", pin)
                httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                    if (!resp.isSuccessful) error("HTTP ${resp.code}")
                }
                return@runCatching LanSyncOutcome(local, remoteWasEmpty = false, pushedAfterMerge = true)
            }

            val getBuilder = Request.Builder().url(cleanUrl).get()
            if (pin.isNotBlank()) getBuilder.header("X-Sync-Pin", pin)
            val remoteBody = httpClient.newCall(getBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code}")
                resp.body?.string().orEmpty()
            }
            val parsed = if (remoteBody.isBlank()) JSONObject() else JSONObject(remoteBody)
            val stateObj = parsed.optJSONObject("state") ?: parsed
            val txArr = stateObj.optJSONArray("tx")
            if (txArr == null) {
                val initReq = Request.Builder().url(cleanUrl).post(localPayload.toRequestBody(jsonMedia))
                if (pin.isNotBlank()) initReq.header("X-Sync-Pin", pin)
                httpClient.newCall(initReq.build()).execute().use { resp ->
                    if (!resp.isSuccessful) error("HTTP ${resp.code}")
                }
                return@runCatching LanSyncOutcome(local, remoteWasEmpty = true, pushedAfterMerge = true)
            }

            val remoteSnap = webJsonToSnapshot(parsed, uid)
            if (mode == "merge") {
                val combinedTx = (local.transactions + remoteSnap.transactions).distinctBy { it.id }
                val combinedWallets = (local.wallets + remoteSnap.wallets).distinctBy { it.id }
                val combinedCats = (local.categories + remoteSnap.categories).distinctBy { it.id }
                val combinedDebts = (local.debts + remoteSnap.debts).distinctBy { it.id }
                val combinedRec = (local.recurring + remoteSnap.recurring).distinctBy { it.id }
                val combinedGoals = (local.goals + remoteSnap.goals).distinctBy { it.id }
                val combinedCamp = (local.campaigns + remoteSnap.campaigns).distinctBy { it.id }
                val mergedAll = local.copy(
                    wallets = combinedWallets,
                    categories = combinedCats,
                    transactions = combinedTx,
                    debts = combinedDebts,
                    recurring = combinedRec,
                    goals = combinedGoals,
                    campaigns = combinedCamp,
                )
                val upPayload = JSONObject().apply {
                    put("device", "Android-STC")
                    put("state", snapshotToWebJson(mergedAll))
                }.toString()
                val postReq = Request.Builder().url(cleanUrl).post(upPayload.toRequestBody(jsonMedia))
                if (pin.isNotBlank()) postReq.header("X-Sync-Pin", pin)
                httpClient.newCall(postReq.build()).execute().use { resp ->
                    if (!resp.isSuccessful) error("HTTP ${resp.code}")
                }
            }
            LanSyncOutcome(remoteSnap, remoteWasEmpty = false, pushedAfterMerge = (mode == "merge"))
        }
    }

    suspend fun scanLanServer(context: Context): String? = withContext(Dispatchers.IO) {
        val prefixes = mutableSetOf("192.168.1", "192.168.0")
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val active = cm?.activeNetwork
        val lp: LinkProperties? = if (active != null) cm.getLinkProperties(active) else null
        lp?.linkAddresses?.forEach { la ->
            val addr = la.address
            if (addr is Inet4Address && !addr.isLoopbackAddress) {
                val parts = addr.hostAddress?.split(".")
                if (parts != null && parts.size == 4) {
                    prefixes.add("${parts[0]}.${parts[1]}.${parts[2]}")
                }
            }
        }
        val candidates = prefixes.flatMap { p ->
            listOf(1, 2, 10, 20, 50, 100, 101, 102, 105, 110, 150, 200)
                .plus(3..35)
                .distinct()
                .map { last -> "http://$p.$last:8765/sync" }
        }
        for (chunk in candidates.chunked(24)) {
            val found = chunk.map { url ->
                async {
                    try {
                        val req = Request.Builder().url(url).get().build()
                        probeClient.newCall(req).execute().use { r ->
                            if (r.isSuccessful || r.code == 403) url else null
                        }
                    } catch (_: Exception) {
                        null
                    }
                }
            }.awaitAll().firstOrNull { it != null }
            if (found != null) return@withContext found
        }
        null
    }
}
