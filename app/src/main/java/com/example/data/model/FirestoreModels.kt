package com.example.data.model

import java.util.UUID

object IdGen {
    private val ID_CLEAN = Regex("[^a-zA-Z0-9_\\-]")

    fun sanitizeId(raw: String?): String {
        val cleaned = raw.orEmpty().replace(ID_CLEAN, "").take(120)
        return cleaned.ifEmpty { UUID.randomUUID().toString().replace("-", "").take(16) }
    }

    fun newId(prefix: String = ""): String {
        val r = UUID.randomUUID().toString().replace("-", "").take(12)
        return if (prefix.isNotEmpty()) "${prefix}_$r" else r
    }
}

data class LedgerSettings(
    val id: String = "ledger",
    val userId: String = "local",
    val limit: Long = 0L,
    val goal: Long = 0L,
    val salary: Long = 0L,
    val dayLimit: Long = 0L,
    val dismissedKeys: List<String> = emptyList(),
    val updatedAtMillis: Long = System.currentTimeMillis(),
)

data class Wallet(
    val id: String = "",
    val userId: String = "local",
    val name: String = "",
    val kind: String = "cash", // cash | bank | credit | deposit
    val open: Long = 0L,
    val bank: String? = null,
    val tail: String? = null,
    val limit: Long? = null,
    val stmt: Long? = null,
    val due: Long? = null,
    val rate: Double? = null,
    val start: String? = null,
    val mature: String? = null,
    val matured: Boolean? = null,
    val lastRecon: String? = null,
    val updatedAtMillis: Long = System.currentTimeMillis(),
)

data class Category(
    val id: String = "",
    val userId: String = "local",
    val name: String = "",
    val type: String = "expense", // expense | income
    val color: String = "#64748b",
    val kw: List<String> = emptyList(),
    val budget: Long = 0L,
    val updatedAtMillis: Long = System.currentTimeMillis(),
)

data class TransactionItem(
    val id: String = "",
    val userId: String = "local",
    val type: String = "expense", // expense | income | transfer
    val amount: Long = 0L,
    val date: String = "",
    val wallet: String = "w1",
    val toWallet: String? = null,
    val cat: String = "khac",
    val note: String = "",
    val event: String? = null,
    val conf: Double = 1.0,
    val why: List<String> = emptyList(),
    val updatedAtMillis: Long = System.currentTimeMillis(),
)

data class DebtItem(
    val id: String = "",
    val userId: String = "local",
    val dir: String = "lend", // lend | borrow
    val name: String = "",
    val amt: Long = 0L,
    val due: String? = null,
    val note: String? = null,
    val paid: Boolean = false,
    val updatedAtMillis: Long = System.currentTimeMillis(),
)

data class RecurringItem(
    val id: String = "",
    val userId: String = "local",
    val type: String = "expense", // expense | income
    val amt: Long = 0L,
    val cat: String = "nha",
    val wal: String = "w2",
    val day: Long = 1L,
    val note: String = "",
    val next: String = "",
    val updatedAtMillis: Long = System.currentTimeMillis(),
)

data class SavingsGoal(
    val id: String = "",
    val userId: String = "local",
    val name: String = "",
    val goalType: String = "emergency", // emergency | travel | purchase | study | other
    val target: Long = 0L,
    val saved: Long = 0L,
    val date: String? = null,
    val prio: Long = 2L,
    val note: String? = null,
    val contrib: List<Map<String, Any>> = emptyList(),
    val updatedAtMillis: Long = System.currentTimeMillis(),
)

data class Campaign(
    val id: String = "",
    val userId: String = "local",
    val name: String = "",
    val campType: String = "goal", // goal | ladder
    val target: Long = 0L,
    val unit: Long = 0L,
    val days: Long = 30L,
    val start: String = "",
    val done: Map<String, String> = emptyMap(),
    val updatedAtMillis: Long = System.currentTimeMillis(),
)

data class LedgerSnapshot(
    val settings: LedgerSettings = LedgerSettings(),
    val wallets: List<Wallet> = emptyList(),
    val categories: List<Category> = emptyList(),
    val transactions: List<TransactionItem> = emptyList(),
    val debts: List<DebtItem> = emptyList(),
    val recurring: List<RecurringItem> = emptyList(),
    val goals: List<SavingsGoal> = emptyList(),
    val campaigns: List<Campaign> = emptyList(),
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
