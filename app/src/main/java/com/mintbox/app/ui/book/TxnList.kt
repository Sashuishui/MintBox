package com.mintbox.app.ui.book

import androidx.compose.ui.text.style.TextAlign
import com.mintbox.app.ui.kit.AppDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mintbox.app.Store
import com.mintbox.app.core.Dates
import com.mintbox.app.core.Money
import com.mintbox.app.data.KIND_EXPENSE
import com.mintbox.app.data.KIND_INCOME
import com.mintbox.app.data.MonthStat
import com.mintbox.app.data.Repo
import com.mintbox.app.data.TxnRow
import com.mintbox.app.ui.Route
import com.mintbox.app.ui.kit.Group
import com.mintbox.app.ui.kit.EmptyState
import com.mintbox.app.ui.kit.HairLine
import com.mintbox.app.ui.kit.Field
import com.mintbox.app.ui.kit.PillRow
import com.mintbox.app.ui.kit.TopBar
import com.mintbox.app.ui.theme.ExpenseC
import com.mintbox.app.ui.theme.Ink
import com.mintbox.app.ui.theme.Accent
import com.mintbox.app.ui.theme.Accent
import com.mintbox.app.ui.theme.Sub
import com.mintbox.app.ui.theme.PageBg
import kotlinx.coroutines.launch

@Composable
fun TxnList(go: (Route) -> Unit, back: () -> Unit) {
    var month by remember { mutableStateOf(Dates.monthKey()) }
    var rows by remember { mutableStateOf(emptyList<TxnRow>()) }
    var stat by remember { mutableStateOf(MonthStat(0, 0)) }
    var picked by remember { mutableStateOf<TxnRow?>(null) }
    var confirmDelete by remember { mutableStateOf<TxnRow?>(null) }
    var keyword by remember { mutableStateOf("") }
    var found by remember { mutableStateOf(emptyList<TxnRow>()) }
    var range by remember { mutableStateOf(0) }
    val scope = rememberCoroutineScope()
    val ctx = androidx.compose.ui.platform.LocalContext.current

    val rangeLabels = listOf("本月", "近 3 月", "今年", "全部")
    val bounds = remember(range) {
        val nowKey = Dates.monthKey()
        val year = nowKey.substring(0, 4).toInt()
        when (range) {
            0 -> Dates.monthStart(nowKey) to Dates.monthEnd(nowKey)
            1 -> Dates.monthStart(Dates.shiftMonth(nowKey, -2)) to Dates.monthEnd(nowKey)
            2 -> Dates.monthStart("$year-01") to Dates.monthStart("${year + 1}-01")
            else -> 0L to Long.MAX_VALUE
        }
    }

    val searching = keyword.isNotBlank()

    LaunchedEffect(Store.rev, month, keyword, range) {
        if (keyword.isBlank()) {
            rows = Repo.txns(Dates.monthStart(month), Dates.monthEnd(month))
            stat = Repo.monthStat(month)
        } else {
            found = Repo.searchTxns(keyword, bounds.first, bounds.second)
        }
    }

    val grouped = rows.groupBy { Dates.dayStart(it.date) }.toSortedMap(compareByDescending { it })

    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item { TopBar("账单明细", back) }

        item {
            Text("搜索范围", fontSize = 12.sp, color = Sub)
        }
        item {
            PillRow(items = rangeLabels, selected = range) { range = it }
        }

        item {
            Field(keyword, { keyword = it }, "搜索备注 / 分类 / 账户 / 金额")
        }

        if (searching) {
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${rangeLabels[range]} · 命中 ${found.size} 条",
                        fontSize = 12.sp,
                        color = Sub,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        "退出搜索",
                        fontSize = 12.sp,
                        color = Accent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(PageBg)
                            .clickable { keyword = "" }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
            if (found.isEmpty()) {
                item { EmptyState("没找到匹配的记录") }
            } else {
                item {
                    Group {
                        found.forEachIndexed { i, t ->
                            TxnItem(t) { picked = t }
                            if (i != found.lastIndex) HairLine()
                        }
                    }
                }
                item {
                    val total = found.filter { it.kind == KIND_EXPENSE }.sumOf { it.amount }
                    Text(
                        "命中记录中支出合计 ¥${Money.group(total)}",
                        fontSize = 11.sp,
                        color = Sub,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                }
            }
        } else {
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "‹",
                        fontSize = 22.sp,
                        color = Sub,
                        modifier = Modifier.clickable { month = Dates.shiftMonth(month, -1) }.padding(8.dp)
                    )
                    Text(month, fontSize = 14.sp, color = Ink, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                    Text(
                        "›",
                        fontSize = 22.sp,
                        color = Sub,
                        modifier = Modifier.clickable { month = Dates.shiftMonth(month, 1) }.padding(8.dp)
                    )
                }
            }

            item {
                Group {
                    Row {
                        Text("支出 ¥${Money.group(stat.expense)}", fontSize = 13.sp, color = ExpenseC, modifier = Modifier.weight(1f))
                        Text("收入 ¥${Money.group(stat.income)}", fontSize = 13.sp, color = Accent)
                    }
                }
            }

            if (grouped.isEmpty()) {
                item { EmptyState("这个月还没有记录") }
            } else {
                grouped.forEach { (dayStart, list) ->
                    item {
                        Row(
                            Modifier.fillMaxWidth().padding(top = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "${Dates.day(dayStart)} ${Dates.week(dayStart)}",
                                fontSize = 12.sp,
                                color = Sub,
                                modifier = Modifier.weight(1f)
                            )
                            val dayExp = list.filter { it.kind == KIND_EXPENSE }.sumOf { it.amount }
                            val dayInc = list.filter { it.kind == KIND_INCOME }.sumOf { it.amount }
                            Text(
                                buildString {
                                    if (dayExp > 0) append("支 ${Money.plain(dayExp)}")
                                    if (dayExp > 0 && dayInc > 0) append("  ")
                                    if (dayInc > 0) append("收 ${Money.plain(dayInc)}")
                                },
                                fontSize = 11.sp,
                                color = Sub
                            )
                        }
                    }
                    item {
                        Group {
                            list.forEachIndexed { i, t ->
                                TxnItem(t) { picked = t }
                                if (i != list.lastIndex) HairLine()
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(20.dp)) }
    }

    val target = picked
    if (target != null) {
        AppDialog(
            title = "这笔记录",
            onDismiss = { picked = null },
            confirmText = "编辑",
            onConfirm = {
                picked = null
                go(Route.TxnEdit(target.id))
            },
            dismissText = "删除",
            dismissColor = ExpenseC,
            onDismissText = {
                picked = null
                confirmDelete = target
            }
        ) {
            Text(
                "${target.categoryName.ifBlank { "转账" }}  ¥${Money.plain(target.amount)}\n${Dates.full(target.date)}",
                fontSize = 13.sp,
                color = Sub
            )
        }
    }

    val deleting = confirmDelete
    if (deleting != null) {
        AppDialog(
            title = "删除这笔记录",
            onDismiss = { confirmDelete = null },
            confirmText = "删除",
            confirmColor = ExpenseC,
            onConfirm = {
                confirmDelete = null
                scope.launch {
                    Repo.deleteTxn(deleting.id)
                    Store.touch()
                    android.widget.Toast.makeText(ctx, "已删除", android.widget.Toast.LENGTH_SHORT).show()
                }
            },
            dismissText = "取消"
        ) {
            Text(
                "${deleting.categoryName.ifBlank { "转账" }}  ¥${Money.plain(deleting.amount)}，删除后无法恢复。",
                fontSize = 13.sp,
                color = Sub
            )
        }
    }
}
