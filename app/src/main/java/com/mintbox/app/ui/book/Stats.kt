package com.mintbox.app.ui.book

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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.mintbox.app.data.CatSum
import com.mintbox.app.data.KIND_EXPENSE
import com.mintbox.app.data.KIND_INCOME
import com.mintbox.app.data.MonthStat
import com.mintbox.app.data.Repo
import com.mintbox.app.ui.kit.CardBox
import com.mintbox.app.ui.kit.EmptyBox
import com.mintbox.app.ui.kit.SegTabs
import com.mintbox.app.ui.kit.TopBar
import com.mintbox.app.ui.theme.Ink
import com.mintbox.app.ui.theme.Mint
import com.mintbox.app.ui.theme.Sub

@Composable
fun StatsScreen(back: () -> Unit) {
    var month by remember { mutableStateOf(Dates.monthKey()) }
    var kind by remember { mutableStateOf(0) }
    var cats by remember { mutableStateOf(emptyList<CatSum>()) }
    var daily by remember { mutableStateOf(mapOf<Int, Long>()) }
    var stat by remember { mutableStateOf(MonthStat(0, 0)) }

    LaunchedEffect(Store.rev, month, kind) {
        val k = if (kind == 0) KIND_EXPENSE else KIND_INCOME
        cats = Repo.catSum(month, k)
        daily = Repo.dailyExpense(month)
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
            Text(month, fontSize = 14.sp, color = Ink, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            Text("›", fontSize = 22.sp, color = Sub, modifier = Modifier.clickable { month = Dates.shiftMonth(month, 1) }.padding(8.dp))
        }

        SegTabs(listOf("支出", "收入"), kind) { kind = it }

        CardBox {
            Text(if (kind == 0) "本月支出" else "本月收入", fontSize = 12.sp, color = Sub)
            Text(
                "¥ ${Money.group(if (kind == 0) stat.expense else stat.income)}",
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                color = Ink
            )
            Text("共 ${cats.size} 个分类", fontSize = 11.sp, color = Sub)
        }

        // 分类占比
        CardBox {
            Text("分类占比", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Ink)
            if (cats.isEmpty()) {
                EmptyBox("没有数据")
            } else {
                cats.forEach { c ->
                    val frac = if (sum > 0) c.amount.toFloat() / sum else 0f
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${c.emoji} ${c.name}", fontSize = 12.sp, color = Ink, modifier = Modifier.weight(1f))
                            Text("${(frac * 100).toInt()}%  ¥${Money.plain(c.amount)}", fontSize = 11.sp, color = Sub)
                        }
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(Color(0xFFEFF5F2))
                        ) {
                            Box(
                                Modifier
                                    .fillMaxWidth(frac.coerceIn(0f, 1f))
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(Mint)
                            )
                        }
                    }
                }
            }
        }

        // 每日趋势
        CardBox {
            Text("每日支出", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Ink)
            if (daily.isEmpty()) {
                EmptyBox("没有数据")
            } else {
                Row(
                    Modifier.fillMaxWidth().height(96.dp),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    val days = 1..31
                    days.forEach { d ->
                        val v = daily[d] ?: 0L
                        val h = (v.toFloat() / maxDaily * 80f).coerceAtLeast(if (v > 0) 3f else 1f)
                        Box(
                            Modifier
                                .weight(1f)
                                .height(h.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(if (v > 0) Mint else Color(0xFFF0F5F2))
                        )
                    }
                }
                Row(Modifier.fillMaxWidth()) {
                    Text("1日", fontSize = 10.sp, color = Sub)
                    Spacer(Modifier.weight(1f))
                    Text("31日", fontSize = 10.sp, color = Sub)
                }
            }
        }

        Spacer(Modifier.height(18.dp))
        Spacer(Modifier.width(1.dp))
    }
}
