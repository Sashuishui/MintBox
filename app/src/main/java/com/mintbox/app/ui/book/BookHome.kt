package com.mintbox.app.ui.book

import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import com.mintbox.app.ui.kit.LargeTitle
import com.mintbox.app.ui.kit.PrimaryButton
import com.mintbox.app.ui.kit.SectionTitle
import com.mintbox.app.ui.theme.ExpenseC
import com.mintbox.app.ui.theme.Ink
import com.mintbox.app.ui.theme.BrandGradBottom
import com.mintbox.app.ui.theme.BrandGradTop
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
        LargeTitle(
            "万象盒",
            "${Dates.monthKey().substringBefore("-")}年${Dates.monthKey().substringAfter("-")}月 · 本地账本"
        )
        Box(
            Modifier
                .fillMaxWidth()
                .height(50.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Brush.linearGradient(listOf(Color(0xD9FFFFFF), Color(0xB8EBE6FF))))
                .border(1.dp, Color(0xE8FFFFFF), RoundedCornerShape(18.dp))
                .clickable { go(Route.TxnEdit()) },
            contentAlignment = Alignment.Center
        ) {
            Text("记一笔", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = MintDeep)
        }

        // 本月概览
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(
                    Brush.linearGradient(listOf(BrandGradTop, BrandGradBottom))
                )
                .padding(22.dp)
        ) {
            Column(
                Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("本月支出", color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp)
                Text(
                    "¥ ${Money.group(stat.expense)}",
                    color = Color.White,
                    fontSize = 38.sp,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    Modifier.fillMaxWidth().padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("本月收入", color = Color.White.copy(alpha = 0.78f), fontSize = 12.sp)
                        Text("¥ ${Money.group(stat.income)}", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Box(Modifier.width(0.5.dp).height(34.dp).background(Color.White.copy(alpha = 0.25f)))
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("结余", color = Color.White.copy(alpha = 0.78f), fontSize = 12.sp)
                        Text(
                            "¥ ${Money.group(stat.income - stat.expense)}",
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold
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
                        color = Color.White.copy(alpha = 0.88f),
                        fontSize = 11.sp,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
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
                        .width(126.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.White)
                        .padding(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    EmojiAvatar(accountEmoji(row.account.type), 34, Color(0xFFF2F2F7))
                    Text(
                        row.account.name,
                        fontSize = 12.sp,
                        color = Sub,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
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
            .padding(vertical = 14.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(com.mintbox.app.ui.theme.MintSoft),
            contentAlignment = Alignment.Center
        ) {
            Text(emoji, fontSize = 20.sp)
        }
        Spacer(Modifier.height(8.dp))
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Ink)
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
            bg = Color(0xFFF2F2F7)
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
