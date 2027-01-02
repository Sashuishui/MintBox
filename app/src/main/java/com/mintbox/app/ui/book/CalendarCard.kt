package com.mintbox.app.ui.book

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mintbox.app.Store
import com.mintbox.app.core.Dates
import com.mintbox.app.core.Money
import com.mintbox.app.data.KIND_EXPENSE
import com.mintbox.app.data.KIND_INCOME
import com.mintbox.app.data.Repo
import com.mintbox.app.ui.kit.AppIcons
import com.mintbox.app.ui.kit.Group
import com.mintbox.app.ui.kit.HairLine
import com.mintbox.app.ui.theme.Accent
import com.mintbox.app.ui.theme.AccentSoft
import com.mintbox.app.ui.theme.ExpenseC
import com.mintbox.app.ui.theme.IncomeC
import com.mintbox.app.ui.theme.Ink
import com.mintbox.app.ui.theme.OnAccent
import com.mintbox.app.ui.theme.Tertiary
import java.util.Calendar

private val Weekdays = listOf("一", "二", "三", "四", "五", "六", "日")

/**
 * 日历视图：按天显示当月收入（绿）与支出（红），可翻月；点某一天看当天合计。
 */
@Composable
fun CalendarCard() {
    var month by remember { mutableStateOf(Dates.monthKey()) }
    var expense by remember { mutableStateOf(emptyMap<Int, Long>()) }
    var income by remember { mutableStateOf(emptyMap<Int, Long>()) }
    var picked by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(month, Store.rev) {
        expense = Repo.dailyExpense(month, KIND_EXPENSE)
        income = Repo.dailyExpense(month, KIND_INCOME)
    }

    val cal = remember(month) { Calendar.getInstance().apply { timeInMillis = Dates.monthStart(month) } }
    val offset = remember(month) { (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7 } // 周一 = 0
    val days = remember(month) { cal.getActualMaximum(Calendar.DAY_OF_MONTH) }
    val today = if (month == Dates.monthKey()) Calendar.getInstance().get(Calendar.DAY_OF_MONTH) else 0
    val rows = remember(month, offset, days) { (List(offset) { 0 } + (1..days).toList()).chunked(7) }

    Group(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("日历视图", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Ink, modifier = Modifier.weight(1f))
            Icon(
                AppIcons.back,
                "上个月",
                tint = Accent,
                modifier = Modifier.size(24.dp).clickable { month = Dates.shiftMonth(month, -1); picked = null }
            )
            Text(
                "${month.substringBefore("-")}年${month.substringAfter("-").trimStart('0')}月",
                fontSize = 13.sp,
                color = Ink,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
            Icon(
                AppIcons.chevron,
                "下个月",
                tint = Accent,
                modifier = Modifier.size(24.dp).clickable { month = Dates.shiftMonth(month, 1); picked = null }
            )
        }

        Row(Modifier.fillMaxWidth()) {
            Weekdays.forEach { d ->
                Text(d, fontSize = 12.sp, color = Tertiary, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            }
        }

        rows.forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { day ->
                    if (day == 0) {
                        Spacer(Modifier.weight(1f).heightIn(min = 48.dp))
                    } else {
                        DayCell(
                            day = day,
                            expense = expense[day] ?: 0L,
                            income = income[day] ?: 0L,
                            isToday = day == today,
                            selected = day == picked,
                            modifier = Modifier.weight(1f),
                            onClick = { picked = if (picked == day) null else day }
                        )
                    }
                }
                repeat(7 - row.size) { Spacer(Modifier.weight(1f).heightIn(min = 48.dp)) }
            }
        }

        val p = picked
        if (p != null) {
            HairLine()
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${month.substringAfter("-").trimStart('0')}月${p}日",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = Ink,
                    modifier = Modifier.weight(1f)
                )
                Text("支出 ¥${Money.group(expense[p] ?: 0L)}", fontSize = 12.sp, color = ExpenseC)
                Spacer(Modifier.width(10.dp))
                Text("收入 ¥${Money.group(income[p] ?: 0L)}", fontSize = 12.sp, color = IncomeC)
            }
        }
    }
}

@Composable
private fun DayCell(
    day: Int,
    expense: Long,
    income: Long,
    isToday: Boolean,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier
            .heightIn(min = 48.dp)
            .clickable { onClick() }
            .padding(vertical = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier
                .size(26.dp)
                .clip(CircleShape)
                .background(if (isToday) Accent else if (selected) AccentSoft else Color.Transparent),
            contentAlignment = Alignment.Center
        ) {
            Text(
                "$day",
                fontSize = 13.sp,
                color = if (isToday) OnAccent else Ink,
                fontWeight = if (isToday || selected) FontWeight.SemiBold else FontWeight.Normal
            )
        }
        if (income > 0L) {
            Text("+${Money.short(income)}", fontSize = 9.sp, color = IncomeC, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (expense > 0L) {
            Text("-${Money.short(expense)}", fontSize = 9.sp, color = ExpenseC, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
