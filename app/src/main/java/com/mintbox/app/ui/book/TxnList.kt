package com.mintbox.app.ui.book

import androidx.compose.ui.text.style.TextAlign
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import com.mintbox.app.ui.kit.CardBox
import com.mintbox.app.ui.kit.EmptyBox
import com.mintbox.app.ui.kit.HairLine
import com.mintbox.app.ui.kit.MintField
import com.mintbox.app.ui.kit.PillRow
import com.mintbox.app.ui.kit.TopBar
import com.mintbox.app.ui.theme.ExpenseC
import com.mintbox.app.ui.theme.Ink
import com.mintbox.app.ui.theme.Mint
import com.mintbox.app.ui.theme.MintDeep
import com.mintbox.app.ui.theme.Sub
import kotlinx.coroutines.launch

@Composable
fun TxnList(go: (Route) -> Unit, back: () -> Unit) {
    var month by remember { mutableStateOf(Dates.monthKey()) }
    var rows by remember { mutableStateOf(emptyList<TxnRow>()) }
    var stat by remember { mutableStateOf(MonthStat(0, 0)) }
    var picked by remember { mutableStateOf<TxnRow?>(null) }
    var keyword by remember { mutableStateOf("") }
    var found by remember { mutableStateOf(emptyList<TxnRow>()) }
    var range by remember { mutableStateOf(0) }
    val scope = rememberCoroutineScope()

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
            MintField(keyword, { keyword = it }, "搜索备注 / 分类 / 账户 / 金额")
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
                        color = Mint,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFFF1F7F4))
                            .clickable { keyword = "" }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
            if (found.isEmpty()) {
                item { EmptyBox("没找到匹配的记录") }
            } else {
                item {
                    CardBox {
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
                CardBox {
                    Row {
                        Text("支出 ¥${Money.group(stat.expense)}", fontSize = 13.sp, color = ExpenseC, modifier = Modifier.weight(1f))
                        Text("收入 ¥${Money.group(stat.income)}", fontSize = 13.sp, color = MintDeep)
                    }
                }
            }

            if (grouped.isEmpty()) {
                item { EmptyBox("这个月还没有记录") }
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
                        CardBox {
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
        AlertDialog(
            onDismissRequest = { picked = null },
            title = { Text("这笔记录", fontSize = 15.sp) },
            text = {
                Text(
                    "${target.categoryName.ifBlank { "转账" }}  ¥${Money.plain(target.amount)}\n${Dates.full(target.date)}",
                    fontSize = 13.sp,
                    color = Sub
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    picked = null
                    go(Route.TxnEdit(target.id))
                }) { Text("编辑") }
            },
            dismissButton = {
                TextButton(onClick = {
                    scope.launch {
                        Repo.deleteTxn(target.id)
                        Store.touch()
                    }
                    picked = null
                }) { Text("删除", color = ExpenseC) }
            }
        )
    }
}
