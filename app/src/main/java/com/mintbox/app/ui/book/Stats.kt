package com.mintbox.app.ui.book

import kotlinx.coroutines.launch
import com.mintbox.app.ui.kit.AppDialog
import com.mintbox.app.ui.kit.categoryIcon
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import com.mintbox.app.ui.theme.AccentSoft
import com.mintbox.app.ui.theme.Accent
import com.mintbox.app.ui.kit.Field
import com.mintbox.app.ui.kit.HairLine
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mintbox.app.Store
import com.mintbox.app.core.AvgCalc
import com.mintbox.app.core.Dates
import com.mintbox.app.core.Money
import com.mintbox.app.data.CatSum
import com.mintbox.app.data.KIND_EXPENSE
import com.mintbox.app.data.KIND_INCOME
import com.mintbox.app.data.MonthStat
import com.mintbox.app.data.Repo
import com.mintbox.app.data.TxnRow
import com.mintbox.app.ui.kit.Group
import com.mintbox.app.ui.kit.EmptyState
import com.mintbox.app.ui.kit.SegTabs
import com.mintbox.app.ui.kit.TopBar
import com.mintbox.app.ui.theme.Ink
import com.mintbox.app.ui.theme.Accent
import com.mintbox.app.ui.theme.Sub
import com.mintbox.app.ui.theme.PageBg

@Composable
fun StatsScreen(back: () -> Unit) {
    val scope = rememberCoroutineScope()
    var month by remember { mutableStateOf(Dates.monthKey()) }
    var kind by remember { mutableStateOf(0) }
    var cats by remember { mutableStateOf(emptyList<CatSum>()) }
    var daily by remember { mutableStateOf(mapOf<Int, Long>()) }
    var stat by remember { mutableStateOf(MonthStat(0, 0)) }
    var budget by remember { mutableStateOf(0L) }
    var editBudget by remember { mutableStateOf(false) }
    // 均收支卡与其下方分类占比共享的周期、收支与窗口状态
    var avgPeriod by remember { mutableStateOf(AvgCalc.PERIOD_DAY) }
    var avgKind by remember { mutableStateOf(0) } // 0 支出 1 收入
    var avgTxns by remember { mutableStateOf(emptyList<TxnRow>()) }

    LaunchedEffect(Store.rev) {
        avgTxns = Repo.txns(0L, System.currentTimeMillis() + 31L * 86_400_000L)
    }

    val avgRes = remember(avgTxns, avgPeriod, avgKind) {
        val k = if (avgKind == 1) KIND_INCOME else KIND_EXPENSE
        AvgCalc.compute(avgTxns.filter { it.kind == k }.map { it.date to it.amount }, avgPeriod, System.currentTimeMillis())
    }
    val avgCats: List<CatSum> = remember(avgTxns, avgKind, avgRes) {
        val k = if (avgKind == 1) KIND_INCOME else KIND_EXPENSE
        avgTxns.filter { it.kind == k && it.date >= avgRes.windowStartMs && it.date < avgRes.windowEndMs }
            .groupBy { it.categoryName.ifBlank { "未分类" } to it.categoryIcon.ifBlank { "tag" } }
            .map { (key, list) -> CatSum(key.first, key.second, list.sumOf { it.amount }) }
            .sortedByDescending { it.amount }
    }
    val avgCatTotal = avgCats.sumOf { it.amount }

    LaunchedEffect(Store.rev, month, kind) {
        val k = if (kind == 0) KIND_EXPENSE else KIND_INCOME
        cats = Repo.catSum(month, k)
        daily = Repo.dailyExpense(month, k)
        budget = Repo.budget(month)
        stat = Repo.monthStat(month)
    }

    val sum = cats.sumOf { it.amount }
    val maxDaily = (daily.values.maxOrNull() ?: 0L).coerceAtLeast(1L)

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        TopBar("统计", back)

        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("‹", fontSize = 22.sp, color = Sub, modifier = Modifier.clickable { month = Dates.shiftMonth(month, -1) }.padding(8.dp))
            Text(month, fontSize = 14.sp, color = Ink, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            Text("›", fontSize = 22.sp, color = Sub, modifier = Modifier.clickable { month = Dates.shiftMonth(month, 1) }.padding(8.dp))
        }

        SegTabs(listOf("支出", "收入"), kind) { kind = it }

        Group {
            Text(
                if (kind == 0) "本月支出" else "本月收入",
                fontSize = 13.sp, color = Sub,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )
            Text(
                "¥ ${Money.group(if (kind == 0) stat.expense else stat.income)}",
                fontSize = 34.sp,
                fontWeight = FontWeight.Bold,
                color = Ink,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )
            Text("共 ${cats.size} 个分类", fontSize = 12.sp, color = Sub, modifier = Modifier.align(Alignment.CenterHorizontally))
            if (kind == 0) {
            HairLine()
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("本月预算", fontSize = 12.sp, color = Sub)
                    Text(if (budget > 0) "¥ ${Money.group(budget)}" else "未设置", fontSize = 13.sp, color = Ink, fontWeight = FontWeight.Medium)
                }
                Text(
                    if (budget > 0) "修改" else "设置",
                    fontSize = 12.sp,
                    color = Accent,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(AccentSoft)
                        .clickable { editBudget = true }.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
            }
        }

        // 均收支卡片（左上切换日/周/月/年均，右上切换收入/支出），与下方分类占比联动
        AvgStatsCard(
            periodIdx = avgPeriod,
            onPeriodChange = { avgPeriod = it },
            avgKind = avgKind,
            onAvgKindChange = { avgKind = it },
            res = avgRes
        )

        // 分类占比
        Group {
            Text("分类占比", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Ink)
            if (avgCats.isEmpty()) {
                EmptyState("没有数据")
            } else {
                avgCats.forEach { c ->
                    val frac = if (avgCatTotal > 0) c.amount.toFloat() / avgCatTotal else 0f
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                categoryIcon(c.icon),
                                contentDescription = null,
                                tint = Sub,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(c.name, fontSize = 13.sp, color = Ink, modifier = Modifier.weight(1f))
                            Text("${(frac * 100).toInt()}%  ¥${Money.plain(c.amount)}", fontSize = 11.sp, color = Sub)
                        }
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(PageBg)
                        ) {
                            Box(
                                Modifier
                                    .fillMaxWidth(frac.coerceIn(0f, 1f))
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(Accent)
                            )
                        }
                    }
                }
            }
        }

        // 每日趋势
        Group {
            Text(if (kind == 0) "每日支出趋势" else "每日收入趋势", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Ink)
            if (daily.values.sum() == 0L) {
                EmptyState("没有数据")
            } else {
                val cal = java.util.Calendar.getInstance().apply { timeInMillis = Dates.monthStart(month) }
                val dayCount = cal.getActualMaximum(java.util.Calendar.DAY_OF_MONTH)
                val midDay = (dayCount + 1) / 2
                Row(
                    Modifier.fillMaxWidth().height(110.dp),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    (1..dayCount).forEach { d ->
                        val v = daily[d] ?: 0L
                        val h = (v.toFloat() / maxDaily * 92f).coerceAtLeast(if (v > 0) 4f else 1f)
                        Box(
                            Modifier
                                .weight(1f)
                                .height(h.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(if (v > 0) Accent else PageBg)
                        )
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("1日", fontSize = 10.sp, color = Sub)
                    Text("${midDay}日", fontSize = 10.sp, color = Sub)
                    Text("${dayCount}日", fontSize = 10.sp, color = Sub)
                }
            }
        }


        Spacer(Modifier.height(18.dp))
    }

    if (editBudget) {
        var input by remember { mutableStateOf(if (budget > 0) Money.plain(budget) else "") }
        AppDialog(
            title = "设置 $month 预算",
            onDismiss = { editBudget = false },
            confirmText = "保存",
            onConfirm = {
                val cents = Money.parse(input) ?: 0L
                if (cents >= 0L) {
                    scope.launch {
                        Repo.setBudget(month, cents)
                        budget = cents
                        editBudget = false
                    }
                }
            },
            dismissText = "取消"
        ) {
            Field(input, { input = it }, "金额（元），留空或填 0 取消")
        }
    }
}
