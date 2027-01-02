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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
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
import com.mintbox.app.data.Category
import com.mintbox.app.data.KIND_EXPENSE
import com.mintbox.app.data.KIND_INCOME
import com.mintbox.app.data.Repo
import com.mintbox.app.ui.kit.AppDialog
import com.mintbox.app.ui.kit.CategoryIconKeys
import com.mintbox.app.ui.kit.Field
import com.mintbox.app.ui.kit.Group
import com.mintbox.app.ui.kit.HairLine
import com.mintbox.app.ui.kit.IconTile
import com.mintbox.app.ui.kit.Page
import com.mintbox.app.ui.kit.PrimaryButton
import com.mintbox.app.ui.kit.SegTabs
import com.mintbox.app.ui.kit.categoryIcon
import com.mintbox.app.ui.theme.Accent
import com.mintbox.app.ui.theme.AccentSoft
import com.mintbox.app.ui.theme.ExpenseC
import com.mintbox.app.ui.theme.FillSoft
import com.mintbox.app.ui.theme.Ink
import com.mintbox.app.ui.theme.Sub
import kotlinx.coroutines.launch
import com.mintbox.app.ui.kit.ReorderColumn

/** 分类管理：新增、改名、换图标；已有流水在用的分类不能删 */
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

    Page("分类管理", onBack = back) {
        SegTabs(listOf("支出分类", "收入分类"), tab) { tab = it }

        Group(verticalArrangement = Arrangement.spacedBy(0.dp)) {
            ReorderColumn(
                items = list,
                key = { it.id },
                onOrderChange = { ordered ->
                    all = all.filter { it.kind != kind } + ordered
                    scope.launch {
                        Repo.reorderCategories(ordered.map { it.id })
                        Store.touch()
                    }
                }
            ) { index, c, handle ->
                val n = usage[c.id] ?: 0
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconTile(categoryIcon(c.icon), 36)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(c.name, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Ink)
                        Text(if (n > 0) "$n 笔流水" else "暂未使用", fontSize = 11.sp, color = Sub)
                    }
                    Text(
                        "编辑",
                        fontSize = 13.sp,
                        color = Accent,
                        modifier = Modifier
                            .clickable { editing = c }
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    )
                    Text(
                        "删除",
                        fontSize = 13.sp,
                        color = if (n > 0) Sub else ExpenseC,
                        modifier = Modifier
                            .clickable {
                                if (n > 0) {
                                    tip = "「${c.name}」有 $n 笔流水在用，删了历史统计就断了。先把这些流水改到别的分类再来删。"
                                } else {
                                    scope.launch {
                                        Repo.removeCategory(c.id)?.let { tip = it }
                                        Store.touch()
                                        reload()
                                    }
                                }
                            }
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    )
                    handle()
                }
                if (index != list.lastIndex) HairLine()
            }
        }

        PrimaryButton("新增${if (tab == 0) "支出" else "收入"}分类") { adding = true }
        Spacer(Modifier.height(24.dp))
    }

    if (adding || editing != null) {
        CategoryDialog(
            row = editing,
            onDismiss = { adding = false; editing = null },
            onSave = { name, icon ->
                val err = Repo.saveCategory(editing?.id ?: 0L, name, kind, icon)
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
        AppDialog("提示", onDismiss = { tip = null }, confirmText = "知道了", onConfirm = { tip = null }) {
            Text(msg, fontSize = 13.sp, color = Sub)
        }
    }
}

@Composable
private fun CategoryDialog(
    row: Category?,
    onDismiss: () -> Unit,
    onSave: suspend (String, String) -> Boolean
) {
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(row?.name.orEmpty()) }
    var icon by remember { mutableStateOf(row?.icon?.takeIf { it in CategoryIconKeys } ?: "receipt") }
    var busy by remember { mutableStateOf(false) }

    AppDialog(
        title = if (row == null) "新增分类" else "编辑分类",
        onDismiss = onDismiss,
        confirmText = if (busy) "保存中…" else "保存",
        onConfirm = {
            if (busy || name.isBlank()) return@AppDialog
            busy = true
            scope.launch {
                onSave(name.trim(), icon)
                busy = false
            }
        },
        dismissText = "取消"
    ) {
        Field(name, { name = it }, "分类名称，如「宠物」「物业水电」")
        Text("图标", fontSize = 12.sp, color = Sub)
        Column(
            Modifier
                .heightIn(max = 240.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            CategoryIconKeys.chunked(6).forEach { line ->
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    line.forEach { key ->
                        val on = key == icon
                        Box(
                            Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (on) AccentSoft else FillSoft)
                                .clickable { icon = key },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                categoryIcon(key),
                                contentDescription = key,
                                tint = if (on) Accent else Sub,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    repeat(6 - line.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

