package com.mintbox.app.ui.book

import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.layout.Box
import com.mintbox.app.ui.kit.PillRow
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import com.mintbox.app.core.Money
import com.mintbox.app.data.AccountRow
import com.mintbox.app.data.Repo
import com.mintbox.app.data.accountEmoji
import com.mintbox.app.data.accountTypeLabel
import com.mintbox.app.ui.kit.CardBox
import com.mintbox.app.ui.kit.EmojiAvatar
import com.mintbox.app.ui.kit.MintField
import com.mintbox.app.ui.kit.PrimaryButton
import com.mintbox.app.ui.kit.SegTabs
import com.mintbox.app.ui.kit.TopBar
import com.mintbox.app.ui.theme.ExpenseC
import com.mintbox.app.ui.theme.Ink
import com.mintbox.app.ui.theme.MintDeep
import com.mintbox.app.ui.theme.MintSoft
import com.mintbox.app.ui.theme.Sub
import kotlinx.coroutines.launch

private val typeValues = listOf("cash", "wechat", "alipay", "bank", "credit", "other")
private val typeLabels = listOf("现金", "微信", "支付宝", "储蓄卡", "信用卡", "其他")

@Composable
fun AccountsScreen(back: () -> Unit) {
    val scope = rememberCoroutineScope()
    var rows by remember { mutableStateOf(emptyList<AccountRow>()) }
    var editing by remember { mutableStateOf<AccountRow?>(null) }
    var adding by remember { mutableStateOf(false) }
    var confirmAcc by remember { mutableStateOf<AccountRow?>(null) }
    val ctx = LocalContext.current

    LaunchedEffect(Store.rev) {
        rows = Repo.accounts(includeArchived = true)
    }

    val total = rows.filter { !it.account.archived }.sumOf { it.balance }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        TopBar("账户管理", back) {
            Text(
                "+ 新增",
                fontSize = 13.sp,
                color = MintDeep,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(MintSoft)
                    .clickable { adding = true }
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            )
        }

        CardBox {
            Text("总资产", fontSize = 13.sp, color = Sub, modifier = Modifier.align(Alignment.CenterHorizontally))
            Text(
                "¥ ${Money.group(total)}",
                fontSize = 34.sp,
                fontWeight = FontWeight.Bold,
                color = Ink,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )
        }

        rows.forEach { row ->
            CardBox {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    EmojiAvatar(accountEmoji(row.account.type), 40, MintSoft)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            row.account.name + if (row.account.archived) "（已归档）" else "",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = Ink
                        )
                        Text(
                            accountTypeLabel(row.account.type) + " · 初始 ¥${Money.plain(row.account.initBalance)}",
                            fontSize = 11.sp,
                            color = Sub
                        )
                    }
                    Text(
                        "¥ ${Money.group(row.balance)}",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MintDeep
                    )
                }
                Row {
                    Text(
                        "编辑",
                        fontSize = 12.sp,
                        color = MintDeep,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFFF2F2F7))
                            .clickable { editing = row }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    if (row.account.archived) {
                        Text(
                            "恢复使用",
                            fontSize = 12.sp,
                            color = MintDeep,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(MintSoft)
                                .clickable {
                                    scope.launch {
                                        Repo.restoreAccount(row.account.id)
                                        android.widget.Toast.makeText(ctx, "已恢复「${row.account.name}」，记账时又能选到了", android.widget.Toast.LENGTH_SHORT).show()
                                        Store.touch()
                                    }
                                }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    } else {
                        Text(
                            "归档/删除",
                            fontSize = 12.sp,
                            color = ExpenseC,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFFFDF0EF))
                                .clickable { confirmAcc = row }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }

        PrimaryButton("新增账户") { adding = true }
        Spacer(Modifier.height(20.dp))
    }

    confirmAcc?.let { target ->
        AlertDialog(
            onDismissRequest = { confirmAcc = null },
            title = { Text("处理账户「${target.account.name}」？", fontSize = 15.sp) },
            text = { Text("有历史流水的账户会归档保留，账单和统计不受影响；完全没有流水的账户会直接删除。归档后想再用，随时点「恢复使用」。", fontSize = 12.sp, color = Sub) },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        val archived = Repo.removeAccount(target.account.id)
                        android.widget.Toast.makeText(ctx, if (archived) "已归档「${target.account.name}」（保留历史账单）" else "已删除空账户「${target.account.name}」", android.widget.Toast.LENGTH_SHORT).show()
                        confirmAcc = null
                        Store.touch()
                    }
                }) { Text("确定", color = MintDeep) }
            },
            dismissButton = { TextButton(onClick = { confirmAcc = null }) { Text("取消", color = Sub) } }
        )
    }

    if (adding || editing != null) {
        AccountDialog(
            row = editing,
            onDismiss = { adding = false; editing = null },
            onSaved = {
                adding = false
                editing = null
                Store.touch()
            }
        )
    }
}

@Composable
private fun AccountDialog(row: AccountRow?, onDismiss: () -> Unit, onSaved: () -> Unit) {
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(row?.account?.name.orEmpty()) }
    var type by remember { mutableStateOf(row?.account?.type ?: "cash") }
    var initBalance by remember { mutableStateOf(row?.let { Money.plain(it.account.initBalance) } ?: "0.00") }
    var note by remember { mutableStateOf(row?.account?.note.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (row == null) "新增账户" else "编辑账户", fontSize = 16.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                MintField(name, { name = it }, "账户名称，如「工资卡」")
                Text("账户类型", fontSize = 11.sp, color = Sub)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    typeValues.chunked(3).forEachIndexed { r, rowTypes ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            rowTypes.forEachIndexed { c, tv ->
                                val on = type == tv
                                Box(
                                    Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                                        .background(if (on) MintSoft else Color(0xFFF2F2F7))
                                        .clickable { type = tv }
                                        .padding(vertical = 9.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(typeLabels[r * 3 + c], fontSize = 12.sp, color = if (on) MintDeep else Sub,
                                        fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal)
                                }
                            }
                        }
                    }
                }
                MintField(initBalance, { initBalance = it }, "初始余额")
                MintField(note, { note = it }, "备注（可空）")
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (name.isBlank()) return@TextButton
                scope.launch {
                    Repo.saveAccount(
                        id = row?.account?.id ?: 0L,
                        name = name.trim(),
                        type = type,
                        initBalance = Money.parse(initBalance) ?: 0L,
                        note = note
                    )
                    onSaved()
                }
            }) { Text("保存") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消", color = Sub) }
        }
    )
}
