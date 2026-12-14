package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.SyncInterchangeManager
import com.example.data.WebCompanionBuilder
import com.example.data.model.DefaultSeeds
import com.example.data.model.LedgerSettings
import com.example.data.model.LedgerSnapshot
import com.example.data.model.TransactionItem
import com.example.domain.DateUtils
import com.example.domain.ForecastEngine
import com.example.domain.NaturalLanguageParser
import com.example.domain.PeriodType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DomainAndSyncTest {
    @Test
    fun naturalLanguageParserExtractsExpenseIncomeAndWallet() {
        val res = NaturalLanguageParser.parseBulk(
            text = "ăn phở 45k hôm qua\nlương 15tr ck",
            wallets = DefaultSeeds.defaultWallets,
            categories = DefaultSeeds.defaultCategories,
            existingTx = emptyList(),
        )
        assertEquals(0, res.errors.size)
        assertEquals(2, res.rows.size)

        val exp = res.rows[0]
        assertEquals("expense", exp.type)
        assertEquals(45_000L, exp.amount)
        assertEquals("an", exp.cat)
        assertEquals(DateUtils.addDays(DateUtils.today(), -1), exp.date)

        val inc = res.rows[1]
        assertEquals("income", inc.type)
        assertEquals(15_000_000L, inc.amount)
        assertEquals("luong", inc.cat)
        assertEquals("w2", inc.wallet)
    }

    @Test
    fun syncInterchangeRoundTripsWebJsonAndStc4z() {
        val snap = LedgerSnapshot(
            settings = LedgerSettings(userId = "u1", limit = 10_000_000L, goal = 50_000_000L),
            wallets = DefaultSeeds.defaultWallets,
            categories = DefaultSeeds.defaultCategories,
            transactions = listOf(
                TransactionItem(
                    id = "tx1",
                    userId = "u1",
                    type = "expense",
                    amount = 65_000L,
                    date = DateUtils.today(),
                    wallet = "w1",
                    cat = "an",
                    note = "Bún chả",
                )
            ),
        )
        val json = SyncInterchangeManager.snapshotToWebJson(snap)
        val parsed = SyncInterchangeManager.webJsonToSnapshot(json, "u1")
        assertEquals(1, parsed.transactions.size)
        assertEquals(65_000L, parsed.transactions.first().amount)
        assertEquals(10_000_000L, parsed.settings.limit)

        val code = SyncInterchangeManager.packSyncCode(snap, daysLimit = 30)
        assertTrue(code.startsWith("STC4Z:"))
        val unpacked = SyncInterchangeManager.unpackSyncCode(code, "u1")
        assertEquals(1, unpacked.transactions.size)
        assertEquals("Bún chả", unpacked.transactions.first().note)
    }

    @Test
    fun forecastEngineComputesPeriodProjection() {
        val today = DateUtils.today()
        val tx = (0 until 20).map { i ->
            TransactionItem(
                id = "t_$i",
                userId = "u1",
                type = "expense",
                amount = 80_000L + (i % 3) * 15_000L,
                date = DateUtils.addDays(today, -i),
                wallet = "w1",
                cat = "an",
                note = "Chi tiêu ngày $i",
            )
        }
        val snap = LedgerSnapshot(
            settings = LedgerSettings(userId = "u1"),
            wallets = DefaultSeeds.defaultWallets,
            categories = DefaultSeeds.defaultCategories,
            transactions = tx,
        )
        val fc = ForecastEngine.forecastPeriod(snap, PeriodType.MONTH, today)
        assertNotNull(fc)
        assertTrue(fc!!.projExp > 0.0)
    }

    @Test
    fun webCompanionBuilderGeneratesOfflineHtmlAndOptionalLanPrefill() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val html = WebCompanionBuilder.buildStandaloneHtml(context, "http://192.168.1.50:8765/sync")
        assertTrue(!html.contains("stcCloudBar"))
        assertTrue(!html.contains("signInWithPopup"))
        assertTrue(html.contains("http://192.168.1.50:8765/sync"))
        assertTrue(html.contains("stc-pro-lan-cfg"))
    }
}
