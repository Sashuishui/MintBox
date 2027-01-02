package com.mintbox.app.ui.book

import android.app.DatePickerDialog
import com.mintbox.app.ui.kit.categoryIcon
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import android.app.TimePickerDialog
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mintbox.app.Store
import com.mintbox.app.core.Dates
import com.mintbox.app.core.Money
import com.mintbox.app.data.AccountRow
import com.mintbox.app.data.Category
import com.mintbox.app.data.KIND_EXPENSE
import com.mintbox.app.data.KIND_INCOME
import com.mintbox.app.data.KIND_TRANSFER
import com.mintbox.app.data.Repo
import com.mintbox.app.ui.kit.accountIcon
import com.mintbox.app.ui.kit.Group
import com.mintbox.app.ui.kit.Field
import com.mintbox.app.ui.kit.PrimaryButton
import com.mintbox.app.ui.kit.SegTabs
import com.mintbox.app.ui.kit.TopBar
import com.mintbox.app.ui.theme.ExpenseC
import com.mintbox.app.ui.theme.Ink
import com.mintbox.app.ui.theme.Accent
import com.mintbox.app.ui.theme.Accent
import com.mintbox.app.ui.theme.AccentSoft
import com.mintbox.app.ui.theme.Sub
import com.mintbox.app.ui.theme.PageBg
import com.mintbox.app.ui.theme.Tertiary
import kotlinx.coroutines.launch
import java.util.Calendar

@Composable
fun TxnEdit(id: Long, back: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    var kind by remember { mutableStateOf(KIND_EXPENSE) }
    var amount by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var time by remember { mutableStateOf(System.currentTimeMillis()) }
    var accountId by remember { mutableStateOf(0L) }
    var toAccountId by remember { mutableStateOf(0L) }
    var categoryId by remember { mutableStateOf(0L) }
    var accounts by remember { mutableStateOf(emptyList<AccountRow>()) }
    var cats by remember { mutableStateOf(emptyList<Category>()) }
    var error by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        accounts = Repo.accounts()
        if (accounts.isNotEmpty()) accountId = accounts.first().account.id
        if (id > 0L) {
            Repo.txn(id)?.let { t ->
                kind = t.kind
                amount = Money.plain(t.amount)
                note = t.note.orEmpty()
                time = t.date
                accountId = t.accountId
                toAccountId = t.toAccountId ?: 0L
                categoryId = t.categoryId ?: 0L
            }
        }
        cats = Repo.categories(kind)
        if (categoryId == 0L && cats.isNotEmpty()) categoryId = cats.first().id
        if (toAccountId == 0L && accounts.size > 1) toAccountId = accounts[1].account.id
    }

    LaunchedEffect(kind) {
        cats = Repo.categories(kind)
        if (cats.none { it.id == categoryId } && cats.isNotEmpty()) categoryId = cats.first().id
    }

    fun pickDate() {
        val c = Calendar.getInstance().apply { timeInMillis = time }
        DatePickerDialog(
            ctx,
            { _, y, m, d ->
                val n = Calendar.getInstance().apply {
                    timeInMillis = time
                    set(Calendar.YEAR, y)
                    set(Calendar.MONTH, m)
                    set(Calendar.DAY_OF_MONTH, d)
                }
                time = n.timeInMillis
            },
            c.get(Calendar.YEAR),
            c.get(Calendar.MONTH),
            c.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    fun pickTime() {
        val c = Calendar.getInstance().apply { timeInMillis = time }
        TimePickerDialog(
            ctx,
            { _, h, min ->
                val n = Calendar.getInstance().apply {
                    timeInMillis = time
                    set(Calendar.HOUR_OF_DAY, h)
                    set(Calendar.MINUTE, min)
                }
                time = n.timeInMillis
            },
            c.get(Calendar.HOUR_OF_DAY),
            c.get(Calendar.MINUTE),
            true
        ).show()
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        TopBar(if (id > 0L) "编辑记录" else "记一笔", back)
        Spacer(Modifier.height(2.dp))

        SegTabs(listOf("支出", "收入", "转账"), when (kind) {
            KIND_INCOME -> 1
            KIND_TRANSFER -> 2
            else -> 0
        }) { idx ->
            kind = when (idx) {
                1 -> KIND_INCOME
                2 -> KIND_TRANSFER
                else -> KIND_EXPENSE
            }
        }

        // 金额
        Group {
            Text("金额", fontSize = 13.sp, color = Sub, modifier = Modifier.align(Alignment.CenterHorizontally))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("¥", fontSize = 30.sp, color = Ink, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(8.dp))
                BasicTextField(
                    value = amount,
                    onValueChange = {
                        error = ""
                        amount = it.filter { ch -> ch.isDigit() || ch == '.' }
                    },
                    modifier = Modifier.width((amount.length.coerceAtLeast(4).coerceAtMost(16) * 21 + 12).dp),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(com.mintbox.app.ui.theme.Accent),
                    textStyle = androidx.compose.ui.text.TextStyle(
                        fontSize = 36.sp,
                        fontWeight = FontWeight.Bold,
                        color = Ink,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    ),
                    decorationBox = { inner ->
                        Box {
                            if (amount.isEmpty()) {
                                Text(
                                    "0.00", fontSize = 36.sp, fontWeight = FontWeight.Bold,
                                    color = Tertiary,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            inner()
                        }
                    }
                )
            }
            if (error.isNotBlank()) {
                Text(
                    error, fontSize = 12.sp, color = ExpenseC,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
            }
        }

        // 分类
        if (kind != KIND_TRANSFER) {
            Group {
                Text("分类", fontSize = 12.sp, color = Sub)
                cats.chunked(4).forEach { rowCats ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        rowCats.forEach { c ->
                            CatCell(c, c.id == categoryId, Modifier.weight(1f)) { categoryId = c.id }
                        }
                        repeat(4 - rowCats.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }

        // 账户
        Group {
            Text(if (kind == KIND_TRANSFER) "转出账户" else "账户", fontSize = 12.sp, color = Sub)
            AccChips(accounts, accountId) { accountId = it }
            if (kind == KIND_TRANSFER) {
                Text("转入账户", fontSize = 12.sp, color = Sub)
                AccChips(accounts, toAccountId) { toAccountId = it }
            }
        }

        // 时间 / 备注
        Group {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("日期", fontSize = 13.sp, color = Sub, modifier = Modifier.width(52.dp))
                Text(
                    Dates.full(time),
                    fontSize = 13.sp,
                    color = Ink,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { pickDate() }
                        .padding(vertical = 6.dp)
                )
                Text("改时间", fontSize = 12.sp, color = Accent, modifier = Modifier.clickable { pickTime() })
            }
            Field(note, { note = it }, "备注（可空）")
        }

        PrimaryButton(if (id > 0L) "保存修改" else "保存") {
            val cents = Money.parse(amount)
            when {
                cents == null || cents <= 0L -> error = "请输入正确的金额"
                accountId == 0L -> error = "请先在「账户」里添加账户"
                kind == KIND_TRANSFER && (toAccountId == 0L || toAccountId == accountId) -> error = "请选择不同的转入账户"
                kind != KIND_TRANSFER && categoryId == 0L -> error = "请选择分类"
                else -> scope.launch {
                    Repo.saveTxn(
                        id = id,
                        date = time,
                        kind = kind,
                        amount = cents,
                        accountId = accountId,
                        toAccountId = if (kind == KIND_TRANSFER) toAccountId else null,
                        categoryId = if (kind == KIND_TRANSFER) null else categoryId,
                        note = note
                    )
                    Store.touch()
                    back()
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun CatCell(c: Category, on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (on) AccentSoft else PageBg)
            .clickable { onClick() }
            .padding(horizontal = 4.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            categoryIcon(c.icon),
            contentDescription = null,
            tint = if (on) Accent else Sub,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.height(3.dp))
        Text(c.name, fontSize = 11.sp, color = if (on) Accent else Sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun AccChips(accounts: List<AccountRow>, selected: Long, onSelect: (Long) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        accounts.chunked(4).forEach { rowAccs ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                rowAccs.forEach { row ->
                    val on = row.account.id == selected
                    Column(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (on) AccentSoft else PageBg)
                            .clickable { onSelect(row.account.id) }
                            .padding(horizontal = 4.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            accountIcon(row.account.type),
                            contentDescription = null,
                            tint = if (on) Accent else Sub,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            row.account.name,
                            fontSize = 11.sp,
                            color = if (on) Accent else Sub,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                repeat(4 - rowAccs.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}
