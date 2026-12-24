package com.mintbox.app.ui.book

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

private val TYPES = listOf("cash", "wechat", "alipay", "bank", "credit")

@Composable
fun AccountsScreen(back: () -> Unit) {
    val scope = rememberCoroutineScope()
    var rows by remember { mutableStateOf(emptyList<AccountRow>()) }
    var editing by remember { mutableStateOf<AccountRow?>(null) }
    var adding by remember { mutableStateOf(false) }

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
        TopBar("账户管理", back)

        CardBox {
            Text("总资产", fontSize = 12.sp, color = Sub)
            Text("¥ ${Money.group(total)}", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Ink)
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
                            .background(Color(0xFFF1F7F4))
                            .clickable { editing = row }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (row.account.archived) "删除" else "归档/删除",
                        fontSize = 12.sp,
                        color = ExpenseC,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFFFDF0EF))
                            .clickable {
                                scope.launch {
                                    Repo.removeAccount(row.account.id)
                                    Store.touch()
                                }
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }

        PrimaryButton("新增账户") { adding = true }
        Spacer(Modifier.height(20.dp))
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
                SegTabs(listOf("现金", "微信", "支付宝"), if (type == "alipay") 2 else if (type == "wechat") 1 else 0) {
                    type = when (it) {
                        1 -> "wechat"
                        2 -> "alipay"
                        else -> "cash"
                    }
                }
                SegTabs(listOf("储蓄卡", "信用卡", "其他"), when (type) {
                    "credit" -> 1
                    "bank" -> 0
                    else -> 2
                }) {
                    type = when (it) {
                        0 -> "bank"
                        1 -> "credit"
                        else -> "other"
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
