package com.mintbox.app.ui.book

import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mintbox.app.Store
import com.mintbox.app.core.Dates
import com.mintbox.app.core.Money
import com.mintbox.app.data.AccountRow
import com.mintbox.app.data.KIND_EXPENSE
import com.mintbox.app.data.KIND_INCOME
import com.mintbox.app.data.KIND_TRANSFER
import com.mintbox.app.data.MonthStat
import com.mintbox.app.data.Repo
import com.mintbox.app.data.TxnRow
import com.mintbox.app.data.accountEmoji
import com.mintbox.app.ui.Route
import com.mintbox.app.ui.kit.CardBox
import com.mintbox.app.ui.kit.EmojiAvatar
import com.mintbox.app.ui.kit.EmptyBox
import com.mintbox.app.ui.kit.HairLine
import com.mintbox.app.ui.kit.SectionTitle
import com.mintbox.app.ui.theme.ExpenseC
import com.mintbox.app.ui.theme.Ink
import com.mintbox.app.ui.theme.Mint
import com.mintbox.app.ui.theme.MintDeep
import com.mintbox.app.ui.theme.Sub

@Composable
fun BookHome(go: (Route) -> Unit) {
    val month = remember { Dates.monthKey() }
    var stat by remember { mutableStateOf(MonthStat(0, 0)) }
    var budget by remember { mutableStateOf(0L) }
    var accounts by remember { mutableStateOf(emptyList<AccountRow>()) }
    var recent by remember { mutableStateOf(emptyList<TxnRow>()) }

    LaunchedEffect(Store.rev) {
        stat = Repo.monthStat(month)
        budget = Repo.budget(month)
        accounts = Repo.accounts()
        recent = Repo.txns(0L, Long.MAX_VALUE, limit = 8)
    }

    val total = accounts.sumOf { it.balance }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Spacer(Modifier.height(8.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("盒记", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Ink)
                Text(
                    "${Dates.monthKey().substringBefore("-")}年${Dates.monthKey().substringAfter("-")}月 · 账本",
                    fontSize = 12.sp,
                    color = Sub
                )
            }
            Text(
                "记一笔",
                fontSize = 13.sp,
                color = Color.White,
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(Mint)
                    .clickable { go(Route.TxnEdit()) }
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }

        // 本月概览
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(
                    Brush.linearGradient(listOf(Color(0xFF17C79C), Color(0xFF0C9878)))
                )
                .padding(18.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("本月支出", color = Color.White.copy(alpha = 0.82f), fontSize = 12.sp)
                Text(
                    "¥ ${Money.group(stat.expense)}",
                    color = Color.White,
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold
                )
                Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text("本月收入", color = Color.White.copy(alpha = 0.7f), fontSize = 11.sp)
                        Text("¥ ${Money.group(stat.income)}", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    }
                    Column(Modifier.weight(1f)) {
                        Text("结余", color = Color.White.copy(alpha = 0.7f), fontSize = 11.sp)
                        Text(
                            "¥ ${Money.group(stat.income - stat.expense)}",
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
                if (budget > 0L) {
                    Spacer(Modifier.height(4.dp))
                    val frac = (stat.expense.toFloat() / budget).coerceIn(0f, 1f)
                    LinearProgressIndicator(
                        progress = { frac },
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                        color = Color.White,
                        trackColor = Color.White.copy(alpha = 0.28f)
                    )
                    Text(
                        "预算 ¥${Money.group(budget)} · 已用 ${(frac * 100).toInt()}%",
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = 11.sp
                    )
                }
            }
        }

        // 快捷入口
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            QuickEntry("📊", "统计", Modifier.weight(1f)) { go(Route.Stats) }
            QuickEntry("💳", "账户", Modifier.weight(1f)) { go(Route.Accounts) }
            QuickEntry("📋", "账单", Modifier.weight(1f)) { go(Route.TxnList) }
            QuickEntry("📥", "导入", Modifier.weight(1f)) { go(Route.BillImport) }
        }

        // 账户概览
        SectionTitle("账户总资产") {
            Text("¥ ${Money.group(total)}", fontSize = 13.sp, color = MintDeep, fontWeight = FontWeight.SemiBold)
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(accounts) { row ->
                Column(
                    Modifier
                        .width(132.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.White)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        EmojiAvatar(accountEmoji(row.account.type), 26, Color(0xFFF1F7F4))
                        Spacer(Modifier.width(6.dp))
                        Text(row.account.name, fontSize = 12.sp, color = Sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text(
                        "¥ ${Money.group(row.balance)}",
                        fontSize = 15.sp,
                        color = Ink,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // 最近账单
        SectionTitle("最近记录") {
            Text(
                "全部 ›",
                fontSize = 12.sp,
                color = Mint,
                modifier = Modifier.clickable { go(Route.TxnList) }.padding(4.dp)
            )
        }
        CardBox {
            if (recent.isEmpty()) {
                EmptyBox("还没有记录，点右上角「记一笔」开始")
            } else {
                recent.forEachIndexed { i, t ->
                    TxnItem(t)
                    if (i != recent.lastIndex) HairLine()
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun QuickEntry(emoji: String, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White)
            .clickable { onClick() }
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(emoji, fontSize = 18.sp)
        Spacer(Modifier.height(4.dp))
        Text(label, fontSize = 12.sp, color = Sub)
    }
}

@Composable
fun TxnItem(t: TxnRow, onClick: (() -> Unit)? = null) {
    Row(
        Modifier
            .fillMaxWidth()
            .let { if (onClick != null) it.clickable { onClick() } else it }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        EmojiAvatar(
            emoji = if (t.kind == KIND_TRANSFER) "🔁" else t.categoryEmoji.ifBlank { "⋯" },
            size = 38,
            bg = Color(0xFFF1F7F4)
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                if (t.kind == KIND_TRANSFER) "${t.accountName} → ${t.toAccountName}"
                else t.categoryName.ifBlank { "未分类" },
                fontSize = 14.sp,
                color = Ink,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                buildString {
                    append(Dates.day(t.date))
                    append(" ")
                    append(Dates.hm(t.date))
                    if (t.kind != KIND_TRANSFER) {
                        append(" · ")
                        append(t.accountName)
                    }
                    if (!t.note.isNullOrBlank()) {
                        append(" · ")
                        append(t.note)
                    }
                },
                fontSize = 11.sp,
                color = Sub,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            when (t.kind) {
                KIND_EXPENSE -> "-${Money.plain(t.amount)}"
                KIND_INCOME -> "+${Money.plain(t.amount)}"
                else -> Money.plain(t.amount)
            },
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = when (t.kind) {
                KIND_EXPENSE -> ExpenseC
                KIND_INCOME -> Mint
                else -> Sub
            }
        )
    }
}
