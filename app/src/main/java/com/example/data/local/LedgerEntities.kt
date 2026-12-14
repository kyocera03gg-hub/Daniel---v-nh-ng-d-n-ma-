package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.data.model.Campaign
import com.example.data.model.Category
import com.example.data.model.DebtItem
import com.example.data.model.LedgerSettings
import com.example.data.model.RecurringItem
import com.example.data.model.SavingsGoal
import com.example.data.model.TransactionItem
import com.example.data.model.Wallet
import org.json.JSONArray
import org.json.JSONObject

private fun listToJson(list: List<String>): String = JSONArray(list).toString()

private fun jsonToList(raw: String): List<String> = try {
    val arr = JSONArray(raw)
    (0 until arr.length()).mapNotNull { arr.optString(it) }
} catch (_: Exception) {
    emptyList()
}

private fun contribToJson(list: List<Map<String, Any>>): String {
    val arr = JSONArray()
    list.forEach { m ->
        val o = JSONObject()
        m.forEach { (k, v) -> o.put(k, v) }
        arr.put(o)
    }
    return arr.toString()
}

private fun jsonToContrib(raw: String): List<Map<String, Any>> = try {
    val arr = JSONArray(raw)
    (0 until arr.length()).mapNotNull { idx ->
        val o = arr.optJSONObject(idx) ?: return@mapNotNull null
        val m = mutableMapOf<String, Any>()
        o.keys().forEach { k -> m[k] = o.get(k) }
        m
    }
} catch (_: Exception) {
    emptyList()
}

private fun mapToJson(map: Map<String, String>): String = JSONObject(map).toString()

private fun jsonToMap(raw: String): Map<String, String> = try {
    val o = JSONObject(raw)
    val m = mutableMapOf<String, String>()
    o.keys().forEach { k -> m[k] = o.optString(k, "") }
    m
} catch (_: Exception) {
    emptyMap()
}

@Entity(tableName = "ledger_settings")
data class LedgerSettingsEntity(
    @PrimaryKey val id: String = "ledger",
    val limitAmount: Long = 0L,
    val goalAmount: Long = 0L,
    val salaryAmount: Long = 0L,
    val dayLimitAmount: Long = 0L,
    val dismissedKeysJson: String = "[]",
    val updatedAtMillis: Long = System.currentTimeMillis(),
) {
    fun toDomain() = LedgerSettings(
        id = id,
        limit = limitAmount,
        goal = goalAmount,
        salary = salaryAmount,
        dayLimit = dayLimitAmount,
        dismissedKeys = jsonToList(dismissedKeysJson),
        updatedAtMillis = updatedAtMillis,
    )

    companion object {
        fun fromDomain(s: LedgerSettings) = LedgerSettingsEntity(
            id = "ledger",
            limitAmount = s.limit,
            goalAmount = s.goal,
            salaryAmount = s.salary,
            dayLimitAmount = s.dayLimit,
            dismissedKeysJson = listToJson(s.dismissedKeys),
            updatedAtMillis = System.currentTimeMillis(),
        )
    }
}

@Entity(tableName = "wallets")
data class WalletEntity(
    @PrimaryKey val id: String,
    val name: String,
    val kind: String,
    val open: Long,
    val bank: String?,
    val tail: String?,
    val limitAmount: Long?,
    val stmt: Long?,
    val due: Long?,
    val rate: Double?,
    val start: String?,
    val mature: String?,
    val matured: Boolean?,
    val lastRecon: String?,
    val updatedAtMillis: Long = System.currentTimeMillis(),
) {
    fun toDomain() = Wallet(
        id = id,
        name = name,
        kind = kind,
        open = open,
        bank = bank,
        tail = tail,
        limit = limitAmount,
        stmt = stmt,
        due = due,
        rate = rate,
        start = start,
        mature = mature,
        matured = matured,
        lastRecon = lastRecon,
        updatedAtMillis = updatedAtMillis,
    )

    companion object {
        fun fromDomain(w: Wallet) = WalletEntity(
            id = w.id,
            name = w.name,
            kind = w.kind,
            open = w.open,
            bank = w.bank,
            tail = w.tail,
            limitAmount = w.limit,
            stmt = w.stmt,
            due = w.due,
            rate = w.rate,
            start = w.start,
            mature = w.mature,
            matured = w.matured,
            lastRecon = w.lastRecon,
            updatedAtMillis = System.currentTimeMillis(),
        )
    }
}

@Entity(tableName = "categories")
data class CategoryEntity(
    @PrimaryKey val id: String,
    val name: String,
    val type: String,
    val color: String,
    val kwJson: String,
    val budget: Long,
    val updatedAtMillis: Long = System.currentTimeMillis(),
) {
    fun toDomain() = Category(
        id = id,
        name = name,
        type = type,
        color = color,
        kw = jsonToList(kwJson),
        budget = budget,
        updatedAtMillis = updatedAtMillis,
    )

    companion object {
        fun fromDomain(c: Category) = CategoryEntity(
            id = c.id,
            name = c.name,
            type = c.type,
            color = c.color,
            kwJson = listToJson(c.kw),
            budget = c.budget,
            updatedAtMillis = System.currentTimeMillis(),
        )
    }
}

@Entity(tableName = "transactions")
data class TransactionEntity(
    @PrimaryKey val id: String,
    val type: String,
    val amount: Long,
    val date: String,
    val wallet: String,
    val toWallet: String?,
    val cat: String,
    val note: String,
    val event: String?,
    val conf: Double,
    val whyJson: String,
    val updatedAtMillis: Long = System.currentTimeMillis(),
) {
    fun toDomain() = TransactionItem(
        id = id,
        type = type,
        amount = amount,
        date = date,
        wallet = wallet,
        toWallet = toWallet,
        cat = cat,
        note = note,
        event = event,
        conf = conf,
        why = jsonToList(whyJson),
        updatedAtMillis = updatedAtMillis,
    )

    companion object {
        fun fromDomain(t: TransactionItem) = TransactionEntity(
            id = t.id,
            type = t.type,
            amount = t.amount,
            date = t.date,
            wallet = t.wallet,
            toWallet = t.toWallet,
            cat = t.cat,
            note = t.note,
            event = t.event,
            conf = t.conf,
            whyJson = listToJson(t.why),
            updatedAtMillis = System.currentTimeMillis(),
        )
    }
}

@Entity(tableName = "debts")
data class DebtEntity(
    @PrimaryKey val id: String,
    val dir: String,
    val name: String,
    val amt: Long,
    val due: String?,
    val note: String?,
    val paid: Boolean,
    val updatedAtMillis: Long = System.currentTimeMillis(),
) {
    fun toDomain() = DebtItem(
        id = id,
        dir = dir,
        name = name,
        amt = amt,
        due = due,
        note = note,
        paid = paid,
        updatedAtMillis = updatedAtMillis,
    )

    companion object {
        fun fromDomain(d: DebtItem) = DebtEntity(
            id = d.id,
            dir = d.dir,
            name = d.name,
            amt = d.amt,
            due = d.due,
            note = d.note,
            paid = d.paid,
            updatedAtMillis = System.currentTimeMillis(),
        )
    }
}

@Entity(tableName = "recurring")
data class RecurringEntity(
    @PrimaryKey val id: String,
    val type: String,
    val amt: Long,
    val cat: String,
    val wal: String,
    val day: Long,
    val note: String,
    val next: String,
    val updatedAtMillis: Long = System.currentTimeMillis(),
) {
    fun toDomain() = RecurringItem(
        id = id,
        type = type,
        amt = amt,
        cat = cat,
        wal = wal,
        day = day,
        note = note,
        next = next,
        updatedAtMillis = updatedAtMillis,
    )

    companion object {
        fun fromDomain(r: RecurringItem) = RecurringEntity(
            id = r.id,
            type = r.type,
            amt = r.amt,
            cat = r.cat,
            wal = r.wal,
            day = r.day,
            note = r.note,
            next = r.next,
            updatedAtMillis = System.currentTimeMillis(),
        )
    }
}

@Entity(tableName = "goals")
data class SavingsGoalEntity(
    @PrimaryKey val id: String,
    val name: String,
    val goalType: String,
    val target: Long,
    val saved: Long,
    val date: String?,
    val prio: Long,
    val note: String?,
    val contribJson: String,
    val updatedAtMillis: Long = System.currentTimeMillis(),
) {
    fun toDomain() = SavingsGoal(
        id = id,
        name = name,
        goalType = goalType,
        target = target,
        saved = saved,
        date = date,
        prio = prio,
        note = note,
        contrib = jsonToContrib(contribJson),
        updatedAtMillis = updatedAtMillis,
    )

    companion object {
        fun fromDomain(g: SavingsGoal) = SavingsGoalEntity(
            id = g.id,
            name = g.name,
            goalType = g.goalType,
            target = g.target,
            saved = g.saved,
            date = g.date,
            prio = g.prio,
            note = g.note,
            contribJson = contribToJson(g.contrib),
            updatedAtMillis = System.currentTimeMillis(),
        )
    }
}

@Entity(tableName = "campaigns")
data class CampaignEntity(
    @PrimaryKey val id: String,
    val name: String,
    val campType: String,
    val target: Long,
    val unit: Long,
    val days: Long,
    val start: String,
    val doneJson: String,
    val updatedAtMillis: Long = System.currentTimeMillis(),
) {
    fun toDomain() = Campaign(
        id = id,
        name = name,
        campType = campType,
        target = target,
        unit = unit,
        days = days,
        start = start,
        done = jsonToMap(doneJson),
        updatedAtMillis = updatedAtMillis,
    )

    companion object {
        fun fromDomain(c: Campaign) = CampaignEntity(
            id = c.id,
            name = c.name,
            campType = c.campType,
            target = c.target,
            unit = c.unit,
            days = c.days,
            start = c.start,
            doneJson = mapToJson(c.done),
            updatedAtMillis = System.currentTimeMillis(),
        )
    }
}
