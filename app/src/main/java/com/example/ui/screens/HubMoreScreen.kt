package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.LedgerSnapshot
import com.example.domain.DateUtils
import com.example.domain.FinanceAnalytics
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CoralDown
import com.example.ui.theme.EmeraldUp
import com.example.ui.theme.LineBorder
import com.example.ui.theme.SkyAccent
import com.example.ui.theme.TextMuted
import com.example.ui.theme.VioletAccent

enum class HubSubRoute(val title: String) {
    CALENDAR_ML("Lịch chi tiêu & ML v4"),
    ASSISTANT_GOALS("Trợ lý, Mục tiêu & Chiến dịch"),
    BUDGET_ANALYSIS("Ngân sách & Phân tích"),
    DEBTS("Sổ nợ"),
    SYNC_SETTINGS("Đồng bộ Web/LAN & Cài đặt"),
}

@Composable
fun HubMoreScreen(
    snap: LedgerSnapshot,
    onOpenSubRoute: (HubSubRoute) -> Unit,
) {
    val remindersCount = FinanceAnalytics.buildReminders(snap).size
    val openDebts = snap.debts.count { !it.paid }
    val budgetsCount = snap.categories.count { it.budget > 0L }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            HubRowCard(
                icon = Icons.Rounded.CloudSync,
                accent = EmeraldUp,
                title = "Đồng bộ Điện thoại ↔ Máy tính & Cài đặt",
                subtitle = "Máy chủ LAN tích hợp, xuất Web PC (SoThuChi-Web.html), mã STC4Z & hạn mức",
                badge = "${snap.transactions.size} GD",
                tag = "hub_sync_settings",
                onClick = { onOpenSubRoute(HubSubRoute.SYNC_SETTINGS) },
            )
        }
        item {
            HubRowCard(
                icon = Icons.Rounded.CalendarMonth,
                accent = VioletAccent,
                title = "Lịch chi tiêu & Dự báo ML v4",
                subtitle = "So sánh thực chi và thuật toán dự báo theo từng ngày trong tháng",
                badge = DateUtils.today().take(7),
                tag = "hub_calendar_ml",
                onClick = { onOpenSubRoute(HubSubRoute.CALENDAR_ML) },
            )
        }
        item {
            HubRowCard(
                icon = Icons.Rounded.AutoAwesome,
                accent = SkyAccent,
                title = "Trợ lý, Mục tiêu & Chiến dịch",
                subtitle = "Nhắc nhở thông minh, 3 phương án tiết kiệm, quỹ tích lũy & thử thách",
                badge = "$remindersCount nhắc · ${snap.goals.size} mục tiêu",
                tag = "hub_assistant_goals",
                onClick = { onOpenSubRoute(HubSubRoute.ASSISTANT_GOALS) },
            )
        }
        item {
            HubRowCard(
                icon = Icons.Rounded.PieChart,
                accent = AmberGold,
                title = "Ngân sách & Phân tích chuyên sâu",
                subtitle = "Hạn mức gợi ý v4, biểu đồ tròn danh mục, bất thường & lãi kép",
                badge = "$budgetsCount ngân sách",
                tag = "hub_budget_analysis",
                onClick = { onOpenSubRoute(HubSubRoute.BUDGET_ANALYSIS) },
            )
        }
        item {
            HubRowCard(
                icon = Icons.Rounded.ReceiptLong,
                accent = CoralDown,
                title = "Sổ nợ (Cho vay & Đi vay)",
                subtitle = "Theo dõi công nợ từ chia tiền nhóm và lịch hẹn tất toán",
                badge = "$openDebts chưa xong",
                tag = "hub_debts",
                onClick = { onOpenSubRoute(HubSubRoute.DEBTS) },
            )
        }
    }
}

@Composable
private fun HubRowCard(
    icon: ImageVector,
    accent: Color,
    title: String,
    subtitle: String,
    badge: String,
    tag: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, LineBorder, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(16.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(30.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(2.dp))
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = TextMuted)
            Spacer(Modifier.height(4.dp))
            Text(badge, style = MaterialTheme.typography.labelSmall, color = accent)
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Mở mục", tint = TextMuted)
    }
}
