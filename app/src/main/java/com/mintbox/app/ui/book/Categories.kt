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
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mintbox.app.Store
import com.mintbox.app.data.Category
import com.mintbox.app.data.KIND_EXPENSE
import com.mintbox.app.data.KIND_INCOME
import com.mintbox.app.data.Repo
import com.mintbox.app.ui.kit.CardBox
import com.mintbox.app.ui.kit.EmojiAvatar
import com.mintbox.app.ui.kit.HairLine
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

private val EMOJIS = listOf(
    "🍜", "🍚", "🥬", "🍎", "🍪", "🥤", "☕", "🍱",
    "🚌", "🚕", "🚇", "⛽", "🅿️", "🚲", "✈️", "🏨",
    "🛍️", "🧴", "👕", "👟", "💄", "💍", "🛒", "📦",
    "🏠", "💡", "🔥", "💧", "🧹", "🏢", "📱", "🌐",
    "💊", "🏥", "📚", "🎓", "🎮", "🎬", "🎵", "🎁",
    "🧧", "🤝", "🐾", "🐱", "💻", "🗂", "🚗", "🧾",
    "💰", "📈", "🎉", "↩️", "🔁", "🪙", "⋯", "🍃"
)

@Composable
fun CategoriesScreen(back: () -> Unit) {
    val scope = rememberCoroutineScope()
    var all by remember { mutableStateOf(emptyList<Category>()) }
    var usage by remember { mutableStateOf(emptyMap<Long, Int>()) }
    var tab by remember { mutableStateOf(0) }
    var editing by remember { mutableStateOf<Category?>(null) }
    var adding by remember { mutableStateOf(false) }
    var tip by remember { mutableStateOf<String?>(null) }

    fun reload() {
        scope.launch {
            all = Repo.categoriesAll()
            usage = Repo.categoryUsage()
        }
    }
    LaunchedEffect(Store.rev) { reload() }

    val kind = if (tab == 0) KIND_EXPENSE else KIND_INCOME
    val list = all.filter { it.kind == kind }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        TopBar("分类管理", back) {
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
            Text("分类先备好，账单才导得进", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Ink)
            Text(
                "导入外部账单时，遇到这里没有的分类会自动建出来，导完再回来改名、换图标都行。已经有流水在用的分类不能删。",
                fontSize = 11.sp,
                color = Sub
            )
        }

        SegTabs(listOf("支出分类", "收入分类"), tab) { tab = it }

        CardBox {
            if (list.isEmpty()) {
                Text("还没有分类，点下面新增", fontSize = 12.sp, color = Sub)
            } else {
                list.forEachIndexed { i, c ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        EmojiAvatar(c.emoji.ifEmpty { "🧾" }, 36, MintSoft)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(c.name, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Ink)
                            val n = usage[c.id] ?: 0
                            Text(
                                if (n > 0) "$n 笔流水" else "暂未使用",
                                fontSize = 11.sp,
                                color = if (n > 0) MintDeep else Sub
                            )
                        }
                        Text(
                            "编辑",
                            fontSize = 12.sp,
                            color = MintDeep,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFFF2F2F7))
                                .clickable { editing = c }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "删除",
                            fontSize = 12.sp,
                            color = if ((usage[c.id] ?: 0) > 0) Sub.copy(alpha = 0.6f) else ExpenseC,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if ((usage[c.id] ?: 0) > 0) Color(0xFFF4F6F5) else Color(0xFFFDF0EF))
                                .clickable {
                                    if ((usage[c.id] ?: 0) > 0) {
                                        tip = "「${c.name}」有 ${usage[c.id]} 笔流水在用，删了历史统计就断了。先把这些流水改到别的分类再来删。"
                                    } else {
                                        scope.launch {
                                            val err = Repo.removeCategory(c.id)
                                            if (err != null) tip = err
                                            Store.touch()
                                            reload()
                                        }
                                    }
                                }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                    if (i != list.lastIndex) HairLine()
                }
            }
        }

        PrimaryButton("新增${if (tab == 0) "支出" else "收入"}分类") { adding = true }
        Spacer(Modifier.height(24.dp))
    }

    if (adding || editing != null) {
        CategoryDialog(
            row = editing,
            kind = kind,
            onDismiss = { adding = false; editing = null },
            onSave = { name, emoji ->
                val err = Repo.saveCategory(editing?.id ?: 0L, name, kind, emoji)
                if (err != null) {
                    tip = err
                    false
                } else {
                    adding = false
                    editing = null
                    Store.touch()
                    reload()
                    true
                }
            }
        )
    }

    tip?.let { msg ->
        AlertDialog(
            onDismissRequest = { tip = null },
            title = { Text("提示", fontSize = 16.sp) },
            text = { Text(msg, fontSize = 13.sp, color = Sub) },
            confirmButton = { TextButton(onClick = { tip = null }) { Text("知道了") } }
        )
    }
}

@Composable
private fun CategoryDialog(
    row: Category?,
    kind: String,
    onDismiss: () -> Unit,
    onSave: suspend (String, String) -> Boolean
) {
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(row?.name.orEmpty()) }
    var emoji by remember { mutableStateOf(row?.emoji ?: "🧾") }
    var busy by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (row == null) "新增分类" else "编辑分类", fontSize = 16.sp) },
        text = {
            Column(
                Modifier.height(420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MintField(name, { name = it }, "分类名称，如「宠物」「物业水电」")
                Text("选个图标", fontSize = 11.sp, color = Sub)
                EMOJIS.chunked(7).forEach { line ->
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        line.forEach { e ->
                            Text(
                                e,
                                fontSize = 18.sp,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (e == emoji) MintSoft else Color(0xFFF2F2F7))
                                    .clickable { emoji = e }
                                    .padding(top = 5.dp)
                            )
                        }
                    }
                }
                Text(
                    if (kind == KIND_EXPENSE) "归在「支出分类」下" else "归在「收入分类」下",
                    fontSize = 11.sp,
                    color = Sub
                )
            }
        },
        confirmButton = {
            TextButton(enabled = !busy && name.isNotBlank(), onClick = {
                busy = true
                scope.launch {
                    onSave(name.trim(), emoji)
                    busy = false
                }
            }) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消", color = Sub) } }
    )
}
