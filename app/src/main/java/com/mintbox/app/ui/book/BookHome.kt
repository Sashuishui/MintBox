package com.mintbox.app.ui.book

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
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
import com.mintbox.app.ui.Route
import com.mintbox.app.ui.kit.AppIcons
import com.mintbox.app.ui.kit.EmptyState
import com.mintbox.app.ui.kit.Group
import com.mintbox.app.ui.kit.HairLine
import com.mintbox.app.ui.kit.IconTile
import com.mintbox.app.ui.kit.Page
import com.mintbox.app.ui.kit.PrimaryButton
import com.mintbox.app.ui.kit.ProgressLine
import com.mintbox.app.ui.kit.SectionTitle
import com.mintbox.app.ui.kit.accountIcon
import com.mintbox.app.ui.kit.categoryIcon
import com.mintbox.app.ui.theme.Accent
import com.mintbox.app.ui.theme.CardBg
import com.mintbox.app.ui.theme.ExpenseC
import com.mintbox.app.ui.theme.FillSoft
import com.mintbox.app.ui.theme.IncomeC
import com.mintbox.app.ui.theme.Ink
import com.mintbox.app.ui.theme.Separator
import com.mintbox.app.ui.theme.Sub
import com.mintbox.app.ui.theme.Appearance
import androidx.compose.foundation.layout.widthIn

/** 记账首页：概览、快捷入口、账户总资产、最近记录 */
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

    Page("万象盒", subtitle = "${month.substringBefore("-")}年${month.substringAfter("-")}月 · 本地账本") {
        PrimaryButton("记一笔") { go(Route.TxnEdit()) }

        // 本月概览
        Group {
            Text("本月支出", color = Sub, fontSize = 13.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
            Text(
                "¥ ${Money.group(stat.expense)}",
                color = Ink,
                fontSize = 34.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("本月收入", color = Sub, fontSize = 12.sp)
                    Text(
                        "¥ ${Money.group(stat.income)}",
                        color = IncomeC,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Box(Modifier.width(0.5.dp).height(34.dp).background(Separator))
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("结余", color = Sub, fontSize = 12.sp)
                    Text(
                        "¥ ${Money.group(stat.income - stat.expense)}",
                        color = Ink,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            if (budget > 0L) {
                val frac = (stat.expense.toFloat() / budget).coerceIn(0f, 1f)
                ProgressLine(frac)
                Text(
                    "预算 ¥${Money.group(budget)} · 已用 ${(frac * 100).toInt()}%",
                    color = Sub,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // 快捷入口
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            QuickEntry(AppIcons.stats, "统计", Modifier.weight(1f)) { go(Route.Stats) }
            QuickEntry(AppIcons.accounts, "账户", Modifier.weight(1f)) { go(Route.Accounts) }
            QuickEntry(AppIcons.bills, "账单", Modifier.weight(1f)) { go(Route.TxnList) }
            QuickEntry(AppIcons.importBill, "导入", Modifier.weight(1f)) { go(Route.BillImport) }
        }

        // 账户概览
        SectionTitle("账户总资产") {
            Text("¥ ${Money.group(total)}", fontSize = 13.sp, color = Accent, fontWeight = FontWeight.SemiBold)
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(accounts) { row ->
                Column(
                    Modifier
                        .widthIn(min = 126.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(CardBg)
                        .padding(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconTile(accountIcon(row.account.type), 34, FillSoft)
                    Text(
                        row.account.name,
                        fontSize = 12.sp,
                        color = Sub,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        "¥ ${Money.group(row.balance)}",
                        fontSize = 15.sp,
                        color = Ink,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }
        }

        // 最近账单
        SectionTitle("最近记录") {
            Text(
                "全部",
                fontSize = 13.sp,
                color = Accent,
                modifier = Modifier.clickable { go(Route.TxnList) }.padding(4.dp)
            )
        }
        Group(verticalArrangement = Arrangement.spacedBy(0.dp)) {
            if (recent.isEmpty()) {
                EmptyState("还没有记录，点上面的「记一笔」开始")
            } else {
                recent.forEachIndexed { i, t ->
                    TxnItem(t)
                    if (i != recent.lastIndex) HairLine()
                }
            }
        }
        // 日历视图（可在「我的 → 设置」里关闭）
        if (Appearance.calendarOn) CalendarCard()

        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun QuickEntry(icon: ImageVector, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(CardBg)
            .clickable { onClick() }
            .padding(vertical = 14.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        IconTile(icon, 42)
        Spacer(Modifier.height(8.dp))
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Ink)
    }
}

/** 一条流水：分类图标 + 标题 + 时间账户备注 + 金额 */
@Composable
fun TxnItem(t: TxnRow, onClick: (() -> Unit)? = null) {
    Row(
        Modifier
            .fillMaxWidth()
            .let { if (onClick != null) it.clickable { onClick() } else it }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconTile(
            icon = if (t.kind == KIND_TRANSFER) AppIcons.transfer else categoryIcon(t.categoryIcon),
            size = 38,
            bg = FillSoft,
            tint = Ink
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
                KIND_INCOME -> IncomeC
                else -> Sub
            }
        )
    }
}
